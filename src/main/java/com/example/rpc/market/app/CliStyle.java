package com.example.rpc.market.app;

public final class CliStyle {
    private static final String RESET = "\u001B[0m";
    private static final String CYAN = "\u001B[36m";
    private static final String GREEN = "\u001B[32m";
    private static final String YELLOW = "\u001B[33m";
    private static final String RED = "\u001B[31m";
    private static final String MAGENTA = "\u001B[35m";
    private static final String DIM = "\u001B[2m";
    private static final boolean COLOR_ENABLED = colorEnabled();

    private CliStyle() {
    }

    public static String accent(String text) {
        return paint(text, CYAN);
    }

    public static String success(String text) {
        return paint(text, GREEN);
    }

    public static String warning(String text) {
        return paint(text, YELLOW);
    }

    public static String danger(String text) {
        return paint(text, RED);
    }

    public static String provider(String text) {
        return paint(text, MAGENTA);
    }

    public static String dim(String text) {
        return paint(text, DIM);
    }

    public static String section(String title) {
        return accent("-- " + title + " --");
    }

    private static String paint(String text, String color) {
        return COLOR_ENABLED ? color + text + RESET : text;
    }

    private static boolean colorEnabled() {
        if (System.getenv("NO_COLOR") != null) {
            return false;
        }
        String term = System.getenv("TERM");
        if ("dumb".equalsIgnoreCase(term)) {
            return false;
        }
        return System.console() != null;
    }
}
