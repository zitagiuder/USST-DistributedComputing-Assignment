package com.example.rpc.market.app;

import java.util.ArrayList;
import java.util.List;

public class InMemoryInteractionHistory implements InteractionHistory {
    private final List<String> entries = new ArrayList<>();

    @Override
    public void add(String entry) {
        entries.add(entry);
    }

    @Override
    public List<String> all() {
        return List.copyOf(entries);
    }
}
