package com.example.rpc.framework.protocol;

public record RpcResponse(
        String requestId,
        boolean success,
        Object returnValue,
        String returnTypeName,
        String errorType,
        String errorMessage
) {
}
