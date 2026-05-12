package com.example.rpc.framework.protocol;

import java.util.List;

public record RpcRequest(
        String requestId,
        String serviceKey,
        String methodName,
        List<String> parameterTypeNames,
        List<Object> arguments
) {
}
