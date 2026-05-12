package com.example.rpc.market.api;

import java.util.List;

public interface TradeWorkflowService {
    OrderPreview previewOrder(OrderPreviewRequest request);

    OrderReceipt submitOrder(OrderSubmitRequest request);

    record OrderPreviewRequest(
            String buyerId,
            String itemId,
            int quantity,
            String deliveryMode,
            String paymentMode,
            boolean inspectBeforePay
    ) {
    }

    record OrderPreview(
            String providerId,
            String itemId,
            String itemTitle,
            String buyerName,
            String sellerName,
            int quantity,
            int itemSubtotalCent,
            int platformFeeCent,
            int deliveryFeeCent,
            int riskControlScore,
            int totalCent,
            String meetupPoint,
            List<String> checkpoints,
            String recommendation
    ) {
    }

    record OrderSubmitRequest(
            String buyerId,
            String itemId,
            int quantity,
            String deliveryMode,
            String paymentMode,
            boolean inspectBeforePay,
            String contactCode
    ) {
    }

    record OrderReceipt(
            String providerId,
            String orderNo,
            String status,
            String itemTitle,
            String buyerName,
            String sellerName,
            int totalCent,
            String meetupPoint,
            String fulfillmentHub,
            List<String> timeline,
            String verificationNote
    ) {
    }
}
