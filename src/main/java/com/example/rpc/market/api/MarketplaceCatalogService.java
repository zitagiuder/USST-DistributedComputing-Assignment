package com.example.rpc.market.api;

import java.util.List;

public interface MarketplaceCatalogService {
    CatalogSearchResult search(SearchItemsRequest request);

    ItemDetailResult getItemDetail(String itemId);

    record SearchItemsRequest(
            String keyword,
            String category,
            String campus,
            boolean onlyNegotiable,
            int maxPriceCent
    ) {
    }

    record ItemCard(
            String itemId,
            String title,
            String category,
            String campus,
            int priceCent,
            String sellerName,
            String conditionLabel,
            boolean negotiable,
            String statusTag,
            List<String> tags
    ) {
    }

    record CatalogSearchResult(
            String providerId,
            String normalizedKeyword,
            int totalCount,
            List<ItemCard> items,
            List<String> notices
    ) {
    }

    record ItemDetail(
            String itemId,
            String title,
            String category,
            String description,
            String campus,
            int priceCent,
            String sellerId,
            String sellerName,
            int sellerReputation,
            String conditionLabel,
            boolean negotiable,
            int stock,
            List<String> tags,
            List<String> deliveryModes,
            String pickupNote,
            String postedAt
    ) {
    }

    record ItemDetailResult(
            String providerId,
            ItemDetail item,
            List<String> serviceHighlights
    ) {
    }
}
