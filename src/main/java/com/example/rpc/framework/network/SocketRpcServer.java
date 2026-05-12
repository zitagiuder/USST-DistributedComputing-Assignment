package com.example.rpc.framework.network;

import com.example.rpc.framework.protocol.RpcRequest;
import com.example.rpc.framework.protocol.RpcResponse;
import com.example.rpc.framework.observability.RpcCallLogger;
import com.example.rpc.framework.util.ClassResolver;

import java.io.EOFException;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.SocketException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.example.rpc.framework.serialize.JsonCodec.convertValue;

public final class SocketRpcServer implements AutoCloseable {
    private final String bindHost;
    private final int port;
    private final Map<String, Object> services;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final ExecutorService requestExecutor = Executors.newVirtualThreadPerTaskExecutor();
    private ServerSocket serverSocket;
    private Thread acceptThread;

    public SocketRpcServer(String bindHost, int port, Map<String, Object> services) {
        this.bindHost = bindHost;
        this.port = port;
        this.services = services;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            serverSocket = new ServerSocket();
            serverSocket.bind(new InetSocketAddress(bindHost, port));
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to bind RPC server on " + bindHost + ":" + port, exception);
        }
        acceptThread = Thread.ofPlatform().name("rpc-accept-" + port).start(() -> {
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
    }

    private void handle(Socket socket) {
        try (socket) {
            RpcRequest request = JsonFramedSocket.read(socket.getInputStream(), RpcRequest.class);
            RpcResponse response = invoke(request);
            JsonFramedSocket.write(socket.getOutputStream(), response);
        } catch (Exception exception) {
            if (!isExpectedDisconnect(exception)) {
                exception.printStackTrace();
            }
        }
    }

    private RpcResponse invoke(RpcRequest request) {
        long startedAt = System.nanoTime();
        Object service = services.get(request.serviceKey());
        if (service == null) {
            RpcResponse response = new RpcResponse(request.requestId(), false, null, null,
                    "SERVICE_NOT_FOUND", "Service not found: " + request.serviceKey());
            recordRequest(request, startedAt, false, response.errorMessage());
            return response;
        }
        try {
            Class<?>[] parameterTypes = resolveParameterTypes(request.parameterTypeNames());
            Method method = service.getClass().getMethod(request.methodName(), parameterTypes);
            Object[] arguments = convertArguments(request.arguments(), parameterTypes);
            Object returnValue = method.invoke(service, arguments);
            RpcResponse response = new RpcResponse(request.requestId(), true, returnValue, method.getReturnType().getName(), null, null);
            recordRequest(request, startedAt, true, "request handled");
            return response;
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getTargetException();
            RpcResponse response = new RpcResponse(request.requestId(), false, null, null,
                    cause.getClass().getName(), cause.getMessage());
            recordRequest(request, startedAt, false, response.errorMessage());
            return response;
        } catch (Exception exception) {
            RpcResponse response = new RpcResponse(request.requestId(), false, null, null,
                    exception.getClass().getName(), exception.getMessage());
            recordRequest(request, startedAt, false, response.errorMessage());
            return response;
        }
    }

    private void recordRequest(RpcRequest request, long startedAt, boolean success, String message) {
        long durationMillis = (System.nanoTime() - startedAt) / 1_000_000;
        RpcCallLogger.record("server", request.serviceKey(), request.methodName(), bindHost + ":" + port,
                durationMillis, success, message);
        System.out.println("[RPC] " + (success ? "成功" : "失败") + " "
                + request.serviceKey() + "#" + request.methodName()
                + " requestId=" + request.requestId()
                + " 耗时=" + durationMillis + "ms"
                + (message == null || message.isBlank() ? "" : " 消息=" + localizeLogMessage(message)));
    }

    private String localizeLogMessage(String message) {
        return switch (message) {
            case "request handled" -> "请求已处理";
            default -> message;
        };
    }

    private Class<?>[] resolveParameterTypes(List<String> parameterTypeNames) {
        Class<?>[] parameterTypes = new Class<?>[parameterTypeNames.size()];
        for (int index = 0; index < parameterTypeNames.size(); index++) {
            parameterTypes[index] = ClassResolver.resolve(parameterTypeNames.get(index));
        }
        return parameterTypes;
    }

    private Object[] convertArguments(List<Object> arguments, Class<?>[] parameterTypes) {
        List<Object> safeArguments = arguments == null ? List.of() : arguments;
        List<Object> converted = new ArrayList<>(safeArguments.size());
        for (int index = 0; index < safeArguments.size(); index++) {
            converted.add(convertValue(safeArguments.get(index), parameterTypes[index]));
        }
        return converted.toArray();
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
}
