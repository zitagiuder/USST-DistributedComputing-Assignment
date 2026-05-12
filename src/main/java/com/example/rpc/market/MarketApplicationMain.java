package com.example.rpc.market;

import com.example.rpc.framework.bootstrap.RpcConsumerBootstrap;
import com.example.rpc.framework.config.PropertyLoader;
import com.example.rpc.framework.config.RpcProperties;
import com.example.rpc.framework.context.SimpleApplicationContext;
import com.example.rpc.market.api.MarketplaceCatalogService;
import com.example.rpc.market.api.SellerCenterService;
import com.example.rpc.market.api.TradeWorkflowService;
import com.example.rpc.market.api.UserAccountService;
import com.example.rpc.market.app.InMemoryInteractionHistory;
import com.example.rpc.market.app.MarketplaceScenarioRunner;
import com.example.rpc.market.client.MarketplaceCliApplication;

import java.util.Arrays;
import java.util.Locale;
import java.util.Properties;

public final class MarketApplicationMain {
    private static final String DEFAULT_CONFIG = "src/main/resources/app-local.properties";

    private MarketApplicationMain() {
    }

    public static void main(String[] args) {
        String location = DEFAULT_CONFIG;
        String[] commandArgs = args;
        if (args.length > 0 && args[0].endsWith(".properties")) {
            location = args[0];
            commandArgs = Arrays.copyOfRange(args, 1, args.length);
        }

        Properties raw = PropertyLoader.load(location);
        String mode = raw.getProperty("app.mode", "local").trim().toLowerCase(Locale.ROOT);
        switch (mode) {
            case "local" -> runLocal(raw, commandArgs);
            case "rpc", "remote" -> runRpc(location, commandArgs);
            default -> throw new IllegalArgumentException("Unsupported app.mode: " + mode + ". Use local or rpc.");
        }
    }

    private static void runLocal(Properties raw, String[] commandArgs) {
        setSystemProperty(raw, "demo.node.id", "local-app");
        setSystemProperty(raw, "demo.market.service-fee-rate", "0.018");
        setSystemProperty(raw, "demo.market.fulfillment-hub", "Local-Campus-Service-Desk");

        SimpleApplicationContext context = SimpleApplicationContext.forLocal(require(raw, "scan.base-package"));
        MarketplaceScenarioRunner runner = new MarketplaceScenarioRunner(
                context.getBean(UserAccountService.class),
                context.getBean(MarketplaceCatalogService.class),
                context.getBean(TradeWorkflowService.class),
                context.getBean(SellerCenterService.class),
                new InMemoryInteractionHistory()
        );

        if (commandArgs.length == 0 || "demo".equals(commandArgs[0])) {
            System.out.println("正在运行本地直连版校园二手交易演示...");
        }
        runner.run(commandArgs);
    }

    private static void runRpc(String location, String[] commandArgs) {
        RpcProperties properties = RpcProperties.load(location);
        RpcConsumerBootstrap bootstrap = RpcConsumerBootstrap.start(properties);
        MarketplaceCliApplication application = bootstrap.applicationContext().getBean(MarketplaceCliApplication.class);

        if (commandArgs.length == 0 || "demo".equals(commandArgs[0])) {
            System.out.println("正在运行透明 RPC 版校园二手交易演示...");
        }
        application.run(commandArgs);
    }

    private static void setSystemProperty(Properties raw, String key, String defaultValue) {
        System.setProperty(key, raw.getProperty(key, defaultValue).trim());
    }

    private static String require(Properties raw, String key) {
        String value = raw.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing required property: " + key);
        }
        return value.trim();
    }
}
