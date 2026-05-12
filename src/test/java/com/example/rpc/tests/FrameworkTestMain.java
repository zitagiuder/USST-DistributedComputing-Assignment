package com.example.rpc.tests;

import com.example.rpc.framework.bootstrap.RpcConsumerBootstrap;
import com.example.rpc.framework.bootstrap.RpcProviderBootstrap;
import com.example.rpc.framework.config.RpcProperties;
import com.example.rpc.framework.context.SimpleApplicationContext;
import com.example.rpc.framework.discovery.RegistryClient;
import com.example.rpc.framework.discovery.RegistryServer;
import com.example.rpc.framework.discovery.ServiceDirectory;
import com.example.rpc.framework.protocol.ServiceEndpoint;
import com.example.rpc.market.api.MarketplaceCatalogService;
import com.example.rpc.market.api.TradeWorkflowService;
import com.example.rpc.market.api.UserAccountService;
import com.example.rpc.testsupport.consumer.TestRpcProbe;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public final class FrameworkTestMain {
    private FrameworkTestMain() {
    }

    public static void main(String[] args) throws Exception {
        TestSuite suite = new TestSuite();
        suite.run("本地容器可以装配 Provider 业务服务", FrameworkTestMain::testLocalContextWiresProviderServices);
        suite.run("本地容器会拒绝缺少 RPC 基础设施的远程引用", FrameworkTestMain::testLocalContextRejectsRpcReferenceWithoutInfrastructure);
        suite.run("注册中心可以列出已注册服务", FrameworkTestMain::testRegistryListsRegisteredServices);
        suite.run("注册中心短暂不可用时服务目录保留本地缓存", FrameworkTestMain::testServiceDirectoryRetainsCacheDuringRegistryOutage);
        suite.run("真实 Registry + Provider + Consumer 可以完成一次透明 RPC 调用", FrameworkTestMain::testTransparentRpcEndToEnd);
        suite.finish();
    }

    private static void testLocalContextWiresProviderServices() throws Exception {
        withMarketProfile("test-local", "Test-Local-Hub", "0.018", () -> {
            SimpleApplicationContext context = SimpleApplicationContext.forLocal("com.example.rpc.market.provider");
            UserAccountService userAccountService = context.getBean(UserAccountService.class);
            MarketplaceCatalogService catalogService = context.getBean(MarketplaceCatalogService.class);
            TradeWorkflowService tradeWorkflowService = context.getBean(TradeWorkflowService.class);

            UserAccountService.LoginResult login = userAccountService.login(new UserAccountService.AuthRequest("linzheng", "123456"));
            assertEquals("test-local", login.providerId(), "Local context should use the configured provider id");
            assertEquals("linzheng", login.user().username(), "Login should return the seeded buyer profile");

            MarketplaceCatalogService.CatalogSearchResult search = catalogService.search(
                    new MarketplaceCatalogService.SearchItemsRequest("switch", "DIGITAL", "", false, 300_000)
            );
            assertEquals(1, search.totalCount(), "Switch search should return the seeded listing");
            assertTrue(search.notices().stream().anyMatch(text -> text.contains("Test-Local-Hub")),
                    "Search notices should expose the configured fulfillment hub");

            TradeWorkflowService.OrderPreview preview = tradeWorkflowService.previewOrder(
                    new TradeWorkflowService.OrderPreviewRequest("U1001", "IT1002", 1, "SELF_PICKUP", "ESCROW", true)
            );
            assertEquals("test-local", preview.providerId(), "Preview should come from the local provider profile");
            assertEquals(157_480, preview.totalCent(), "Preview total should match the seeded pricing policy");
        });
    }

    private static void testLocalContextRejectsRpcReferenceWithoutInfrastructure() {
        IllegalStateException exception = expectThrows(
                IllegalStateException.class,
                () -> SimpleApplicationContext.forLocal("com.example.rpc.market.client")
        );
        assertContains(exception.getMessage(), "@RpcReference",
                "Local context should explain why RPC references cannot be injected");
        assertContains(exception.getMessage(), "SimpleApplicationContext.forRpc",
                "Error message should point the developer to the correct entry point");
    }

    private static void testServiceDirectoryRetainsCacheDuringRegistryOutage() throws Exception {
        int registryPort = findFreePort();
        String serviceKey = "demo.market.UserAccountService#1.0.0";
        ServiceEndpoint nodeA = new ServiceEndpoint(serviceKey, "node-a-1", "127.0.0.1", 19101, "node-a", System.currentTimeMillis());
        ServiceEndpoint nodeB = new ServiceEndpoint(serviceKey, "node-b-1", "127.0.0.1", 19102, "node-b", System.currentTimeMillis());

        RegistryServer registryServer = new RegistryServer("127.0.0.1", registryPort, 10_000);
        registryServer.start();
        try {
            RegistryClient registryClient = new RegistryClient("127.0.0.1", registryPort, 1_000);
            registryClient.register(serviceKey, nodeA);
            registryClient.register(serviceKey, nodeB);

            ServiceDirectory serviceDirectory = new ServiceDirectory(registryClient, 10_000);
            List<ServiceEndpoint> initial = serviceDirectory.resolve(serviceKey, false);
            assertEquals(2, initial.size(), "Initial lookup should discover both registered endpoints");

            serviceDirectory.markFailed(serviceKey, nodeA);
            List<ServiceEndpoint> afterFailure = serviceDirectory.resolve(serviceKey, false);
            assertEquals(1, afterFailure.size(), "Failed endpoint should be removed from the local cache");
            assertEquals("node-b-1", afterFailure.getFirst().instanceId(),
                    "The surviving cached endpoint should be node-b");

            registryServer.close();
            List<ServiceEndpoint> cachedDuringOutage = serviceDirectory.resolve(serviceKey, true);
            assertEquals(1, cachedDuringOutage.size(),
                    "Forced refresh should fall back to cached endpoints when the registry is unavailable");
            assertEquals("node-b-1", cachedDuringOutage.getFirst().instanceId(),
                    "Cache fallback should preserve the last healthy endpoint");
        } finally {
            registryServer.close();
        }
    }

    private static void testRegistryListsRegisteredServices() throws Exception {
        int registryPort = findFreePort();
        String userServiceKey = "demo.market.UserAccountService#1.0.0";
        String tradeServiceKey = "demo.market.TradeWorkflowService#1.0.0";
        ServiceEndpoint nodeA = new ServiceEndpoint(userServiceKey, "node-a-1", "127.0.0.1", 19101, "node-a", System.currentTimeMillis());
        ServiceEndpoint nodeB = new ServiceEndpoint(tradeServiceKey, "node-b-1", "127.0.0.1", 19102, "node-b", System.currentTimeMillis());

        RegistryServer registryServer = new RegistryServer("127.0.0.1", registryPort, 10_000);
        registryServer.start();
        try {
            RegistryClient registryClient = new RegistryClient("127.0.0.1", registryPort, 1_000);
            registryClient.register(userServiceKey, nodeA);
            registryClient.register(tradeServiceKey, nodeB);

            List<com.example.rpc.framework.protocol.RegistryResponse.ServiceSnapshot> snapshots = registryClient.listServices();
            assertEquals(2, snapshots.size(), "Registry service list should include all registered service keys");
            assertTrue(snapshots.stream().anyMatch(snapshot -> snapshot.serviceKey().equals(userServiceKey)
                            && snapshot.endpoints().stream().anyMatch(endpoint -> endpoint.instanceId().equals("node-a-1"))),
                    "Service list should include node-a for the user service");
            assertTrue(snapshots.stream().anyMatch(snapshot -> snapshot.serviceKey().equals(tradeServiceKey)
                            && snapshot.endpoints().stream().anyMatch(endpoint -> endpoint.instanceId().equals("node-b-1"))),
                    "Service list should include node-b for the trade service");
        } finally {
            registryServer.close();
        }
    }

    private static void testTransparentRpcEndToEnd() throws Exception {
        Path tempDir = Files.createTempDirectory("transparent-rpc-tests");
        int registryPort = findFreePort();
        int providerPort = findFreePort();

        Path providerPropertiesPath = tempDir.resolve("provider-test.properties");
        writeProperties(providerPropertiesPath, Map.ofEntries(
                Map.entry("scan.base-package", "com.example.rpc.market.provider"),
                Map.entry("registry.host", "127.0.0.1"),
                Map.entry("registry.port", Integer.toString(registryPort)),
                Map.entry("registry.expiry-ms", "10000"),
                Map.entry("registry.heartbeat-ms", "3000"),
                Map.entry("registry.timeout-ms", "2000"),
                Map.entry("client.discovery-cache-ttl-ms", "10000"),
                Map.entry("rpc.timeout-ms", "3000"),
                Map.entry("provider.bind-host", "127.0.0.1"),
                Map.entry("provider.host", "127.0.0.1"),
                Map.entry("provider.port", Integer.toString(providerPort)),
                Map.entry("provider.name", "test-node")
        ));

        Path consumerPropertiesPath = tempDir.resolve("client-test.properties");
        writeProperties(consumerPropertiesPath, Map.ofEntries(
                Map.entry("scan.base-package", "com.example.rpc.testsupport.consumer"),
                Map.entry("registry.host", "127.0.0.1"),
                Map.entry("registry.port", Integer.toString(registryPort)),
                Map.entry("registry.expiry-ms", "10000"),
                Map.entry("registry.heartbeat-ms", "3000"),
                Map.entry("registry.timeout-ms", "2000"),
                Map.entry("client.discovery-cache-ttl-ms", "10000"),
                Map.entry("rpc.timeout-ms", "3000"),
                Map.entry("provider.bind-host", "127.0.0.1")
        ));

        RegistryServer registryServer = new RegistryServer("127.0.0.1", registryPort, 10_000);
        registryServer.start();
        try {
            withMarketProfile("test-node", "Test-RPC-Hub", "0.018", () -> {
                try (RpcProviderBootstrap providerBootstrap = RpcProviderBootstrap.start(
                        RpcProperties.load(providerPropertiesPath.toString())
                )) {
                    RpcConsumerBootstrap consumerBootstrap = RpcConsumerBootstrap.start(
                            RpcProperties.load(consumerPropertiesPath.toString())
                    );
                    TestRpcProbe probe = consumerBootstrap.applicationContext().getBean(TestRpcProbe.class);

                    UserAccountService.LoginResult login = probe.login("linzheng", "123456");
                    assertEquals("test-node", login.providerId(),
                            "Remote login should return the provider id exposed by the provider bootstrap");

                    MarketplaceCatalogService.CatalogSearchResult search = probe.searchSwitch();
                    assertEquals(1, search.totalCount(), "Remote search should return the seeded Switch listing");
                    assertTrue(search.notices().stream().anyMatch(text -> text.contains("Test-RPC-Hub")),
                            "Remote search should preserve provider-side fulfillment hub data");

                    TradeWorkflowService.OrderPreview preview = probe.previewSwitchOrder(login.user().userId());
                    assertEquals("test-node", preview.providerId(),
                            "Remote preview should be routed through the running provider");
                    assertEquals(157_480, preview.totalCent(),
                            "Remote preview should match the local pricing calculation");
                }
            });
        } finally {
            registryServer.close();
            deleteRecursively(tempDir);
        }
    }

    private static int findFreePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        }
    }

    private static void writeProperties(Path path, Map<String, String> values) throws IOException {
        Properties properties = new Properties();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            properties.setProperty(entry.getKey(), entry.getValue());
        }
        try (var outputStream = Files.newOutputStream(path)) {
            properties.store(outputStream, "generated by FrameworkTestMain");
        }
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (var paths = Files.walk(root)) {
            paths.sorted((left, right) -> right.getNameCount() - left.getNameCount())
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException exception) {
                            throw new IllegalStateException("Failed to delete " + path, exception);
                        }
                    });
        }
    }

    private static void withMarketProfile(String nodeId, String fulfillmentHub, String serviceFeeRate, ThrowingRunnable action)
            throws Exception {
        Map<String, String> previous = new LinkedHashMap<>();
        List<String> keys = List.of(
                "demo.node.id",
                "demo.market.fulfillment-hub",
                "demo.market.service-fee-rate"
        );
        for (String key : keys) {
            previous.put(key, System.getProperty(key));
        }

        System.setProperty("demo.node.id", nodeId);
        System.setProperty("demo.market.fulfillment-hub", fulfillmentHub);
        System.setProperty("demo.market.service-fee-rate", serviceFeeRate);
        try {
            action.run();
        } finally {
            for (String key : keys) {
                String value = previous.get(key);
                if (value == null) {
                    System.clearProperty(key);
                } else {
                    System.setProperty(key, value);
                }
            }
        }
    }

    private static <T extends Throwable> T expectThrows(Class<T> expectedType, ThrowingRunnable action) {
        try {
            action.run();
        } catch (Throwable throwable) {
            if (expectedType.isInstance(throwable)) {
                return expectedType.cast(throwable);
            }
            throw new AssertionError("Expected " + expectedType.getName() + " but caught " + throwable, throwable);
        }
        throw new AssertionError("Expected " + expectedType.getName() + " to be thrown");
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " Expected: " + expected + ", actual: " + actual);
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void assertContains(String text, String expectedFragment, String message) {
        if (text == null || !text.contains(expectedFragment)) {
            throw new AssertionError(message + " Missing fragment: " + expectedFragment + ". Actual text: " + text);
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static final class TestSuite {
        private int passed;
        private int failed;

        void run(String name, ThrowingRunnable test) throws Exception {
            try {
                test.run();
                passed++;
                System.out.println("[通过] " + name);
            } catch (Throwable throwable) {
                failed++;
                System.out.println("[失败] " + name);
                throwable.printStackTrace(System.out);
                throw throwable instanceof Exception exception ? exception : new Exception(throwable);
            }
        }

        void finish() {
            System.out.println("自动化测试汇总: 通过=" + passed + ", 失败=" + failed);
            if (failed > 0) {
                throw new IllegalStateException("Framework test suite failed");
            }
        }
    }
}
