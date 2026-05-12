package com.example.rpc.market.provider;

import com.example.rpc.framework.annotation.LocalComponent;

@LocalComponent
public final class MarketplacePricingPolicy {
    public int platformFee(int itemSubtotalCent, boolean inspectBeforePay) {
        double rate = MarketNodeProfile.serviceFeeRate();
        if (inspectBeforePay) {
            rate = Math.max(0.010, rate - 0.002);
        }
        return (int) Math.round(itemSubtotalCent * rate);
    }

    public int deliveryFee(String deliveryMode, int quantity) {
        int safeQuantity = Math.max(1, quantity);
        return switch (deliveryMode) {
            case "SELF_PICKUP" -> 0;
            case "CAMPUS_EXPRESS" -> 600 + Math.max(0, safeQuantity - 1) * 200;
            case "DORM_DROP" -> 900 + Math.max(0, safeQuantity - 1) * 300;
            default -> throw new IllegalArgumentException("Unsupported delivery mode: " + deliveryMode);
        };
    }

    public int riskScore(
            MarketplaceRepository.StoredUser buyer,
            MarketplaceRepository.StoredItem item,
            String deliveryMode,
            String paymentMode,
            boolean inspectBeforePay
    ) {
        int score = 28;
        if (!buyer.verified()) {
            score += 18;
        }
        if ("BANK_TRANSFER".equals(paymentMode)) {
            score += 20;
        }
        if ("DORM_DROP".equals(deliveryMode)) {
            score += 10;
        }
        if (!buyer.campus().equalsIgnoreCase(item.campus())) {
            score += 6;
        }
        if (inspectBeforePay) {
            score -= 14;
        }
        if (buyer.reputationScore() >= 90) {
            score -= 8;
        }
        if (!item.negotiable()) {
            score -= 3;
        }
        return Math.max(5, Math.min(95, score));
    }

    public String meetupPoint(MarketplaceRepository.StoredUser buyer, MarketplaceRepository.StoredItem item, String deliveryMode) {
        return switch (deliveryMode) {
            case "SELF_PICKUP" -> item.pickupNote();
            case "CAMPUS_EXPRESS" -> buyer.campus() + " express locker A3";
            case "DORM_DROP" -> buyer.campus() + " dorm service desk";
            default -> throw new IllegalArgumentException("Unsupported delivery mode: " + deliveryMode);
        };
    }

    public String recommendation(int riskScore, boolean inspectBeforePay, String paymentMode) {
        if (riskScore >= 60) {
            return "Use escrow and complete face-to-face inspection before releasing payment.";
        }
        if ("BANK_TRANSFER".equals(paymentMode) && !inspectBeforePay) {
            return "Buyer should request a live video confirmation before transfer.";
        }
        return "Current transaction path is stable. Confirm accessories and serial number on site.";
    }

    public String verificationNote(String paymentMode, boolean inspectBeforePay, String contactCode) {
        String paymentTip = switch (paymentMode) {
            case "ESCROW" -> "Escrow hold will be released after buyer confirmation.";
            case "CAMPUS_CARD" -> "Campus card transfer requires both parties to sign offline receipt.";
            case "BANK_TRANSFER" -> "Bank transfer should only happen after item inspection.";
            default -> "Payment mode recorded.";
        };
        String inspectTip = inspectBeforePay
                ? "Inspection-before-pay has been enabled for this order."
                : "Order is marked as no-inspection and carries higher dispute risk.";
        return paymentTip + " " + inspectTip + " Contact code: " + contactCode;
    }
}
