package com.didiglobal.booster.instrument;

import android.os.Build;
import android.util.Log;

import org.junit.After;
import org.junit.Test;

import java.util.concurrent.TimeUnit;

import static com.didiglobal.booster.instrument.FinalizerWatchdogDaemonKiller.shouldStopWatchdog;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FinalizerWatchdogDaemonKillerTest {

    @After
    public void resetPlatform() {
        Build.VERSION.SDK_INT = 0;
        Log.warning = null;
        Log.cause = null;
    }

    // Android 4.3 (API 18) declares this private static final field on java.lang.Daemons.
    private static final class JellyBeanDaemons {
        private static final long MAX_FINALIZE_NANOS = 10_000_000_000L;
    }

    @Test
    public void recognizeAndroid43Timeout() {
        assertTrue(shouldStopWatchdog(18, JellyBeanDaemons.class.getName()));
        assertNull(Log.warning);
    }

    @Test
    public void killSkipsPlatformLookupOnAndroidPie() {
        Build.VERSION.SDK_INT = 28;
        FinalizerWatchdogDaemonKiller.kill();
        // A lookup would hit the missing java.lang.Daemons class on the host JVM.
        assertNull(Log.warning);
    }

    @Test
    public void killLogsAndReturnsWhenOlderRuntimeHasNoDaemonsClass() {
        Build.VERSION.SDK_INT = 18;
        FinalizerWatchdogDaemonKiller.kill();
        assertTrue(Log.cause instanceof ClassNotFoundException);
        assertTrue(Log.warning.contains("MAX_FINALIZE_NANOS"));
    }

    private static final class Daemons {
        private static long MAX_FINALIZE_NANOS;
    }

    @Test
    public void skipAndroidPieAndLaterEvenWithShortTimeout() {
        Daemons.MAX_FINALIZE_NANOS = TimeUnit.SECONDS.toNanos(10);
        assertFalse(shouldStopWatchdog(28, Daemons.class.getName()));
        assertFalse(shouldStopWatchdog(35, Daemons.class.getName()));
    }

    @Test
    public void limitWorkaroundToKnownShortTimeoutsOnOlderDevices() {
        Daemons.MAX_FINALIZE_NANOS = TimeUnit.SECONDS.toNanos(10);
        assertTrue(shouldStopWatchdog(23, Daemons.class.getName()));
        Daemons.MAX_FINALIZE_NANOS = TimeUnit.SECONDS.toNanos(30);
        assertTrue(shouldStopWatchdog(27, Daemons.class.getName()));
        Daemons.MAX_FINALIZE_NANOS++;
        assertFalse(shouldStopWatchdog(27, Daemons.class.getName()));
        Daemons.MAX_FINALIZE_NANOS = 0;
        assertFalse(shouldStopWatchdog(27, Daemons.class.getName()));
    }

    @Test
    public void leaveWatchdogAloneIfThePlatformTimeoutIsUnavailable() {
        assertFalse(shouldStopWatchdog(27, Object.class.getName()));
        assertTrue(Log.cause instanceof NoSuchFieldException);
        assertTrue(Log.warning.contains("MAX_FINALIZE_NANOS"));
        assertFalse(shouldStopWatchdog(27, "missing.Daemons"));
    }
}
