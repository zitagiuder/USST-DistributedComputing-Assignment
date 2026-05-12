package com.example.rpc.framework.observability;

public record RpcCallLog(
        long timestampMillis,
        String side,
        String serviceKey,
        String methodName,
        String endpoint,
        long durationMillis,
        boolean success,
        String message
) {
}
