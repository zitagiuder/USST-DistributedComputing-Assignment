package com.example.rpc.framework.discovery;

import com.example.rpc.framework.network.JsonFramedSocket;
import com.example.rpc.framework.protocol.RegistryRequest;
import com.example.rpc.framework.protocol.RegistryResponse;
import com.example.rpc.framework.protocol.RegistryResponse.ServiceSnapshot;
import com.example.rpc.framework.protocol.ServiceEndpoint;

import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.SocketException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class RegistryServer implements AutoCloseable {
    private final String bindHost;
    private final int port;
    private final long expiryMs;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Map<String, Map<String, RegisteredService>> services = new ConcurrentHashMap<>();
    private final ExecutorService requestExecutor = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService sweeper = Executors.newSingleThreadScheduledExecutor();
    private ServerSocket serverSocket;
    private Thread acceptThread;

    public RegistryServer(String bindHost, int port, long expiryMs) {
        this.bindHost = bindHost;
        this.port = port;
        this.expiryMs = expiryMs;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            serverSocket = new ServerSocket();
            serverSocket.bind(new InetSocketAddress(bindHost, port));
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to bind registry on " + bindHost + ":" + port, exception);
        }
        acceptThread = Thread.ofPlatform().name("registry-accept-" + port).start(() -> {
            while (running.get()) {
                try {
                    Socket socket = serverSocket.accept();
                    requestExecutor.submit(() -> handle(socket));
                } catch (IOException exception) {
                    if (running.get()) {
                        exception.printStackTrace();
                    }
                }
            }
        });
        sweeper.scheduleAtFixedRate(this::pruneAll, expiryMs, Math.max(1_000L, expiryMs / 2), TimeUnit.MILLISECONDS);
    }

    private void handle(Socket socket) {
        try (socket) {
            RegistryRequest request = JsonFramedSocket.read(socket.getInputStream(), RegistryRequest.class);
            RegistryResponse response = process(request);
            JsonFramedSocket.write(socket.getOutputStream(), response);
        } catch (Exception exception) {
            if (!isExpectedDisconnect(exception)) {
                exception.printStackTrace();
            }
        }
    }

    private RegistryResponse process(RegistryRequest request) {
        if (request == null || request.action() == null) {
            return new RegistryResponse(false, "Invalid registry request", List.of());
        }
        return switch (request.action()) {
            case "REGISTER" -> register(request);
            case "HEARTBEAT" -> heartbeat(request);
            case "LOOKUP" -> lookup(request.serviceKey());
            case "LIST" -> listServices();
            default -> new RegistryResponse(false, "Unsupported action: " + request.action(), List.of());
        };
    }

    private RegistryResponse register(RegistryRequest request) {
        if (request.serviceKey() == null || request.endpoint() == null) {
            return new RegistryResponse(false, "REGISTER requires serviceKey and endpoint", List.of());
        }
        services.computeIfAbsent(request.serviceKey(), key -> new ConcurrentHashMap<>())
                .put(request.endpoint().instanceId(), new RegisteredService(request.endpoint(), System.currentTimeMillis()));
        return new RegistryResponse(true, "registered", List.of());
    }

    private RegistryResponse heartbeat(RegistryRequest request) {
        Map<String, RegisteredService> serviceInstances = services.get(request.serviceKey());
        if (serviceInstances == null) {
            return new RegistryResponse(false, "Unknown service key: " + request.serviceKey(), List.of());
        }
        RegisteredService existing = serviceInstances.get(request.instanceId());
        if (existing == null) {
            return new RegistryResponse(false, "Unknown instance id: " + request.instanceId(), List.of());
        }
        serviceInstances.put(request.instanceId(), new RegisteredService(existing.endpoint, System.currentTimeMillis()));
        return new RegistryResponse(true, "heartbeat", List.of());
    }

    private RegistryResponse lookup(String serviceKey) {
        prune(serviceKey);
        Map<String, RegisteredService> serviceInstances = services.get(serviceKey);
        if (serviceInstances == null || serviceInstances.isEmpty()) {
            return new RegistryResponse(true, "no providers", List.of());
        }
        List<ServiceEndpoint> endpoints = new ArrayList<>();
        for (RegisteredService registeredService : serviceInstances.values()) {
            endpoints.add(registeredService.endpoint);
        }
        endpoints.sort(Comparator.comparing(ServiceEndpoint::nodeName).thenComparing(ServiceEndpoint::instanceId));
        return new RegistryResponse(true, "ok", List.copyOf(endpoints));
    }

    private RegistryResponse listServices() {
        pruneAll();
        List<ServiceSnapshot> snapshots = new ArrayList<>();
        List<String> serviceKeys = new ArrayList<>(services.keySet());
        serviceKeys.sort(String::compareTo);
        for (String serviceKey : serviceKeys) {
            Map<String, RegisteredService> serviceInstances = services.get(serviceKey);
            if (serviceInstances == null || serviceInstances.isEmpty()) {
                continue;
            }
            List<RegisteredService> registeredServices = new ArrayList<>(serviceInstances.values());
            registeredServices.sort(Comparator.comparing((RegisteredService service) -> service.endpoint.nodeName())
                    .thenComparing(service -> service.endpoint.instanceId()));
            List<ServiceEndpoint> endpoints = new ArrayList<>();
            long lastSeenAt = 0L;
            for (RegisteredService registeredService : registeredServices) {
                endpoints.add(registeredService.endpoint);
                lastSeenAt = Math.max(lastSeenAt, registeredService.lastSeen);
            }
            snapshots.add(new ServiceSnapshot(serviceKey, List.copyOf(endpoints), lastSeenAt));
        }
        return new RegistryResponse(true, "ok", List.of(), List.copyOf(snapshots));
    }

    private void pruneAll() {
        for (String serviceKey : services.keySet()) {
            prune(serviceKey);
        }
    }

    private void prune(String serviceKey) {
        Map<String, RegisteredService> serviceInstances = services.get(serviceKey);
        if (serviceInstances == null) {
            return;
        }
        long now = System.currentTimeMillis();
        serviceInstances.entrySet().removeIf(entry -> now - entry.getValue().lastSeen > expiryMs);
        if (serviceInstances.isEmpty()) {
            services.remove(serviceKey);
        }
    }

    @Override
    public void close() {
        running.set(false);
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
        requestExecutor.close();
        sweeper.close();
    }

    private boolean isExpectedDisconnect(Exception exception) {
        if (exception instanceof EOFException) {
            return true;
        }
        if (exception instanceof SocketException) {
            String message = exception.getMessage();
            return message != null && (
                    message.contains("Connection reset")
                            || message.contains("An existing connection was forcibly closed")
                            || message.contains("Socket closed")
            );
        }
        return false;
    }

    private record RegisteredService(ServiceEndpoint endpoint, long lastSeen) {
    }
}
