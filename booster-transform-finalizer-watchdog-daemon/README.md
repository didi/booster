# Finalizer watchdog diagnostics

If a crash reports that `finalize()` timed out, check the application startup hook and the runtime separately.

1. Check the merged manifest for the application class in the failing variant.
2. Look for `FinalizerWatchdogDaemonKiller.kill()V` in that class's `onCreate()` in the instrumented bytecode. Booster generates an override that calls the parent when the application inherits `onCreate()`.
3. Capture a thread dump in the affected process after startup. Record the Android version, device model, timeout duration, and whether `FinalizerWatchdogDaemon` is still running.

The hook cannot make a blocked finalizer finish. Inspect the `FinalizerDaemon` stack and close the affected resource explicitly when its owner is done with it. Avoid relying on garbage collection to release resources.
