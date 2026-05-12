package com.example.rpc.framework.protocol;

public record ServiceEndpoint(
        String serviceKey,
        String instanceId,
        String host,
        int port,
        String nodeName,
        long registeredAt
) {
}
