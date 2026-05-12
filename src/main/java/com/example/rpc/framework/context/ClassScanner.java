package com.example.rpc.framework.context;

import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public final class ClassScanner {
    private ClassScanner() {
    }

    public static List<Class<?>> scan(String basePackage) {
        String resourcePath = basePackage.replace('.', '/');
        List<Class<?>> classes = new ArrayList<>();
        try {
            Enumeration<URL> resources = Thread.currentThread().getContextClassLoader().getResources(resourcePath);
            while (resources.hasMoreElements()) {
                URL resource = resources.nextElement();
                switch (resource.getProtocol()) {
                    case "file" -> scanFile(basePackage, Path.of(resource.toURI()), classes);
                    case "jar" -> scanJar(resource, resourcePath, classes);
                    default -> {
                    }
                }
            }
        } catch (IOException | URISyntaxException exception) {
            throw new IllegalStateException("Failed to scan package " + basePackage, exception);
        }
        return classes;
    }

    private static void scanFile(String basePackage, Path root, List<Class<?>> classes) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (var stream = Files.walk(root)) {
            stream.filter(path -> path.toString().endsWith(".class"))
                    .filter(path -> !path.getFileName().toString().contains("$"))
                    .forEach(path -> classes.add(loadClass(basePackage, root.relativize(path))));
        }
    }

    private static void scanJar(URL resource, String resourcePath, List<Class<?>> classes) throws IOException {
        JarURLConnection connection = (JarURLConnection) resource.openConnection();
        try (JarFile jarFile = connection.getJarFile()) {
            Enumeration<JarEntry> entries = jarFile.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.startsWith(resourcePath) || !name.endsWith(".class") || name.contains("$")) {
                    continue;
                }
                String className = name.substring(0, name.length() - 6).replace('/', '.');
                classes.add(loadClass(className));
            }
        }
    }

    private static Class<?> loadClass(String basePackage, Path relativePath) {
        String relative = relativePath.toString().replace('\\', '.').replace('/', '.');
        String className = basePackage + "." + relative.substring(0, relative.length() - 6);
        return loadClass(className);
    }

    private static Class<?> loadClass(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException("Failed to load class " + className, exception);
        }
    }
}
