package com.example.travel;

public class Plane implements Vehicle {
    @Override
    public void go() {
        System.out.println("[核心业务] 正在乘坐飞机前往目的地...");
    }
}
