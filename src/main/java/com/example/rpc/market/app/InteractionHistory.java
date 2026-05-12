package com.example.rpc.market.app;

import java.util.List;

public interface InteractionHistory {
    void add(String entry);

    List<String> all();
}
