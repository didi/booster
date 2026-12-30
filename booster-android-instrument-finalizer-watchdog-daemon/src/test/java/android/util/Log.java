package android.util;

public final class Log {
    public static String warning;
    public static Throwable cause;

    public static int w(String tag, String message, Throwable error) {
        warning = message;
        cause = error;
        return 0;
    }
}
