# Finalizer watchdog transformer

The transformer inserts a call to `FinalizerWatchdogDaemonKiller.kill()` in
the application's `onCreate` method. **On Android 9 (API 28) and later, the
call has no effect.** The system watchdog can still terminate the process
when a finalizer times out.

See the [runtime compatibility notes](../booster-android-instrument-finalizer-watchdog-daemon/README.md)
for the shutdown risk and the timeout checks on older devices.
