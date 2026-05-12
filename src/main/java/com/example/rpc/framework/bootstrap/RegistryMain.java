package com.example.rpc.framework.bootstrap;

import com.example.rpc.framework.config.RpcProperties;
import com.example.rpc.framework.discovery.RegistryServer;

import java.util.concurrent.CountDownLatch;

public final class RegistryMain {
    private RegistryMain() {
    }

    public static void main(String[] args) throws InterruptedException {
        String location = args.length > 0 ? args[0] : "src/main/resources/registry.properties";
        RpcProperties properties = RpcProperties.load(location);
        RegistryServer registryServer = new RegistryServer(
                properties.bindHost(),
                properties.registryPort(),
                properties.registryExpiryMs()
        );
        registryServer.start();
        Runtime.getRuntime().addShutdownHook(new Thread(registryServer::close));
        System.out.println("Registry 已启动，监听 " + properties.bindHost() + ":" + properties.registryPort());
        new CountDownLatch(1).await();
    }
}
