package com.example.rpc.framework.observability;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

public final class RpcCallLogger {
    private static final int MAX_ENTRIES = 200;
    private static final ConcurrentLinkedDeque<RpcCallLog> LOGS = new ConcurrentLinkedDeque<>();

    private RpcCallLogger() {
    }

    public static void record(
            String side,
            String serviceKey,
            String methodName,
            String endpoint,
            long durationMillis,
            boolean success,
            String message
    ) {
        LOGS.addLast(new RpcCallLog(
                System.currentTimeMillis(),
                side,
                serviceKey,
                methodName,
                endpoint,
                durationMillis,
                success,
                message == null ? "" : message
        ));
        while (LOGS.size() > MAX_ENTRIES) {
            LOGS.pollFirst();
        }
    }

    public static List<RpcCallLog> recent(int limit) {
        int safeLimit = Math.max(1, limit);
        List<RpcCallLog> logs = new ArrayList<>(LOGS);
        int fromIndex = Math.max(0, logs.size() - safeLimit);
        return List.copyOf(logs.subList(fromIndex, logs.size()));
    }

    public static String format(RpcCallLog log) {
        return "%s %-8s %-7s %-54s %-22s %4dms %s".formatted(
                Instant.ofEpochMilli(log.timestampMillis()),
                log.side(),
                log.success() ? "OK" : "FAILED",
                log.serviceKey() + "#" + log.methodName(),
                log.endpoint(),
                log.durationMillis(),
                log.message()
        );
    }
}
