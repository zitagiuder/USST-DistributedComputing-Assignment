package com.example.travel;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class BeanFactory {
    private Properties props = new Properties();

    public BeanFactory(String configPath) {
        try (InputStream in = BeanFactory.class.getClassLoader().getResourceAsStream(configPath)) {
            if (in == null) {
                throw new RuntimeException("Could not find config file: " + configPath);
            }
            props.load(in);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void setProperty(String key, String value) {
        if (value == null) {
            props.remove(key);
        } else {
            props.setProperty(key, value);
        }
    }

    public String getProperty(String key) {
        return props.getProperty(key);
    }

    public Object getBean(String name) {
        String className = props.getProperty(name);
        if (className == null) {
            return null;
        }

        try {
            // 反射实例化核心对象（IoC）
            Class<?> clazz = Class.forName(className.trim());
            Object target = clazz.getDeclaredConstructor().newInstance();

            // 检查该 Bean 或其类型是否有 AOP 拦截器配置
            // 先尝试获取特定 Bean 实例的拦截器，如果没找到，则尝试获取所属类或接口的通用拦截器
            String interceptorsStr = props.getProperty(name + ".interceptors");
            
            // 改进：也可以根据接口类型配置拦截器，例如 vehicle.interceptors
            if (interceptorsStr == null) {
                // 如果是按类名查找，尝试找 generic 类型的拦截器
                if (name.equals("vehicle_instance")) {
                    interceptorsStr = props.getProperty("vehicle.interceptors");
                } else if (name.equals("hotel_instance")) {
                    interceptorsStr = props.getProperty("hotel.interceptors");
                }
            }

            if (interceptorsStr != null && !interceptorsStr.isEmpty()) {
                String[] interceptorClasses = interceptorsStr.split(",");
                List<Interceptor> interceptors = new ArrayList<>();
                for (String interceptorClass : interceptorClasses) {
                    Interceptor interceptor = (Interceptor) Class.forName(interceptorClass.trim())
                            .getDeclaredConstructor().newInstance();
                    interceptors.add(interceptor);
                }

                // 创建并返回动态代理对象（AOP增强）
                return Proxy.newProxyInstance(
                        clazz.getClassLoader(),
                        clazz.getInterfaces(),
                        new AopInvocationHandler(target, interceptors)
                );
            }

            // 没有代理配置则返回原始对象
            return target;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}
