package com.example.rpc.framework.protocol;

import java.util.List;

public record RegistryResponse(
        boolean success,
        String message,
        List<ServiceEndpoint> endpoints,
        List<ServiceSnapshot> services
) {
    public RegistryResponse(boolean success, String message, List<ServiceEndpoint> endpoints) {
        this(success, message, endpoints, List.of());
    }

    public record ServiceSnapshot(
            String serviceKey,
            List<ServiceEndpoint> endpoints,
            long lastSeenAt
    ) {
    }
}
