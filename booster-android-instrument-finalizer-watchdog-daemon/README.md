# Finalizer watchdog runtime

On Android 9 (API 28) and later, `FinalizerWatchdogDaemonKiller.kill()` returns
without inspecting or stopping the system watchdog. Clearing the watchdog
thread on these releases can cause the runtime to stop it again during
shutdown and throw `IllegalStateException("not running")`, as reported in
[#105](https://github.com/didi/booster/issues/105).

This leaves the system timeout in effect. Apps that previously depended on
Booster to suppress `TimeoutException` from a slow `finalize()` can see these
crashes again. Release resources explicitly and investigate blocking work in
the reported finalizer.

On older releases, the workaround runs only for a known timeout greater than
zero and at most 30 seconds. [Android 4.3 (API 18)](https://android.googlesource.com/platform/libcore/+/android-4.3_r1/luni/src/main/java/java/lang/Daemons.java#36)
defines `Daemons.MAX_FINALIZE_NANOS` as 10 seconds. Device manufacturers can
change this internal field. If Booster cannot read it, it logs a warning
under the `booster` tag and leaves the system watchdog running.
