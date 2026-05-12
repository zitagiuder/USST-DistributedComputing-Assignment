package com.example.rpc.framework.network;

import com.example.rpc.framework.protocol.RpcRequest;
import com.example.rpc.framework.protocol.RpcResponse;
import com.example.rpc.framework.protocol.ServiceEndpoint;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

public final class SocketRpcClient {
    public RpcResponse invoke(ServiceEndpoint endpoint, RpcRequest request, int timeoutMs) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(endpoint.host(), endpoint.port()), timeoutMs);
            socket.setSoTimeout(timeoutMs);
            JsonFramedSocket.write(socket.getOutputStream(), request);
            return JsonFramedSocket.read(socket.getInputStream(), RpcResponse.class);
        }
    }
}
