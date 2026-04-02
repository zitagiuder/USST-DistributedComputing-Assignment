package com.example.travel;

import java.lang.reflect.Method;

public interface Interceptor {
    void before(Object proxy, Method method, Object[] args);
    void after(Object proxy, Method method, Object[] args);
}
