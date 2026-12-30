package com.didiglobal.booster.instrument

// Record the injected call without touching runtime daemons on the test JVM.
object FinalizerWatchdogDaemonKiller {
    var calls = 0

    @JvmStatic
    fun kill() {
        calls++
    }
}
