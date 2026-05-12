package com.example.rpc.market.provider;

public final class MarketNodeProfile {
    private MarketNodeProfile() {
    }

    public static String providerId() {
        return System.getProperty("demo.node.id", "provider");
    }

    public static double serviceFeeRate() {
        return Double.parseDouble(System.getProperty("demo.market.service-fee-rate", "0.018"));
    }

    public static String fulfillmentHub() {
        return System.getProperty("demo.market.fulfillment-hub", "Yangpu-Service-Desk");
    }
}
