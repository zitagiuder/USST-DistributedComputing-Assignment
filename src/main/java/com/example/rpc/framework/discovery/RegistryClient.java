package com.example.rpc.framework.discovery;

import com.example.rpc.framework.network.JsonFramedSocket;
import com.example.rpc.framework.protocol.RegistryRequest;
import com.example.rpc.framework.protocol.RegistryResponse;
import com.example.rpc.framework.protocol.RegistryResponse.ServiceSnapshot;
import com.example.rpc.framework.protocol.ServiceEndpoint;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;

public final class RegistryClient {
    private final String host;
    private final int port;
    private final int timeoutMs;

    public RegistryClient(String host, int port, int timeoutMs) {
        this.host = host;
        this.port = port;
        this.timeoutMs = timeoutMs;
    }

    public void register(String serviceKey, ServiceEndpoint endpoint) {
        RegistryResponse response = send(new RegistryRequest("REGISTER", serviceKey, endpoint, endpoint.instanceId()));
        ensureSuccess(response);
    }

    public void heartbeat(String serviceKey, String instanceId) {
        RegistryResponse response = send(new RegistryRequest("HEARTBEAT", serviceKey, null, instanceId));
        ensureSuccess(response);
    }

    public List<ServiceEndpoint> lookup(String serviceKey) {
        RegistryResponse response = send(new RegistryRequest("LOOKUP", serviceKey, null, null));
        ensureSuccess(response);
        return response.endpoints() == null ? List.of() : response.endpoints();
    }

    public List<ServiceSnapshot> listServices() {
        RegistryResponse response = send(new RegistryRequest("LIST", null, null, null));
        ensureSuccess(response);
        return response.services() == null ? List.of() : response.services();
    }

    private RegistryResponse send(RegistryRequest request) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            socket.setSoTimeout(timeoutMs);
            JsonFramedSocket.write(socket.getOutputStream(), request);
            return JsonFramedSocket.read(socket.getInputStream(), RegistryResponse.class);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to communicate with registry " + host + ":" + port, exception);
        }
    }

    private static void ensureSuccess(RegistryResponse response) {
        if (response == null || !response.success()) {
            throw new IllegalStateException(response == null ? "Registry returned null response" : response.message());
        }
    }
}
