# booster-android-gradle-api

This module is an abstraction of Android gradle API, and used for resolving the compatibility of Android gradle plugin.

本模块是对 Android gradle API 的抽象，用于屏蔽不同的 Android gradle plugin 版本之间的差异，解决其兼容问题。


## Accessing resource tasks during variant registration

AGP can call `onVariants` before it registers the resource merge tasks. Keep the provider lazy when declaring a dependency.

```kotlin
import com.didiglobal.booster.gradle.mergeResourcesTaskProvider

androidComponents.onVariants { variant ->
    val merge = variant.mergeResourcesTaskProvider
    tasks.register("inspect${variant.name.replaceFirstChar { it.uppercase() }}Resources") {
        dependsOn(merge)
    }
}
```

Use `configure` to attach an action. Calling `get()` during variant registration still requires the underlying AGP task to exist.

If a build still loads `booster-task-compression-pngquant:5.0.0-alpha3`, remove that prerelease dependency when upgrading. The [5.0 release notes](../RELEASE-NOTES.md#v500) list the compression modules retired from the stable plugin.
