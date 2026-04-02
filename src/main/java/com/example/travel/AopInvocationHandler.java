package com.example.travel;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.List;

public class AopInvocationHandler implements InvocationHandler {
    private Object target;
    private List<Interceptor> interceptors;

    public AopInvocationHandler(Object target, List<Interceptor> interceptors) {
        this.target = target;
        this.interceptors = interceptors;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        // 执行前置增强
        for (Interceptor interceptor : interceptors) {
            interceptor.before(proxy, method, args);
        }

        // 执行核心目标方法
        Object result = method.invoke(target, args);

        // 执行后置增强
        for (Interceptor interceptor : interceptors) {
            interceptor.after(proxy, method, args);
        }

        return result;
    }
}
