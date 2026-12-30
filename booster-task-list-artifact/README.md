# booster-task-list-artifact

This module is used to list artifacts.

本模块用于显示 Android 工程的 artifacts

## Getting Started

```shell
./gradlew listArtifacts
```

## Inspect packaged resources

Add `com.didiglobal.booster:booster-task-list-artifact` to the buildscript classpath alongside the Booster Gradle plugin. Run the task for an application variant when you want to inspect its APKs.

```shell
./gradlew :app:analyzeDebugResources
```

The task builds the APKs and writes two files under `app/build/reports/booster-task-list-artifact/debug/`. It leaves source files, APKs and signatures unchanged. Normal assembly does not run the analysis.

- `report.txt` shows how each APK stores `resources.arsc`. [Android 11 and later](https://developer.android.com/about/versions/11/behavior-changes-11) require apps targeting API 30 or higher to store this entry uncompressed at a four-byte boundary. Keep the alignment when repackaging.
- The report groups files under `res/` and `assets/` by size and CRC32, then compares the contents byte for byte. The payload totals count all but the first file in each group, before and after ZIP compression. Actual savings depend on which files can be removed, ZIP overhead and alignment.
- `drawable-aliases.xml` suggests [resource aliases](https://developer.android.com/guide/topics/resources/providing-resources#AliasResources) for ordinary bitmap drawables with identical contents, extensions and sets of packaged configurations. It stays empty for split APK builds. Matching one density alone is insufficient.

For example, if the suggestion is `<item type="drawable" name="icon">@drawable/copy</item>`, first verify that `icon` and `copy` match in all source sets, including other flavors, overlays and configurations filtered out of the APK. Optimized APK paths may differ from source names. Check for direct file lookups. If appropriate, remove the duplicate `icon` files and put the reviewed item inside `<resources>` in `res/values/aliases.xml`. This keeps the `R.drawable.icon` name available. Rebuild and test the affected configurations. Assets have independent paths, so only remove one after updating every caller, including native and dynamic lookups.

### Remove unused resources

Duplicate contents do not tell you whether a resource is used. Enable [Android's resource shrinker](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization) for the release build and review dynamic references such as `Resources.getIdentifier` before shipping.

```kotlin
android {
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
        }
    }
}
```
