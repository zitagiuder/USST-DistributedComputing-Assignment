package com.example.rpc.market.console;

import com.example.rpc.framework.bootstrap.RpcConsumerBootstrap;
import com.example.rpc.framework.config.PropertyLoader;
import com.example.rpc.framework.config.RpcProperties;
import com.example.rpc.framework.context.SimpleApplicationContext;
import com.example.rpc.framework.discovery.RegistryClient;
import com.example.rpc.framework.observability.RpcCallLog;
import com.example.rpc.framework.observability.RpcCallLogger;
import com.example.rpc.framework.protocol.RegistryResponse.ServiceSnapshot;
import com.example.rpc.framework.protocol.ServiceEndpoint;
import com.example.rpc.market.api.MarketplaceCatalogService;
import com.example.rpc.market.api.SellerCenterService;
import com.example.rpc.market.api.TradeWorkflowService;
import com.example.rpc.market.api.UserAccountService;
import com.example.rpc.market.app.InMemoryInteractionHistory;
import com.example.rpc.market.app.CliStyle;
import com.example.rpc.market.app.MarketplaceScenarioRunner;
import com.example.rpc.market.client.MarketplaceCliApplication;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Scanner;

public final class MarketConsoleMain {
    private static final String DEFAULT_LOCAL_CONFIG = "src/main/resources/app-local.properties";
    private static final String DEFAULT_RPC_CONFIG = "src/main/resources/client.properties";
    private static final Path RUNTIME_DIR = Path.of(".runtime", "rpc-demo");

    private final Scanner scanner;
    private final String localConfigPath;
    private final String rpcConfigPath;
    private Mode mode = Mode.LOCAL;
    private MarketplaceScenarioRunner localRunner;
    private MarketplaceScenarioRunner rpcRunner;

    private MarketConsoleMain(Scanner scanner, String localConfigPath, String rpcConfigPath) {
        this.scanner = scanner;
        this.localConfigPath = localConfigPath;
        this.rpcConfigPath = rpcConfigPath;
    }

    public static void main(String[] args) {
        String localConfigPath = DEFAULT_LOCAL_CONFIG;
        String rpcConfigPath = DEFAULT_RPC_CONFIG;
        if (args.length > 0 && !args[0].isBlank()) {
            rpcConfigPath = args[0];
        }
        if (args.length > 1 && !args[1].isBlank()) {
            localConfigPath = args[1];
        }

        MarketConsoleMain console = new MarketConsoleMain(new Scanner(System.in, StandardCharsets.UTF_8), localConfigPath, rpcConfigPath);
        console.run();
    }

    private void run() {
        printBanner();
        while (true) {
            printMenu();
            String choice = prompt("请选择");
            try {
                switch (choice) {
                    case "1" -> showRegistryServices();
                    case "2" -> showNodeStatus();
                    case "3" -> showRecentLogs();
                    case "4" -> switchMode();
                    case "5" -> runBusinessOperation();
                    case "6" -> stopProviderNode();
                    case "7" -> runFullDemo();
                    case "0", "q", "quit", "exit" -> {
                        printSuccess("已退出控制台。");
                        return;
                    }
                    default -> printWarning("无法识别的选项: " + choice);
                }
            } catch (Exception exception) {
                printError("错误: " + friendlyError(exception));
            }
            System.out.println();
        }
    }

    private void printMenu() {
        printSection("主菜单");
        System.out.println("当前模式: " + styledMode());
        printMenuItem("1", "查看注册中心服务");
        printMenuItem("2", "查看 Registry / Provider 节点状态");
        printMenuItem("3", "查看最近 RPC 调用日志");
        printMenuItem("4", "切换调用模式");
        printMenuItem("5", "执行业务操作");
        printMenuItem("6", "停止本机模拟 Provider");
        printMenuItem("7", "运行完整业务流程");
        printMenuItem("0", "退出");
    }

    private void showRegistryServices() {
        printSection("注册中心服务列表");
        RegistryClient registryClient = registryClient();
        List<ServiceSnapshot> services = registryClient.listServices();
        if (services.isEmpty()) {
            printWarning("Registry 可访问，但当前没有已注册服务。");
            return;
        }
        for (ServiceSnapshot service : services) {
            System.out.println(accent("服务: ") + service.serviceKey());
            System.out.println("  " + accent("最近心跳") + ": " + Instant.ofEpochMilli(service.lastSeenAt()));
            System.out.println("  " + accent("Provider 节点"));
            for (ServiceEndpoint endpoint : service.endpoints()) {
                System.out.println("    - " + success(endpoint.nodeName())
                        + " | 实例=" + endpoint.instanceId()
                        + " | 地址=" + CliStyle.provider(endpoint.host() + ":" + endpoint.port())
                        + " | 注册时间=" + Instant.ofEpochMilli(endpoint.registeredAt()));
            }
        }
    }

