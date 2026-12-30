# booster-gradle-plugin

This module provides Booster gradle plugin.

本模块提供了 Booter Gradle 插件。


## Dynamic feature modules

Apply Booster after the Android plugin in the base application and in each dynamic feature you want to transform. Put the same transformers on both modules' plugin classpaths.

```kotlin
// app/build.gradle.kts
plugins {
    id("com.android.application")
    id("com.didiglobal.booster")
}

android {
    dynamicFeatures += setOf(":feature")
}
```

```kotlin
// feature/build.gradle.kts
plugins {
    id("com.android.dynamic-feature")
    id("com.didiglobal.booster")
}

dependencies {
    implementation(project(":app"))
}
```

AGP processes each module separately. Applying Booster only to the base does not instrument feature classes. In projects with dynamic features, the R inliner preserves R fields for cross-module references and inlines only local resource IDs. Run `./gradlew :app:bundleDebug` or `./gradlew :app:bundleRelease` and check the reports under each module's `build/reports` directory.
