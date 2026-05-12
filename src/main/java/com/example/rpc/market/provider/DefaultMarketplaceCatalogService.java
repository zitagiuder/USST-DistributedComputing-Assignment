package com.example.rpc.market.provider;

import com.example.rpc.framework.annotation.Inject;
import com.example.rpc.framework.annotation.RpcService;
import com.example.rpc.market.api.MarketplaceCatalogService;

import java.util.List;

@RpcService(interfaceClass = MarketplaceCatalogService.class)
public final class DefaultMarketplaceCatalogService implements MarketplaceCatalogService {
    @Inject
    private MarketplaceRepository repository;

    @Override
    public CatalogSearchResult search(SearchItemsRequest request) {
        SearchItemsRequest safeRequest = request == null
                ? new SearchItemsRequest("", "", "", false, 0)
                : request;
        List<ItemCard> items = repository.search(safeRequest).stream()
                .map(item -> {
                    MarketplaceRepository.StoredUser seller = repository.findUser(item.sellerId());
                    return new ItemCard(
                            item.itemId(),
                            item.title(),
                            item.category(),
                            item.campus(),
                            item.priceCent(),
                            seller.username(),
                            item.conditionLabel(),
                            item.negotiable(),
                            item.statusTag(),
                            item.tags()
                    );
                })
                .toList();
        return new CatalogSearchResult(
                MarketNodeProfile.providerId(),
                normalizeKeyword(safeRequest.keyword()),
                items.size(),
                items,
                List.of(
                        "Results are filtered from the campus second-hand inventory replica.",
                        "Current fulfillment desk: " + MarketNodeProfile.fulfillmentHub()
                )
        );
    }

    @Override
    public ItemDetailResult getItemDetail(String itemId) {
        MarketplaceRepository.StoredItem item = repository.findItem(itemId);
        MarketplaceRepository.StoredUser seller = repository.findUser(item.sellerId());
        ItemDetail detail = new ItemDetail(
                item.itemId(),
                item.title(),
                item.category(),
                item.description(),
                item.campus(),
                item.priceCent(),
                seller.userId(),
                seller.username(),
                seller.reputationScore(),
                item.conditionLabel(),
                item.negotiable(),
                item.stock(),
                item.tags(),
                item.deliveryModes(),
                item.pickupNote(),
                item.postedAt()
        );
        return new ItemDetailResult(
                MarketNodeProfile.providerId(),
                detail,
                List.of(
                        "Seller reputation >= " + seller.reputationScore(),
                        "Inspection policy available through " + MarketNodeProfile.fulfillmentHub()
                )
        );
    }

    private String normalizeKeyword(String keyword) {
        return keyword == null || keyword.isBlank() ? "(all)" : keyword.trim();
    }
}
