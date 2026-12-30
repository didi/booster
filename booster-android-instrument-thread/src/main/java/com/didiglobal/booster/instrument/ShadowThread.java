package com.didiglobal.booster.instrument;

/**
 * @author johnsonlee
 */
public class ShadowThread extends Thread {

    /**
     * Match the ASCII marker emitted by ThreadTransformer so a byte-truncated prefix is still valid UTF-8.
     */
    static final String MARK = "[B]";
    private static final String LEGACY_MARK = "\u200B";

    // Prebuilt libraries can still pass prefixes emitted by older Booster versions.
    static String normalizePrefix(final String prefix) {
        if (prefix == null || !prefix.startsWith(LEGACY_MARK)) {
            return prefix;
        }
        int start = LEGACY_MARK.length();
        while (prefix.startsWith(LEGACY_MARK, start)) {
            start += LEGACY_MARK.length();
        }
        final String name = prefix.substring(start);
        return name.startsWith(MARK) ? name : MARK + name;
    }

    public static Thread newThread(final String prefix) {
        return new Thread(normalizePrefix(prefix));
    }

    public static Thread newThread(final Runnable target, final String prefix) {
        return new Thread(target, normalizePrefix(prefix));
    }

    public static Thread newThread(final ThreadGroup group, final Runnable target, final String prefix) {
        return new Thread(group, target, normalizePrefix(prefix));
    }

    public static Thread newThread(final String name, final String prefix) {
        return new Thread(makeThreadName(name, prefix));
    }

    public static Thread newThread(final ThreadGroup group, final String name, final String prefix) {
        return new Thread(group, makeThreadName(name, prefix));
    }

    public static Thread newThread(final Runnable target, final String name, final String prefix) {
        return new Thread(target, makeThreadName(name, prefix));
    }

    public static Thread newThread(final ThreadGroup group, final Runnable target, final String name, final String prefix) {
        return new Thread(group, target, makeThreadName(name, prefix));
    }

    public static Thread newThread(final ThreadGroup group, final Runnable target, final String name, final long stackSize, final String prefix) {
        return new Thread(group, target, makeThreadName(name, prefix), stackSize);
    }

    public static Thread setThreadName(final Thread t, final String prefix) {
        t.setName(makeThreadName(t.getName(), prefix));
        return t;
    }

    public static String makeThreadName(final String name) {
        final String normalized = normalizePrefix(name);
        return normalized == null ? "" : normalized.startsWith(MARK) ? normalized : MARK + normalized;
    }

    public static String makeThreadName(final String name, final String prefix) {
        if (name == null) {
            return normalizePrefix(prefix);
        }
        final String normalized = normalizePrefix(name);
        return normalized.startsWith(MARK) ? normalized : normalizePrefix(prefix) + "#" + normalized;
    }

    /**
     * Initialize {@code Thread} with new name, this constructor is used by {@code ThreadTransformer} for renaming
     *
     * @param prefix the new name
     */
    public ShadowThread(final String prefix) {
        super(makeThreadName(prefix));
    }

    /**
     * Initialize {@code Thread} with new name, this constructor is used by {@code ThreadTransformer} for renaming
     *
     * @param target the object whose {@code run} method is invoked when this thread is started.
     *               If {@code null}, this thread's run method is invoked.
     * @param prefix the new name
     */
    public ShadowThread(final Runnable target, final String prefix) {
        super(target, makeThreadName(prefix));
    }

    /**
     * Initialize {@code Thread} with new name, this constructor is used by {@code ThreadTransformer} for renaming
     *
     * @param group  the thread group
     * @param target the object whose {@code run} method is invoked when this thread is started.
     *               If {@code null}, this thread's run method is invoked.
     * @param prefix the new name
     */
    public ShadowThread(final ThreadGroup group, final Runnable target, final String prefix) {
        super(group, target, makeThreadName(prefix));
    }

    /**
     * Initialize {@code Thread} with new name, this constructor is used by {@code ThreadTransformer} for renaming
     *
     * @param name   the original name
     * @param prefix the prefix of new name
     */
    public ShadowThread(final String name, final String prefix) {
        super(makeThreadName(name, prefix));
    }

    /**
     * Initialize {@code Thread} with new name, this constructor is used by {@code ThreadTransformer} for renaming
     *
     * @param group  the thread group
     * @param name   the original name
     * @param prefix the prefix of new name
     */
    public ShadowThread(final ThreadGroup group, final String name, final String prefix) {
        super(group, makeThreadName(name, prefix));
    }

    /**
     * Initialize {@code Thread} with new name, this constructor is used by {@code ThreadTransformer} for renaming
     *
     * @param target the object whose {@code run} method is invoked when this thread is started.
     *               If {@code null}, this thread's run method is invoked.
     * @param name   the original name
     * @param prefix the prefix of new name
     */
    public ShadowThread(final Runnable target, final String name, final String prefix) {
        super(target, makeThreadName(name, prefix));
    }

    /**
     * Initialize {@code Thread} with new name, this constructor is used by {@code ThreadTransformer} for renaming
     *
     * @param group  the thread group
     * @param target the object whose {@code run} method is invoked when this thread is started.
     *               If {@code null}, this thread's run method is invoked.
     * @param name   the original name
     * @param prefix the prefix of new name
     */
    public ShadowThread(final ThreadGroup group, final Runnable target, final String name, final String prefix) {
        super(group, target, makeThreadName(name, prefix));
    }

    /**
     * Initialize {@code Thread} with new name, this constructor is used by {@code ThreadTransformer} for renaming
     *
     * @param group     the thread group
     * @param target    the object whose {@code run} method is invoked when this thread is started.
     *                  If {@code null}, this thread's run method is invoked.
     * @param name      the original name
     * @param stackSize the desired stack size for the new thread, or zero to indicate that this parameter is to be ignored.
     * @param prefix    the prefix of new name
     */
    public ShadowThread(final ThreadGroup group, final Runnable target, final String name, final long stackSize, final String prefix) {
        super(group, target, makeThreadName(name, prefix), stackSize);
    }

}
