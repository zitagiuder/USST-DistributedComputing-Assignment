package com.example.rpc.framework.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class PropertyLoader {
    private PropertyLoader() {
    }

    public static Properties load(String location) {
        Properties properties = new Properties();
        try (InputStream inputStream = open(location)) {
            properties.load(inputStream);
            return properties;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to load properties from " + location, exception);
        }
    }

    private static InputStream open(String location) throws IOException {
        Path path = Path.of(location);
        if (Files.exists(path)) {
            return Files.newInputStream(path);
        }
        InputStream resource = Thread.currentThread().getContextClassLoader().getResourceAsStream(location);
        if (resource != null) {
            return resource;
        }
        throw new IOException("Properties file not found: " + location);
    }
}
