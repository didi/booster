# Finalizer watchdog diagnostics

If a crash reports that `finalize()` timed out, check the application startup hook and the runtime separately.

1. Check the merged manifest for the application class in the failing variant.
2. Look for `FinalizerWatchdogDaemonKiller.kill()V` in that class's `onCreate()` in the instrumented bytecode. Booster can generate an override for a direct subclass of `android.app.Application` or when it can verify that the inherited method is overridable.
3. Capture a thread dump in the affected process after startup. Record the Android version, device model, timeout duration, and whether `FinalizerWatchdogDaemon` is still running.

Check `build/reports/booster-transform-finalizer-watchdog-daemon/<variant>/report.txt` for skipped applications. A final inherited `onCreate()` cannot be overridden. AGP instrumentation can also hide an intermediate superclass's method metadata. In that case, declare `onCreate()` in your application if the parent permits it, or build with `-Pbooster.transform.mode=scoped-artifacts` to let Booster inspect the parent bytecode.

The hook cannot make a blocked finalizer finish. Inspect the `FinalizerDaemon` stack and close the affected resource explicitly when its owner is done with it. Avoid relying on garbage collection to release resources.
