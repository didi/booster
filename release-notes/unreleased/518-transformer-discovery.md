### Transformer discovery on configuration cache reuse

Scoped transforms now track the buildscript classpath and reload service providers declared by individual modules. The task fails if a cached build would lose a transformer or one of its delegates.

Instances assigned directly to `BoosterTransformTask.transformers` retain their constructor state and must be compatible with Gradle's configuration cache. Transformers that hold resources such as JVM management beans should register through `META-INF/services/com.didiglobal.booster.transform.Transformer` so Booster can recreate them.
