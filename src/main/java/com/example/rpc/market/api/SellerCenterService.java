package com.example.rpc.market.api;

import java.util.List;

public interface SellerCenterService {
    SellerDashboard getDashboard(String sellerId);

    record SellerDashboard(
            String providerId,
            String sellerId,
            String sellerName,
            int activeItemCount,
            int hotItemCount,
            int totalViewCount,
            List<MarketplaceCatalogService.ItemCard> activeItems,
            List<String> alerts
    ) {
    }
}
