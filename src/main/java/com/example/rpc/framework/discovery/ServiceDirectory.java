package com.example.rpc.framework.discovery;

import com.example.rpc.framework.protocol.ServiceEndpoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class ServiceDirectory {
    private final RegistryClient registryClient;
    private final long cacheTtlMs;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> cursors = new ConcurrentHashMap<>();

    public ServiceDirectory(RegistryClient registryClient, long cacheTtlMs) {
        this.registryClient = registryClient;
        this.cacheTtlMs = cacheTtlMs;
    }

    public List<ServiceEndpoint> resolve(String serviceKey, boolean forceRefresh) {
        long now = System.currentTimeMillis();
        CacheEntry existing = cache.get(serviceKey);
        if (!forceRefresh && existing != null && existing.expireAt > now && !existing.endpoints.isEmpty()) {
            return existing.endpoints;
        }
        try {
            List<ServiceEndpoint> fetched = registryClient.lookup(serviceKey);
            if (!fetched.isEmpty()) {
                cache.put(serviceKey, new CacheEntry(List.copyOf(fetched), now + cacheTtlMs));
                return fetched;
            }
        } catch (RuntimeException exception) {
            if (existing != null && !existing.endpoints.isEmpty()) {
                return existing.endpoints;
            }
            throw exception;
        }
        if (existing != null && !existing.endpoints.isEmpty()) {
            return existing.endpoints;
        }
        return List.of();
    }

    public int nextCursor(String serviceKey) {
        return cursors.computeIfAbsent(serviceKey, key -> new AtomicInteger()).getAndIncrement();
    }

    public void markFailed(String serviceKey, ServiceEndpoint failedEndpoint) {
        cache.computeIfPresent(serviceKey, (key, current) -> {
            List<ServiceEndpoint> remaining = new ArrayList<>();
            for (ServiceEndpoint endpoint : current.endpoints) {
                if (!endpoint.instanceId().equals(failedEndpoint.instanceId())) {
                    remaining.add(endpoint);
                }
            }
            return remaining.isEmpty() ? null : new CacheEntry(List.copyOf(remaining), System.currentTimeMillis() + cacheTtlMs);
        });
    }

    private record CacheEntry(List<ServiceEndpoint> endpoints, long expireAt) {
    }
}
