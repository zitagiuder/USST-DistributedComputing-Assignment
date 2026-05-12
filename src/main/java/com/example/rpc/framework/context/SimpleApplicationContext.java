package com.example.rpc.framework.context;

import com.example.rpc.framework.annotation.Inject;
import com.example.rpc.framework.annotation.LocalComponent;
import com.example.rpc.framework.annotation.RpcReference;
import com.example.rpc.framework.annotation.RpcService;
import com.example.rpc.framework.discovery.ServiceDirectory;
import com.example.rpc.framework.network.SocketRpcClient;
import com.example.rpc.framework.proxy.RemoteProxyFactory;
import com.example.rpc.framework.util.ServiceKey;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class SimpleApplicationContext {
    private final List<Object> beans = new ArrayList<>();
    private final ServiceDirectory serviceDirectory;
    private final SocketRpcClient rpcClient;

    private SimpleApplicationContext(String basePackage, ServiceDirectory serviceDirectory, SocketRpcClient rpcClient) {
        this.serviceDirectory = serviceDirectory;
        this.rpcClient = rpcClient;
        initialize(requireBasePackage(basePackage));
    }

    public static SimpleApplicationContext forLocal(String basePackage) {
        return new SimpleApplicationContext(basePackage, null, null);
    }

    public static SimpleApplicationContext forRpc(
            String basePackage,
            ServiceDirectory serviceDirectory,
            SocketRpcClient rpcClient
    ) {
        return new SimpleApplicationContext(
                basePackage,
                Objects.requireNonNull(serviceDirectory, "serviceDirectory is required for RPC mode"),
                Objects.requireNonNull(rpcClient, "rpcClient is required for RPC mode")
        );
    }

    public <T> T getBean(Class<T> targetType) {
        for (Object bean : beans) {
            if (targetType.isAssignableFrom(bean.getClass())) {
                return targetType.cast(bean);
            }
        }
        throw new IllegalArgumentException("No bean found for type " + targetType.getName());
    }

    public Map<String, Object> getRpcServices() {
        Map<String, Object> services = new LinkedHashMap<>();
        for (Object bean : beans) {
            RpcService rpcService = bean.getClass().getAnnotation(RpcService.class);
            if (rpcService == null) {
                continue;
            }
            services.put(ServiceKey.of(rpcService.interfaceClass(), rpcService.version()), bean);
        }
        return services;
    }

    private void initialize(String basePackage) {
        List<Class<?>> candidateClasses = ClassScanner.scan(basePackage).stream()
                .filter(this::isManagedComponent)
                .toList();
        for (Class<?> candidateClass : candidateClasses) {
            beans.add(createInstance(candidateClass));
        }
        for (Object bean : beans) {
            injectFields(bean);
        }
    }

    private boolean isManagedComponent(Class<?> candidateClass) {
        return candidateClass.isAnnotationPresent(LocalComponent.class)
                || candidateClass.isAnnotationPresent(RpcService.class);
    }

    private Object createInstance(Class<?> candidateClass) {
        try {
            return candidateClass.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Managed component must have a no-arg constructor: " + candidateClass.getName(), exception);
        }
    }

    private void injectFields(Object bean) {
        for (Field field : bean.getClass().getDeclaredFields()) {
            if (field.isAnnotationPresent(Inject.class)) {
                setField(bean, field, resolveLocalDependency(field.getType()));
            }
            if (field.isAnnotationPresent(RpcReference.class)) {
                ensureRpcInfrastructure(bean, field);
                RpcReference rpcReference = field.getAnnotation(RpcReference.class);
                Object proxy = RemoteProxyFactory.create(
                        field.getType(),
                        rpcReference.version(),
                        rpcReference.timeoutMs(),
                        serviceDirectory,
                        rpcClient
                );
                setField(bean, field, proxy);
            }
        }
    }

    private String requireBasePackage(String basePackage) {
        if (basePackage == null || basePackage.isBlank()) {
            throw new IllegalArgumentException("basePackage must not be blank");
        }
        return basePackage;
    }

    private void ensureRpcInfrastructure(Object bean, Field field) {
        if (serviceDirectory != null && rpcClient != null) {
            return;
        }
        throw new IllegalStateException(
                "Field " + bean.getClass().getName() + "." + field.getName()
                        + " is annotated with @RpcReference, but the application context was created without RPC infrastructure. "
                        + "Use SimpleApplicationContext.forRpc(...) or switch the field to @Inject for local wiring."
        );
    }

    private Object resolveLocalDependency(Class<?> dependencyType) {
        for (Object bean : beans) {
            if (dependencyType.isAssignableFrom(bean.getClass())) {
                return bean;
            }
        }
        throw new IllegalArgumentException("No local bean found for type " + dependencyType.getName());
    }

    private void setField(Object bean, Field field, Object value) {
        try {
            field.setAccessible(true);
            field.set(bean, value);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Failed to inject field " + field.getName() + " on " + bean.getClass().getName(), exception);
        }
    }
}
