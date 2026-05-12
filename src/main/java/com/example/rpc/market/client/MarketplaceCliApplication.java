package com.example.rpc.market.client;

import com.example.rpc.framework.annotation.Inject;
import com.example.rpc.framework.annotation.LocalComponent;
import com.example.rpc.framework.annotation.RpcReference;
import com.example.rpc.market.api.MarketplaceCatalogService;
import com.example.rpc.market.api.SellerCenterService;
import com.example.rpc.market.api.TradeWorkflowService;
import com.example.rpc.market.api.UserAccountService;
import com.example.rpc.market.app.MarketplaceScenarioRunner;

@LocalComponent
public final class MarketplaceCliApplication {
    @RpcReference
    private UserAccountService userAccountService;

    @RpcReference
    private MarketplaceCatalogService catalogService;

    @RpcReference
    private TradeWorkflowService tradeWorkflowService;

    @RpcReference
    private SellerCenterService sellerCenterService;

    @Inject
    private HistoryStore historyStore;

    public void run(String[] args) {
        MarketplaceScenarioRunner runner = createRunner();
        runner.run(args);
    }

    public MarketplaceScenarioRunner createRunner() {
        return new MarketplaceScenarioRunner(
                userAccountService,
                catalogService,
                tradeWorkflowService,
                sellerCenterService,
                historyStore
        );
    }
}
