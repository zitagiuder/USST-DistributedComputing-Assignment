package com.example.rpc.framework.util;

public final class ServiceKey {
    private ServiceKey() {
    }

    public static String of(Class<?> interfaceClass, String version) {
        return of(interfaceClass.getName(), version);
    }

    public static String of(String interfaceName, String version) {
        return interfaceName + ":" + version;
    }
}