    private void showNodeStatus() {
        printSection("节点状态");
        System.out.println(accent("远程拓扑配置:"));
        RpcProperties properties = RpcProperties.load(rpcConfigPath);
        System.out.println("  Registry: " + properties.registryHost() + ":" + properties.registryPort());
        printPortStatus("registry", properties.registryHost(), properties.registryPort());
        printPortStatus("provider-node-a 本机模拟", "127.0.0.1", 19091);
        printPortStatus("provider-node-b 本机模拟", "127.0.0.1", 19092);
        System.out.println(accent("远程部署目标:"));
        System.out.println("  服务器 A: Registry + Provider node-a");
        System.out.println("  服务器 B: Provider node-b");
        System.out.println("  当前控制台运行在本机。");
    }

    private void printPortStatus(String name, String host, int port) {
        boolean open = PortProbe.isOpen(host, port, 500);
        String status = open ? success("监听中") : danger("不可达");
        System.out.println("  " + name + " " + host + ":" + port + " " + status);
    }

    private void showRecentLogs() {
        printSection("最近 RPC 调用日志");
        List<RpcCallLog> logs = RpcCallLogger.recent(30);
        if (logs.isEmpty()) {
            printWarning("当前控制台进程还没有记录到 RPC 调用。");
        } else {
            for (RpcCallLog log : logs) {
                System.out.println(formatLog(log));
            }
        }
        printRuntimeLogTail("provider-node-a.stdout.log");
        printRuntimeLogTail("provider-node-b.stdout.log");
        printRuntimeLogTail("provider-node-a.stderr.log");
        printRuntimeLogTail("provider-node-b.stderr.log");
    }

