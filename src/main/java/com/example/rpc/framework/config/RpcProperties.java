package com.example.rpc.framework.config;

import java.util.Properties;

public final class RpcProperties {
    private final String basePackage;
    private final String registryHost;
    private final int registryPort;
    private final String providerHost;
    private final int providerPort;
    private final String bindHost;
    private final String providerName;
    private final long heartbeatIntervalMs;
    private final long registryExpiryMs;
    private final long discoveryCacheTtlMs;
    private final int registryTimeoutMs;
    private final int rpcTimeoutMs;

    private RpcProperties(Properties properties) {
        this.basePackage = require(properties, "scan.base-package");
        this.registryHost = properties.getProperty("registry.host", "127.0.0.1").trim();
        this.registryPort = parseInt(properties, "registry.port", 18080);
        this.providerHost = properties.getProperty("provider.host", "").trim();
        this.providerPort = parseInt(properties, "provider.port", 19090);
        this.bindHost = properties.getProperty("provider.bind-host", "0.0.0.0").trim();
        this.providerName = properties.getProperty("provider.name", "provider").trim();
        this.heartbeatIntervalMs = parseLong(properties, "registry.heartbeat-ms", 3_000L);
        this.registryExpiryMs = parseLong(properties, "registry.expiry-ms", 10_000L);
        this.discoveryCacheTtlMs = parseLong(properties, "client.discovery-cache-ttl-ms", 10_000L);
        this.registryTimeoutMs = parseInt(properties, "registry.timeout-ms", 2_000);
        this.rpcTimeoutMs = parseInt(properties, "rpc.timeout-ms", 3_000);
    }

    public static RpcProperties load(String location) {
        return new RpcProperties(PropertyLoader.load(location));
    }

    public String basePackage() {
        return basePackage;
    }

    public String registryHost() {
        return registryHost;
    }

    public int registryPort() {
        return registryPort;
    }

    public String providerHost() {
        return providerHost;
    }

    public int providerPort() {
        return providerPort;
    }

    public String bindHost() {
        return bindHost;
    }

    public String providerName() {
        return providerName;
    }

    public long heartbeatIntervalMs() {
        return heartbeatIntervalMs;
    }

    public long registryExpiryMs() {
        return registryExpiryMs;
    }

    public long discoveryCacheTtlMs() {
        return discoveryCacheTtlMs;
    }

    public int registryTimeoutMs() {
        return registryTimeoutMs;
    }

    public int rpcTimeoutMs() {
        return rpcTimeoutMs;
    }

    private static String require(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing required property: " + key);
        }
        return value.trim();
    }

    private static int parseInt(Properties properties, String key, int defaultValue) {
        String value = properties.getProperty(key);
        return value == null || value.isBlank() ? defaultValue : Integer.parseInt(value.trim());
    }

    private static long parseLong(Properties properties, String key, long defaultValue) {
        String value = properties.getProperty(key);
        return value == null || value.isBlank() ? defaultValue : Long.parseLong(value.trim());
    }
}
