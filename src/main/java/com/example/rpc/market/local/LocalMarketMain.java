package com.example.rpc.market.local;

import com.example.rpc.framework.context.SimpleApplicationContext;
import com.example.rpc.market.api.MarketplaceCatalogService;
import com.example.rpc.market.api.SellerCenterService;
import com.example.rpc.market.api.TradeWorkflowService;
import com.example.rpc.market.api.UserAccountService;
import com.example.rpc.market.app.MarketplaceScenarioRunner;
import com.example.rpc.market.client.HistoryStore;

public final class LocalMarketMain {
    private LocalMarketMain() {
    }

    public static void main(String[] args) {
        System.setProperty("demo.node.id", "local-app");
        System.setProperty("demo.market.service-fee-rate", "0.018");
        System.setProperty("demo.market.fulfillment-hub", "Local-Campus-Service-Desk");

        SimpleApplicationContext context = SimpleApplicationContext.forLocal("com.example.rpc.market.provider");
        UserAccountService userAccountService = context.getBean(UserAccountService.class);
        MarketplaceCatalogService catalogService = context.getBean(MarketplaceCatalogService.class);
        TradeWorkflowService tradeWorkflowService = context.getBean(TradeWorkflowService.class);
        SellerCenterService sellerCenterService = context.getBean(SellerCenterService.class);

        if (args.length == 0 || "demo".equals(args[0])) {
            System.out.println("正在运行本地直连版校园二手交易演示...");
        }

        MarketplaceScenarioRunner runner = new MarketplaceScenarioRunner(
                userAccountService,
                catalogService,
                tradeWorkflowService,
                sellerCenterService,
                new HistoryStore()
        );
        runner.run(args);
    }
}
