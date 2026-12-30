### Finalizer watchdog compatibility

On Android 9 (API 28) and later, Booster now leaves the finalizer watchdog
running to avoid a shutdown crash. Apps relying on this workaround may see
`TimeoutException` crashes from slow finalizers again.

On earlier releases, Booster only stops the watchdog for a known timeout of
more than zero and at most 30 seconds. If the runtime timeout is unavailable,
Booster logs a warning and keeps the watchdog running.

See the [runtime compatibility notes](../../booster-android-instrument-finalizer-watchdog-daemon/README.md)
and [#105](https://github.com/didi/booster/issues/105).
