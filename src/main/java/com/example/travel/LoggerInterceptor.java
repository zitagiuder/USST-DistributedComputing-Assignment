package com.example.travel;

import java.lang.reflect.Method;

public class LoggerInterceptor implements Interceptor {
    @Override
    public void before(Object proxy, Method method, Object[] args) {
        System.out.println("[日志] 方法执行前: " + method.getName());
    }

    @Override
    public void after(Object proxy, Method method, Object[] args) {
        System.out.println("[日志] 方法执行后: " + method.getName());
    }
}

