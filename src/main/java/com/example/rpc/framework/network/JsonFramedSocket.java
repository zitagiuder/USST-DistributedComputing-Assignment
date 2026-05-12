package com.example.rpc.framework.network;

import com.example.rpc.framework.serialize.JsonCodec;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class JsonFramedSocket {
    private JsonFramedSocket() {
    }

    public static void write(OutputStream outputStream, Object value) throws IOException {
        byte[] payload = JsonCodec.toJson(value).getBytes(StandardCharsets.UTF_8);
        DataOutputStream dataOutputStream = new DataOutputStream(outputStream);
        dataOutputStream.writeInt(payload.length);
        dataOutputStream.write(payload);
        dataOutputStream.flush();
    }

    public static <T> T read(InputStream inputStream, Class<T> targetType) throws IOException {
        DataInputStream dataInputStream = new DataInputStream(inputStream);
        int length = dataInputStream.readInt();
        byte[] payload = dataInputStream.readNBytes(length);
        if (payload.length != length) {
            throw new IOException("Incomplete frame. expected=" + length + ", actual=" + payload.length);
        }
        String json = new String(payload, StandardCharsets.UTF_8);
        return JsonCodec.fromJson(json, targetType);
    }
}
