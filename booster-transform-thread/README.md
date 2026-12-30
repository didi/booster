# booster-transform-thread

Booster adds the caller class to thread names so you can locate where workers came from.

## Verify thread replacement

Look for the allocating method in `build/reports/booster-transform-thread/<variant>/report.txt`
under the application module after a build that instruments that method.

- `NEW java/lang/Thread => com/didiglobal/booster/instrument/ShadowThread` identifies a rewritten allocation.
  Check `thread.getClass().getName()` on the returned instance in a debug build.
- A direct `new Timer("cleanup")` creates a `ShadowTimer`. Check `timer.getClass().getName()` on the timer.
  Inside a `TimerTask`, `Thread.currentThread().getName()` shows the worker name, including the caller and `#cleanup`.
- `name java/util/Timer.<init>` records a timer subclass calling `super(...)`.
  `ShadowThread.setThreadName` before `start()` also changes only the name of an existing object.

Each direct thread or timer still owns its worker. The pool optimization setting controls how
eligible executors manage their workers, so counting active threads alone cannot verify replacement.

## Properties

| Key                                             | Description                                     | Example |
|-------------------------------------------------|-------------------------------------------------|---------|
| `booster.transform.thread.optimization.enabled` | Enable thread pool optimization (default: true) |         |

## Disable thread pool optimization

```bash
./gradlew assembleDebug -Pbooster.transform.thread.optimization.enabled=false
```

or configure in the `gradle.properties`:
   
```properties
booster.transform.thread.optimization.enabled=false
```



