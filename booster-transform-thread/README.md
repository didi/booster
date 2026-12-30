# booster-transform-thread

This module is used for multi-threading optimization.

## Properties

| Key                                             | Description                                     | Example |
|-------------------------------------------------|-------------------------------------------------|---------|
| `booster.transform.thread.optimization.enabled` | Enable thread pool optimization (default: true) |         |

## Scheduled pool size

For `Executors.newScheduledThreadPool(...)` and direct `ScheduledThreadPoolExecutor` allocations,
Booster keeps the optimized core size at one or more. A zero core size can cause
[repeated worker creation on older runtimes](https://bugs.openjdk.org/browse/JDK-8022642).

To check that idle workers are released, inspect `getPoolSize()` after the queue is empty and the
keep-alive period has passed. The worker count can drop to zero while `getCorePoolSize()` still
reports the configured size. Use `allowsCoreThreadTimeOut()` to check the timeout policy.

## Disable thread pool optimization

```bash
./gradlew assembleDebug -Pbooster.transform.thread.optimization.enabled=false
```

or configure in the `gradle.properties`:
   
```properties
booster.transform.thread.optimization.enabled=false
```



