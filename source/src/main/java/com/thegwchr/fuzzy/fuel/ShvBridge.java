package com.thegwchr.fuzzy.fuel;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Optional reflection adapter for the existing GTA V Android SHV JNI bridge.
 *
 * This class deliberately does not build command strings: the target APK's
 * queue grammar and telemetry reply format have not yet been verified.
 */
public final class ShvBridge {
    private static final String ACTIVITY_CLASS =
            "com.thegwchr.fuzzy.GTAVNativeActivity";

    private static volatile Method queueMethod;
    private static volatile Method replyMethod;
    private static volatile Method readyMethod;
    private static volatile Method onlineLockedMethod;
    private static volatile Method tickCountMethod;
    private static volatile String lastError = "";

    private ShvBridge() {
    }

    private static synchronized boolean resolve() {
        if (queueMethod != null && replyMethod != null && readyMethod != null
                && onlineLockedMethod != null && tickCountMethod != null) {
            return true;
        }

        try {
            Class<?> activity = Class.forName(ACTIVITY_CLASS);
            queueMethod = activity.getMethod("shvQueue", String.class);
            replyMethod = activity.getMethod("shvReply");
            readyMethod = activity.getMethod("shvEngineReady");
            onlineLockedMethod = activity.getMethod("shvOnlineLocked");
            tickCountMethod = activity.getMethod("shvTickCount");
            lastError = "";
            return true;
        } catch (ReflectiveOperationException | LinkageError error) {
            lastError = error.getClass().getSimpleName() + ": " + error.getMessage();
            return false;
        }
    }

    public static boolean isAvailable() {
        return resolve();
    }

    public static boolean isEngineReady() {
        if (!resolve()) {
            return false;
        }
        Object value = invoke(readyMethod);
        return Boolean.TRUE.equals(value);
    }

    public static boolean isOnlineLocked() {
        if (!resolve()) {
            return false;
        }
        Object value = invoke(onlineLockedMethod);
        return Boolean.TRUE.equals(value);
    }

    public static int tickCount() {
        if (!resolve()) {
            return -1;
        }
        Object value = invoke(tickCountMethod);
        return value instanceof Integer ? (Integer) value : -1;
    }

    /**
     * Enqueues a caller-supplied command unchanged. No command grammar is
     * assumed here. Returns false if the bridge is unavailable or not ready.
     */
    public static boolean queueRaw(String command) {
        if (command == null || command.trim().isEmpty() || !resolve()
                || !isEngineReady()) {
            return false;
        }
        return invoke(queueMethod, command) != INVOCATION_FAILED;
    }

    /**
     * Returns the latest bridge reply, or null when unavailable.
     * Callers must validate the reply format before parsing it.
     */
    public static String pollReply() {
        if (!resolve()) {
            return null;
        }
        Object value = invoke(replyMethod);
        return value instanceof String ? (String) value : null;
    }

    public static String lastError() {
        return lastError;
    }

    private static final Object INVOCATION_FAILED = new Object();

    private static Object invoke(Method method, Object... args) {
        try {
            return method.invoke(null, args);
        } catch (IllegalAccessException | InvocationTargetException
                 | RuntimeException error) {
            lastError = error.getClass().getSimpleName() + ": " + error.getMessage();
            return INVOCATION_FAILED;
        }
    }
}
