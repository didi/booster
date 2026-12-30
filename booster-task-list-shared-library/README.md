# booster-task-list-shared-library

This module is used to list shared libraries of each dependency

本模块用于显示每个依赖项中包含的动态库

## Getting Started

```bash
./gradlew listSharedLibraries
```

## Check 16 KB alignment in application APKs

Booster does not ship native libraries. The optional task checks the final APKs for one application variant, including local JNI libraries and binaries from dependencies. Add `com.didiglobal.booster:booster-task-list-shared-library` alongside the Booster Gradle plugin on the buildscript classpath. Then run the task for your variant.

```bash
./gradlew :app:checkDebugSharedLibraryAlignment
./gradlew :app:checkReleaseSharedLibraryAlignment
```

The task builds the variant's APK outputs and fails if it finds any of the following problems under `lib/arm64-v8a/` or `lib/x86_64/`.

- **ELF** — A load segment cannot map on 16 KB pages, a partial GNU RELRO page overlaps following writable data, or the program headers cannot be read. Rebuild the library with NDK r28 or later, or update the dependency that provides it. Compression does not fix ELF alignment.
- **ZIP** — An uncompressed library starts at a byte offset that is not a multiple of 16384. Use AGP 8.5.1 or later for packaging. Compressed libraries are extracted before loading, so only the ELF checks apply to them.

The task reports the APK and entry path. It does not rewrite binaries, inspect APKs generated separately from an app bundle, or detect code that hardcodes a 4 KB page size. Check the delivered APKs and test on a 16 KB device or emulator as described in [Android's page size guide](https://developer.android.com/guide/practices/page-sizes).
