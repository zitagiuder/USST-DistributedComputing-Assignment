package com.example.rpc.testsupport.consumer;

import com.example.rpc.framework.annotation.LocalComponent;
import com.example.rpc.framework.annotation.RpcReference;
import com.example.rpc.market.api.MarketplaceCatalogService;
import com.example.rpc.market.api.TradeWorkflowService;
import com.example.rpc.market.api.UserAccountService;

@LocalComponent
public final class TestRpcProbe {
    @RpcReference
    private UserAccountService userAccountService;

    @RpcReference
    private MarketplaceCatalogService catalogService;

    @RpcReference
    private TradeWorkflowService tradeWorkflowService;

    public UserAccountService.LoginResult login(String username, String password) {
        return userAccountService.login(new UserAccountService.AuthRequest(username, password));
    }

    public MarketplaceCatalogService.CatalogSearchResult searchSwitch() {
        return catalogService.search(new MarketplaceCatalogService.SearchItemsRequest(
                "switch",
                "DIGITAL",
                "",
                false,
                300_000
        ));
    }

    public TradeWorkflowService.OrderPreview previewSwitchOrder(String buyerId) {
        return tradeWorkflowService.previewOrder(new TradeWorkflowService.OrderPreviewRequest(
                buyerId,
                "IT1002",
                1,
                "SELF_PICKUP",
                "ESCROW",
                true
        ));
    }
}
