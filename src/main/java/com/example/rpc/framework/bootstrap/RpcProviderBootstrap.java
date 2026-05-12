package com.example.rpc.framework.bootstrap;

import com.example.rpc.framework.config.RpcProperties;
import com.example.rpc.framework.context.SimpleApplicationContext;
import com.example.rpc.framework.discovery.RegistryClient;
import com.example.rpc.framework.discovery.ServiceDirectory;
import com.example.rpc.framework.network.SocketRpcClient;
import com.example.rpc.framework.network.SocketRpcServer;
import com.example.rpc.framework.protocol.ServiceEndpoint;
import com.example.rpc.framework.util.HostResolver;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class RpcProviderBootstrap implements AutoCloseable {
    private final SocketRpcServer rpcServer;
    private final ScheduledExecutorService heartbeatExecutor;

    private RpcProviderBootstrap(SocketRpcServer rpcServer, ScheduledExecutorService heartbeatExecutor) {
        this.rpcServer = rpcServer;
        this.heartbeatExecutor = heartbeatExecutor;
    }

    public static RpcProviderBootstrap start(RpcProperties properties) {
        RegistryClient registryClient = new RegistryClient(
                properties.registryHost(),
                properties.registryPort(),
                properties.registryTimeoutMs()
        );
        ServiceDirectory serviceDirectory = new ServiceDirectory(registryClient, properties.discoveryCacheTtlMs());
        SocketRpcClient rpcClient = new SocketRpcClient();
        SimpleApplicationContext applicationContext = SimpleApplicationContext.forRpc(
                properties.basePackage(),
                serviceDirectory,
                rpcClient
        );
        Map<String, Object> services = applicationContext.getRpcServices();
        SocketRpcServer rpcServer = new SocketRpcServer(properties.bindHost(), properties.providerPort(), services);
        rpcServer.start();

        String advertisedHost = HostResolver.resolveAdvertisedHost(properties.providerHost());
        String instanceId = properties.providerName() + "-" + UUID.randomUUID();
        Map<String, ServiceEndpoint> endpoints = new LinkedHashMap<>();
        for (String serviceKey : services.keySet()) {
            ServiceEndpoint endpoint = new ServiceEndpoint(
                    serviceKey,
                    instanceId,
                    advertisedHost,
                    properties.providerPort(),
                    properties.providerName(),
                    System.currentTimeMillis()
            );
            registryClient.register(serviceKey, endpoint);
            endpoints.put(serviceKey, endpoint);
        }

        ScheduledExecutorService heartbeatExecutor = Executors.newSingleThreadScheduledExecutor();
        heartbeatExecutor.scheduleAtFixedRate(() -> {
            for (Map.Entry<String, ServiceEndpoint> entry : endpoints.entrySet()) {
                try {
                    registryClient.heartbeat(entry.getKey(), entry.getValue().instanceId());
                } catch (RuntimeException exception) {
                    System.err.println("Heartbeat failed for " + entry.getKey() + ": " + exception.getMessage());
                }
            }
        }, properties.heartbeatIntervalMs(), properties.heartbeatIntervalMs(), TimeUnit.MILLISECONDS);

        return new RpcProviderBootstrap(rpcServer, heartbeatExecutor);
    }

    @Override
    public void close() {
        heartbeatExecutor.close();
        rpcServer.close();
    }
}
