package com.didiglobal.booster.instrument;

import org.junit.Test;

import java.util.concurrent.TimeUnit;

import static com.didiglobal.booster.instrument.FinalizerWatchdogDaemonKiller.shouldStopWatchdog;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FinalizerWatchdogDaemonKillerTest {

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
        assertFalse(shouldStopWatchdog(27, "missing.Daemons"));
    }
}
