package com.example.rpc.market.client;

import com.example.rpc.framework.bootstrap.RpcConsumerBootstrap;
import com.example.rpc.framework.config.RpcProperties;
import com.example.rpc.framework.context.SimpleApplicationContext;

import java.util.Arrays;

public final class MarketClientMain {
    private MarketClientMain() {
    }

    public static void main(String[] args) {
        String location = "src/main/resources/client.properties";
        String[] commandArgs = args;
        if (args.length > 0 && args[0].endsWith(".properties")) {
            location = args[0];
            commandArgs = Arrays.copyOfRange(args, 1, args.length);
        }

        RpcProperties properties = RpcProperties.load(location);
        RpcConsumerBootstrap bootstrap = RpcConsumerBootstrap.start(properties);
        SimpleApplicationContext applicationContext = bootstrap.applicationContext();
        MarketplaceCliApplication application = applicationContext.getBean(MarketplaceCliApplication.class);

        if (commandArgs.length == 0 || "demo".equals(commandArgs[0])) {
            System.out.println("正在运行透明 RPC 版校园二手交易演示...");
        }
        application.run(commandArgs);
    }
}
