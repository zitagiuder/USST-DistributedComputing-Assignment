package com.example.rpc.framework.util;

import java.net.InetAddress;

public final class HostResolver {
    private HostResolver() {
    }

    public static String resolveAdvertisedHost(String configuredHost) {
        if (configuredHost != null && !configuredHost.isBlank()) {
            return configuredHost.trim();
        }
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (Exception ignored) {
            return "127.0.0.1";
        }
    }
}
