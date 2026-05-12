package com.example.rpc.market.provider;

import com.example.rpc.framework.bootstrap.RpcProviderBootstrap;
import com.example.rpc.framework.config.PropertyLoader;
import com.example.rpc.framework.config.RpcProperties;

import java.util.Properties;
import java.util.concurrent.CountDownLatch;

public final class ProviderMain {
    private ProviderMain() {
    }

    public static void main(String[] args) throws InterruptedException {
        String location = args.length > 0 ? args[0] : "src/main/resources/provider-node-a.properties";
        Properties raw = PropertyLoader.load(location);
        System.setProperty("demo.node.id", raw.getProperty("provider.name", "provider"));
        System.setProperty("demo.market.service-fee-rate", raw.getProperty("demo.market.service-fee-rate", "0.018"));
        System.setProperty("demo.market.fulfillment-hub", raw.getProperty("demo.market.fulfillment-hub", "Yangpu-Service-Desk"));

        RpcProperties properties = RpcProperties.load(location);
        RpcProviderBootstrap bootstrap = RpcProviderBootstrap.start(properties);
        Runtime.getRuntime().addShutdownHook(new Thread(bootstrap::close));
        System.out.println("Marketplace Provider 已启动: " + properties.providerName()
                + "，监听 " + properties.bindHost() + ":" + properties.providerPort());
        new CountDownLatch(1).await();
    }
}
