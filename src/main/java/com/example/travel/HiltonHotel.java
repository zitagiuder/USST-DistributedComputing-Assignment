package com.example.travel;

public class HiltonHotel implements Hotel {
    @Override
    public void unPack() {
        System.out.println("[核心业务] 正在办理入住希尔顿大酒店...");
    }
}
