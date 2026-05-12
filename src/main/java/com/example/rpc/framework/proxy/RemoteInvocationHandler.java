package com.example.rpc.framework.proxy;

import com.example.rpc.framework.discovery.ServiceDirectory;
import com.example.rpc.framework.network.SocketRpcClient;
import com.example.rpc.framework.observability.RpcCallLogger;
import com.example.rpc.framework.protocol.RpcRequest;
import com.example.rpc.framework.protocol.RpcResponse;
import com.example.rpc.framework.protocol.ServiceEndpoint;
import com.example.rpc.framework.serialize.JsonCodec;
import com.example.rpc.framework.util.ServiceKey;

import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class RemoteInvocationHandler implements InvocationHandler {
    private final Class<?> serviceInterface;
    private final String serviceKey;
    private final int timeoutMs;
    private final ServiceDirectory serviceDirectory;
    private final SocketRpcClient rpcClient;

    public RemoteInvocationHandler(
            Class<?> serviceInterface,
            String version,
            int timeoutMs,
            ServiceDirectory serviceDirectory,
            SocketRpcClient rpcClient
    ) {
        this.serviceInterface = serviceInterface;
        this.serviceKey = ServiceKey.of(serviceInterface, version);
        this.timeoutMs = timeoutMs;
        this.serviceDirectory = serviceDirectory;
        this.rpcClient = rpcClient;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (method.getDeclaringClass() == Object.class) {
            return handleObjectMethod(proxy, method, args);
        }
        RpcRequest request = new RpcRequest(
                UUID.randomUUID().toString(),
                serviceKey,
                method.getName(),
                Arrays.stream(method.getParameterTypes()).map(Class::getName).toList(),
                args == null ? List.of() : List.of(args)
        );

        List<ServiceEndpoint> candidates = new ArrayList<>(serviceDirectory.resolve(serviceKey, false));
        if (candidates.isEmpty()) {
            throw new IllegalStateException("No provider available for " + serviceKey);
        }

        Set<String> attempted = new HashSet<>();
        IOException lastTransportError = null;
        int safetyRounds = Math.max(1, candidates.size() + 1);
        for (int round = 0; round < safetyRounds; round++) {
            if (candidates.isEmpty()) {
                break;
            }
            int start = Math.floorMod(serviceDirectory.nextCursor(serviceKey), candidates.size());
            boolean sentRequest = false;
            for (int offset = 0; offset < candidates.size(); offset++) {
                ServiceEndpoint endpoint = candidates.get((start + offset) % candidates.size());
                if (!attempted.add(endpoint.instanceId())) {
                    continue;
                }
                sentRequest = true;
                long startedAt = System.nanoTime();
                String endpointName = endpoint.nodeName() + "@" + endpoint.host() + ":" + endpoint.port();
                try {
                    RpcResponse response = rpcClient.invoke(endpoint, request, timeoutMs);
                    long durationMillis = (System.nanoTime() - startedAt) / 1_000_000;
                    if (!response.success()) {
                        RpcCallLogger.record("client", serviceKey, method.getName(), endpointName,
                                durationMillis, false, response.errorMessage());
                        throw new RemoteServiceException("Remote error [" + response.errorType() + "]: " + response.errorMessage());
                    }
                    RpcCallLogger.record("client", serviceKey, method.getName(), endpointName,
                            durationMillis, true, "remote call completed");
                    if (method.getReturnType() == void.class) {
                        return null;
                    }
                    return JsonCodec.convertValue(response.returnValue(), method.getGenericReturnType());
                } catch (IOException exception) {
                    long durationMillis = (System.nanoTime() - startedAt) / 1_000_000;
                    RpcCallLogger.record("client", serviceKey, method.getName(), endpointName,
                            durationMillis, false, exception.getMessage());
                    lastTransportError = exception;
                    serviceDirectory.markFailed(serviceKey, endpoint);
                }
            }
            if (!sentRequest) {
                break;
            }
            candidates = new ArrayList<>(serviceDirectory.resolve(serviceKey, true));
        }
        throw new IllegalStateException("All providers failed for " + serviceInterface.getName(), lastTransportError);
    }

    private Object handleObjectMethod(Object proxy, Method method, Object[] args) {
        return switch (method.getName()) {
            case "toString" -> "RemoteProxy[" + serviceKey + "]";
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> throw new UnsupportedOperationException(method.getName());
        };
    }
}
