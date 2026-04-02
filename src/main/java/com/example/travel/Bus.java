package com.example.travel;

public class Bus implements Vehicle {
    @Override
    public void go() {
        System.out.println("[核心业务] 乘坐大巴前往目的地...");
    }
}

