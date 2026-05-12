package com.example.rpc.market.provider;

import com.example.rpc.framework.annotation.Inject;
import com.example.rpc.framework.annotation.RpcService;
import com.example.rpc.market.api.TradeWorkflowService;

import java.util.List;
import java.util.Objects;

@RpcService(interfaceClass = TradeWorkflowService.class)
public final class DefaultTradeWorkflowService implements TradeWorkflowService {
    @Inject
    private MarketplaceRepository repository;

    @Inject
    private MarketplacePricingPolicy pricingPolicy;

    @Override
    public OrderPreview previewOrder(OrderPreviewRequest request) {
        PreviewContext context = buildPreviewContext(request);
        return new OrderPreview(
                MarketNodeProfile.providerId(),
                context.item.itemId(),
                context.item.title(),
                context.buyer.username(),
                context.seller.username(),
                context.quantity,
                context.itemSubtotalCent,
                context.platformFeeCent,
                context.deliveryFeeCent,
                context.riskScore,
                context.totalCent,
                context.meetupPoint,
                List.of(
                        "Provider replica: " + MarketNodeProfile.providerId(),
                        "Fulfillment desk: " + MarketNodeProfile.fulfillmentHub(),
                        "Payment mode: " + request.paymentMode(),
                        "Delivery mode: " + request.deliveryMode()
                ),
                pricingPolicy.recommendation(context.riskScore, request.inspectBeforePay(), request.paymentMode())
        );
    }

    @Override
    public OrderReceipt submitOrder(OrderSubmitRequest request) {
        PreviewContext context = buildPreviewContext(new OrderPreviewRequest(
                request.buyerId(),
                request.itemId(),
                request.quantity(),
                request.deliveryMode(),
                request.paymentMode(),
                request.inspectBeforePay()
        ));

        if (request.contactCode() == null || request.contactCode().isBlank()) {
            throw new IllegalArgumentException("Contact code must not be blank");
        }

        long token = Integer.toUnsignedLong(Objects.hash(
                request.buyerId(),
                request.itemId(),
                request.quantity(),
                request.deliveryMode(),
                request.paymentMode(),
                request.contactCode(),
                MarketNodeProfile.providerId()
        ));
        String orderNo = MarketNodeProfile.providerId().toUpperCase() + "-OD" + token;
        return new OrderReceipt(
                MarketNodeProfile.providerId(),
                orderNo,
                context.riskScore >= 60 ? "PENDING_REVIEW" : "WAITING_PICKUP",
                context.item.title(),
                context.buyer.username(),
                context.seller.username(),
                context.totalCent,
                context.meetupPoint,
                MarketNodeProfile.fulfillmentHub(),
                List.of(
                        "Order captured by " + MarketNodeProfile.providerId(),
                        "Seller confirmation SLA: within 30 minutes",
                        "Buyer verification code locked: " + request.contactCode(),
                        context.riskScore >= 60
                                ? "Manual review is required before releasing the order"
                                : "Order can proceed to meetup scheduling immediately"
                ),
                pricingPolicy.verificationNote(request.paymentMode(), request.inspectBeforePay(), request.contactCode())
        );
    }

    private PreviewContext buildPreviewContext(OrderPreviewRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Order request must not be null");
        }
        if (request.quantity() <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }

        MarketplaceRepository.StoredUser buyer = repository.findUser(request.buyerId());
        MarketplaceRepository.StoredItem item = repository.findItem(request.itemId());
        MarketplaceRepository.StoredUser seller = repository.findUser(item.sellerId());

        if (buyer.userId().equals(seller.userId())) {
            throw new IllegalArgumentException("Buyer and seller must be different users");
        }
        if (request.quantity() > item.stock()) {
            throw new IllegalArgumentException("Requested quantity exceeds available stock");
        }
        if (!item.deliveryModes().contains(request.deliveryMode())) {
            throw new IllegalArgumentException("Delivery mode not supported by item: " + request.deliveryMode());
        }

        int itemSubtotalCent = item.priceCent() * request.quantity();
        int platformFeeCent = pricingPolicy.platformFee(itemSubtotalCent, request.inspectBeforePay());
        int deliveryFeeCent = pricingPolicy.deliveryFee(request.deliveryMode(), request.quantity());
        int riskScore = pricingPolicy.riskScore(buyer, item, request.deliveryMode(), request.paymentMode(), request.inspectBeforePay());
        int totalCent = itemSubtotalCent + platformFeeCent + deliveryFeeCent;
        String meetupPoint = pricingPolicy.meetupPoint(buyer, item, request.deliveryMode());
        return new PreviewContext(
                buyer,
                seller,
                item,
                request.quantity(),
                itemSubtotalCent,
                platformFeeCent,
                deliveryFeeCent,
                riskScore,
                totalCent,
                meetupPoint
        );
    }

    private record PreviewContext(
            MarketplaceRepository.StoredUser buyer,
            MarketplaceRepository.StoredUser seller,
            MarketplaceRepository.StoredItem item,
            int quantity,
            int itemSubtotalCent,
            int platformFeeCent,
            int deliveryFeeCent,
            int riskScore,
            int totalCent,
            String meetupPoint
    ) {
    }
}