    private void printRuntimeLogTail(String fileName) {
        Path path = RUNTIME_DIR.resolve(fileName);
        if (!Files.exists(path)) {
            return;
        }
        System.out.println();
        System.out.println(accent(path + " 日志尾部:"));
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            int fromIndex = Math.max(0, lines.size() - 8);
            for (String line : lines.subList(fromIndex, lines.size())) {
                System.out.println(dim("  " + line));
            }
        } catch (IOException exception) {
            printError("  读取日志失败: " + exception.getMessage());
        }
    }

    private void switchMode() {
        String next = prompt("模式 [local/rpc]");
        if ("local".equalsIgnoreCase(next)) {
            mode = Mode.LOCAL;
        } else if ("rpc".equalsIgnoreCase(next) || "remote".equalsIgnoreCase(next)) {
            mode = Mode.RPC;
        } else {
            printWarning("请输入 local 或 rpc。");
            return;
        }
        System.out.println("当前模式: " + styledMode());
    }

    private void runBusinessOperation() {
        printSection("业务操作");
        printMenuItem("1", "用户登录");
        printMenuItem("2", "搜索商品");
        printMenuItem("3", "查看商品详情");
        printMenuItem("4", "预览订单");
        printMenuItem("5", "提交订单");
        printMenuItem("6", "查看卖家看板");
        String choice = prompt("请选择");
        MarketplaceScenarioRunner runner = runner();
        String result = switch (choice) {
            case "1" -> runner.loginText(
                    promptDefault("用户名", "linzheng"),
                    promptDefault("密码", "123456")
            );
            case "2" -> runner.searchText(
                    promptDefault("关键词", "switch"),
                    promptDefault("商品分类", "DIGITAL"),
                    promptDefault("校区", ""),
                    parseBoolean(promptDefault("仅看可议价 [true/false]", "false")),
                    parsePriceToCent(promptDefault("最高价格/元，0 表示不限", "3000"))
            );
            case "3" -> runner.detailText(promptDefault("商品编号", "IT1002"));
            case "4" -> runner.previewText(
                    promptDefault("买家编号", "U1001"),
                    promptDefault("商品编号", "IT1002"),
                    Integer.parseInt(promptDefault("数量", "1")),
                    promptDefault("配送方式", "SELF_PICKUP"),
                    promptDefault("支付方式", "ESCROW"),
                    parseBoolean(promptDefault("见面验货后付款 [true/false]", "true"))
            );
            case "5" -> runner.submitText(
                    promptDefault("买家编号", "U1001"),
                    promptDefault("商品编号", "IT1002"),
                    Integer.parseInt(promptDefault("数量", "1")),
                    promptDefault("配送方式", "SELF_PICKUP"),
                    promptDefault("支付方式", "ESCROW"),
                    parseBoolean(promptDefault("见面验货后付款 [true/false]", "true")),
                    promptDefault("联系暗号", "LZ-2026")
            );
            case "6" -> runner.dashboardText(promptDefault("卖家编号", "U2002"));
            default -> "无法识别的业务操作: " + choice;
        };
        System.out.println();
        System.out.println(result);
    }

    private void stopProviderNode() {
        printSection("停止本机模拟 Provider");
        System.out.println("此操作只会停止 scripts/start-rpc-demo.ps1 -KeepAlive 启动的本机模拟 Provider。");
        System.out.println("真实服务器请在 Server A 或 Server B 上手动停止 ProviderMain。");
        String node = prompt("Provider 节点 [provider-node-a/provider-node-b]");
        if (!"provider-node-a".equals(node) && !"provider-node-b".equals(node)) {
            printWarning("这里只能停止 provider-node-a 或 provider-node-b。");
            return;
        }
        Path metadataPath = RUNTIME_DIR.resolve(node + ".json");
        if (!Files.exists(metadataPath)) {
            printWarning("没有找到 " + node + " 的本机运行元数据。");
            return;
        }
        try {
            String json = Files.readString(metadataPath, StandardCharsets.UTF_8);
            long pid = extractLongField(json, "pid");
            ProcessHandle.of(pid).ifPresentOrElse(handle -> {
                handle.destroy();
                if (handle.isAlive()) {
                    handle.destroyForcibly();
                }
                printSuccess("已停止 " + node + ", pid=" + pid + "。");
            }, () -> printWarning(node + " pid=" + pid + " 当前未运行。"));
            Files.deleteIfExists(metadataPath);
        } catch (IOException exception) {
            throw new IllegalStateException("停止 " + node + " 失败", exception);
        }
    }

    private void runFullDemo() {
        System.out.print(runner().runDemoText());
    }

    private MarketplaceScenarioRunner runner() {
        if (mode == Mode.LOCAL) {
            if (localRunner == null) {
                localRunner = createLocalRunner();
            }
            return localRunner;
        }
        if (rpcRunner == null) {
            rpcRunner = createRpcRunner();
        }
        return rpcRunner;
    }

    private MarketplaceScenarioRunner createLocalRunner() {
        Properties raw = PropertyLoader.load(localConfigPath);
        System.setProperty("demo.node.id", raw.getProperty("demo.node.id", "local-app").trim());
        System.setProperty("demo.market.service-fee-rate", raw.getProperty("demo.market.service-fee-rate", "0.018").trim());
        System.setProperty("demo.market.fulfillment-hub",
                raw.getProperty("demo.market.fulfillment-hub", "Local-Campus-Service-Desk").trim());
        SimpleApplicationContext context = SimpleApplicationContext.forLocal(require(raw, "scan.base-package"));
        return new MarketplaceScenarioRunner(
                context.getBean(UserAccountService.class),
                context.getBean(MarketplaceCatalogService.class),
                context.getBean(TradeWorkflowService.class),
                context.getBean(SellerCenterService.class),
                new InMemoryInteractionHistory()
        );
    }

    private MarketplaceScenarioRunner createRpcRunner() {
        RpcConsumerBootstrap bootstrap = RpcConsumerBootstrap.start(RpcProperties.load(rpcConfigPath));
        MarketplaceCliApplication application = bootstrap.applicationContext().getBean(MarketplaceCliApplication.class);
        return application.createRunner();
    }

    private RegistryClient registryClient() {
        RpcProperties properties = RpcProperties.load(rpcConfigPath);
        return new RegistryClient(properties.registryHost(), properties.registryPort(), properties.registryTimeoutMs());
    }

    private String prompt(String label) {
        System.out.print(promptText(label));
        if (!scanner.hasNextLine()) {
            System.out.println();
            return "0";
        }
        return cleanInput(scanner.nextLine());
    }

    private String promptDefault(String label, String defaultValue) {
        System.out.print(promptText(label + " [" + defaultValue + "]"));
        if (!scanner.hasNextLine()) {
            System.out.println();
            return defaultValue;
        }
        String value = cleanInput(scanner.nextLine());
        return value.isEmpty() ? defaultValue : value;
    }

    private String cleanInput(String value) {
        return value == null ? "" : value.replace("\uFEFF", "").trim();
    }

    private String friendlyError(Exception exception) {
        String providerError = findMessageInCauseChain(exception, "No provider available");
        if (providerError == null) {
            providerError = findMessageInCauseChain(exception, "All providers failed");
        }
        if (providerError != null) {
            return "该服务暂无可用 Provider。 " + providerError;
        }

        String refusedError = findMessageInCauseChain(exception, "Connection refused");
        if (refusedError != null) {
            return "连接被拒绝，请检查 Registry / Provider 是否已启动。 " + refusedError;
        }

        Throwable cursor = exception;
        while (cursor.getCause() != null) {
            cursor = cursor.getCause();
        }
        String message = cursor.getMessage();
        if (message == null || message.isBlank()) {
            message = exception.getMessage();
        }
        if (message == null || message.isBlank()) {
            message = exception.getClass().getName();
        }
        return message;
    }

    private String findMessageInCauseChain(Throwable exception, String fragment) {
        Throwable cursor = exception;
        while (cursor != null) {
            String message = cursor.getMessage();
            if (message != null && message.contains(fragment)) {
                return message;
            }
            cursor = cursor.getCause();
        }
        return null;
    }

    private int parsePriceToCent(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        double yuan = Double.parseDouble(value);
        return (int) Math.round(yuan * 100);
    }

    private boolean parseBoolean(String value) {
        return Boolean.parseBoolean(value.toLowerCase(Locale.ROOT));
    }

    private void printBanner() {
        System.out.println(accent("=============================================="));
        System.out.println(accent(" 校园二手交易 RPC 控制台"));
        System.out.println(accent("=============================================="));
        printKeyValue("本地配置", localConfigPath);
        printKeyValue("RPC 配置", rpcConfigPath);
    }

    private void printSection(String title) {
        System.out.println();
        System.out.println(CliStyle.section(title));
    }

    private void printMenuItem(String number, String label) {
        System.out.println(accent("[" + number + "]") + " " + label);
    }

    private void printKeyValue(String key, String value) {
        System.out.println(dim(key + ": ") + value);
    }

    private void printSuccess(String message) {
        System.out.println(success(message));
    }

    private void printWarning(String message) {
        System.out.println(warning(message));
    }

    private void printError(String message) {
        System.out.println(danger(message));
    }

    private String styledMode() {
        return mode == Mode.LOCAL ? success(mode.label()) : CliStyle.provider(mode.label());
    }

    private String promptText(String label) {
        return accent(label) + "> ";
    }

    private String formatLog(RpcCallLog log) {
        String side = switch (log.side()) {
            case "client" -> "客户端";
            case "server" -> "服务端";
            default -> log.side();
        };
        String status = log.success() ? success("成功") : danger("失败");
        return "%s %s %s %s %s 耗时=%dms %s".formatted(
                Instant.ofEpochMilli(log.timestampMillis()),
                dim(side),
                status,
                log.serviceKey() + "#" + log.methodName(),
                accent(log.endpoint()),
                log.durationMillis(),
                localizeLogMessage(log.message())
        );
    }

    private String localizeLogMessage(String message) {
        if (message == null || message.isBlank()) {
            return "";
        }
        return switch (message) {
            case "remote call completed" -> "远程调用完成";
            case "request handled" -> "请求已处理";
            default -> message;
        };
    }

    private static String accent(String text) {
        return CliStyle.accent(text);
    }

    private static String success(String text) {
        return CliStyle.success(text);
    }

    private static String warning(String text) {
        return CliStyle.warning(text);
    }

    private static String danger(String text) {
        return CliStyle.danger(text);
    }

    private static String dim(String text) {
        return CliStyle.dim(text);
    }

    private String require(Properties raw, String key) {
        String value = raw.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing required property: " + key);
        }
        return value.trim();
    }

    private long extractLongField(String json, String fieldName) {
        String needle = "\"" + fieldName + "\"";
        int fieldIndex = json.indexOf(needle);
        if (fieldIndex < 0) {
            throw new IllegalArgumentException("Missing field " + fieldName + " in runtime metadata");
        }
        int colonIndex = json.indexOf(':', fieldIndex + needle.length());
        if (colonIndex < 0) {
            throw new IllegalArgumentException("Invalid runtime metadata for " + fieldName);
        }
        int valueStart = colonIndex + 1;
        while (valueStart < json.length() && Character.isWhitespace(json.charAt(valueStart))) {
            valueStart++;
        }
        int valueEnd = valueStart;
        while (valueEnd < json.length() && Character.isDigit(json.charAt(valueEnd))) {
            valueEnd++;
        }
        return Long.parseLong(json.substring(valueStart, valueEnd));
    }

    private enum Mode {
        LOCAL("本地直连 (local)"),
        RPC("远程 RPC (rpc)");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        String label() {
            return label;
        }
    }
}
