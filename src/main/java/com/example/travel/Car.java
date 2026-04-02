package com.example.travel;

public class Car implements Vehicle {
    @Override
    public void go() {
        System.out.println("[核心业务] 正在驾驶汽车前往目的地...");
    }
}
