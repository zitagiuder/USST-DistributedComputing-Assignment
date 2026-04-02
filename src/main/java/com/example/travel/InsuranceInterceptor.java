package com.example.travel;

import java.lang.reflect.Method;

public class InsuranceInterceptor implements Interceptor {
    @Override
    public void before(Object proxy, Method method, Object[] args) {
        System.out.println("[AOP-前置] 正在自动购买旅行保险...");
    }

    @Override
    public void after(Object proxy, Method method, Object[] args) {
        // 后置增强：暂无业务逻辑
    }
}
