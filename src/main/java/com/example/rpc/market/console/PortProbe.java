package com.example.rpc.market.console;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

final class PortProbe {
    private PortProbe() {
    }

    static boolean isOpen(String host, int port, int timeoutMs) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            return true;
        } catch (IOException exception) {
            return false;
        }
    }
}
