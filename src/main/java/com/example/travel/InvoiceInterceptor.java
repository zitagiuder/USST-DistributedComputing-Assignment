package com.example.travel;

import java.lang.reflect.Method;

public class InvoiceInterceptor implements Interceptor {
    @Override
    public void before(Object proxy, Method method, Object[] args) {
        // 前置增强：暂无业务逻辑
    }

    @Override
    public void after(Object proxy, Method method, Object[] args) {
        System.out.println("[AOP-后置] 正在自动开具电子发票...");
    }
}
