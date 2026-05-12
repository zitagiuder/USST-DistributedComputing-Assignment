package com.example.rpc.framework.protocol;

public record RegistryRequest(
        String action,
        String serviceKey,
        ServiceEndpoint endpoint,
        String instanceId
) {
}
