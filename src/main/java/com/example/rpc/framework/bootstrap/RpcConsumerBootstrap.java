package com.example.rpc.framework.bootstrap;

import com.example.rpc.framework.config.RpcProperties;
import com.example.rpc.framework.context.SimpleApplicationContext;
import com.example.rpc.framework.discovery.RegistryClient;
import com.example.rpc.framework.discovery.ServiceDirectory;
import com.example.rpc.framework.network.SocketRpcClient;

public final class RpcConsumerBootstrap {
    private final SimpleApplicationContext applicationContext;

    private RpcConsumerBootstrap(SimpleApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    public static RpcConsumerBootstrap start(RpcProperties properties) {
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
        return new RpcConsumerBootstrap(applicationContext);
    }

    public SimpleApplicationContext applicationContext() {
        return applicationContext;
    }
}
