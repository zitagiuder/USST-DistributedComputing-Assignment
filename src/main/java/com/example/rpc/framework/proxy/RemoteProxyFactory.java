package com.example.rpc.framework.proxy;

import com.example.rpc.framework.discovery.ServiceDirectory;
import com.example.rpc.framework.network.SocketRpcClient;

import java.lang.reflect.Proxy;

public final class RemoteProxyFactory {
    private RemoteProxyFactory() {
    }

    @SuppressWarnings("unchecked")
    public static <T> T create(
            Class<T> serviceInterface,
            String version,
            int timeoutMs,
            ServiceDirectory serviceDirectory,
            SocketRpcClient rpcClient
    ) {
        return (T) Proxy.newProxyInstance(
                serviceInterface.getClassLoader(),
                new Class<?>[]{serviceInterface},
                new RemoteInvocationHandler(serviceInterface, version, timeoutMs, serviceDirectory, rpcClient)
        );
    }
}
