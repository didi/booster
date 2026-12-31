![Booster](assets/booster-logo.png)

![GitHub](https://img.shields.io/github/license/didi/booster.svg?style=for-the-badge)
![GitHub Release](https://img.shields.io/github/release/didi/booster.svg?style=for-the-badge)

## Overview | 概览

[Booster takes its name](https://github.com/didi/booster/issues/7) from its original goal of boosting application performance at runtime. It is an extensible toolkit for mobile apps. The primary goal is to solve quality problems with the increase of APP complexity, such as performance, stability, and package size, etc.

Booster provides a collection of modules for performance detection, multithreading optimization, resources index inline, redundant resources reduction, resources compression, system bug fixing, etc. Using booster, the stability of application can be increased by 15% ~ 25%, and the package size can be reduced by 1MB ~ 10MB.

> Booster 的名字源于项目的初衷，即提升应用的运行时性能。Booster 是一款面向移动应用的可扩展质量优化框架，其目标主要是为了解决随着 APP 复杂度的提升而带来的性能、稳定性、包体积等一系列质量问题。
>
> Booster 提供了性能检测、多线程优化、资源索引内联、资源去冗余、资源压缩、系统 Bug 修复等一系列功能模块，可以使得稳定性能够提升 15% ~ 25%，包体积可以减小 1MB ~ 10MB。

## What can Booster be used for? | Booster 能做什么？

- Performance detection | 性能检测

  Potential performance issues could be found by using Booster, for example, calling APIs that may block the UI thread or main thread, such as I/O APIs. About the details

  > 使用 Booster 可以发现潜在的性能问题，例如，在应用中调用可能阻塞 UI 线程或者主线程的 API，如：I/O API 等。

- Performance optimization | 性能优化

  Thread management has always been a problem for developers, especially the threads started by third-party SDKs, starting too many threads may cause OOM, fortunately, these issues can be solved by Booster. About the details, please see [booster-transform-thread](./booster-transform-thread)。

  > 对于开发者来说，线程管理一直是个头疼的问题，特别是第三方 SDK 中的线程，过多的线程可能会导致内存不足，然而幸运的是，这些问题都能通过 Booster 来解决。

- System bugs fix | 系统问题修复

  Such as fixing the crash caused by `Toast` globally on [Android API 25](https://developer.android.com/studio/releases/platforms#7.1). About the details, please see [booster-transform-toast](./booster-transform-toast).

  > 例如全局性地修复 [Android API 25](https://developer.android.com/studio/releases/platforms#7.1) 版本中 `Toast` 导致的崩溃。详情请参见：[booster-transform-toast](./booster-transform-toast).

- Package size reduction | 应用瘦身

  Such as [r inline](./booster-transform-r-inline), etc.

  > 如：[资源索引内联](./booster-transform-r-inline)。

- Other things you can imagine | 其它你能想像得到的

### React Native on Android | 在 React Native 中使用 Booster

Apply Booster in the Android application module (usually `android/app`) after `com.android.application`. The [thread transformer](./booster-transform-thread) can act on Java or Kotlin code in Android native modules. Check its report for the class and method you want to optimize.

Booster's Android bytecode transformers do not process the JavaScript bundle, Hermes bytecode, C++ libraries or the iOS app. If a slow interaction spends most of its time on the JavaScript thread, profile the JavaScript work before choosing an Android transformer.

> 在 Android 应用模块（通常为 `android/app`）中，先应用 `com.android.application`，再应用 Booster。[线程优化模块](./booster-transform-thread) 可以处理 Android 原生模块中的 Java 或 Kotlin 代码。请在报告中核对目标类和方法。
>
> Booster 的 Android 字节码转换器不处理 JavaScript 包、Hermes 字节码、C++ 动态库或 iOS 应用。如果耗时主要集中在 JavaScript 线程，请先分析该线程的工作负载。

## Prerequisite | 先决条件

- JDK (minimum version required is `JDK 1.8`, `JDK 11` is recommended)
- Gradle version `4.10+`
- Android Gradle Plugin version `3.3+`

The following table lists which version of Gradle is required for each version of the Android Gradle plugin. For the best performance, please use the latest possible version of both Gradle and the plugin.

> 下表列出了各个 Android Gradle 插件版本所需的 Gradle 版本。要获得最佳性能，请使用 Gradle 和插件这两者的最新版本。

| Android Gradle Plugin | Gradle  | Booster |
|:---------------------:|:-------:|:-------:|
|       9.4-9.5         | 9.6.0+  |  next   |
|          9.3          | 9.5.0+  |  next   |
|          9.2          | 9.4.1+  |  next   |
|          9.1          | 9.3.1+  |  next   |
|         9.0.x         |  9.1+   | 5.2.0+  |
|      8.11-8.13        |  8.13+  | 5.2.0+  |
|       8.9-8.10        | 8.11.1+ | 5.2.0+  |
|          8.8          | 8.10.2+ | 5.2.0+  |
|          8.7          |  8.9+   | 5.2.0+  |
|          8.6          |  8.7+   | 5.2.0+  |
|          8.5          |  8.7+   | 5.2.0+  |
|          8.4          |  8.6+   | 5.2.0+  |
|          8.3          |  8.4+   | 5.2.0+  |
|          8.2          |  8.2+   | 5.0.0+  |
|          8.1          |  8.0+   | 5.0.0+  |
|          8.0          |  8.0+   | 5.0.0+  |
|          7.4          |  7.5+   | [4.16.3](./RELEASE-NOTES.md#v4163) |
|          7.3          |  7.4+   | 4.15.0+ |
|          7.2          | 7.3.3+  | 4.10.0+ |
|          7.1          |  7.1+   | 4.10.0+ |
|          7.0          |  7.0+   | 4.0.0+  |
|        4.2.0+         | 6.7.1+  | 3.2.0+  |
|        4.1.0+         |  6.5+   | 3.0.0+  |
|        4.0.0+         | 6.1.1+  | 2.0.0+  |
|     3.6.0 - 3.6.4     | 5.6.4+  | 1.0.0+  |
|     3.5.0 - 3.5.4     | 5.4.1+  | 1.0.0+  |
|     3.4.0 - 3.4.3     | 5.1.1+  | 1.0.0+  |
|     3.3.0 - 3.3.3     | 4.10.1+ | 0.1.0+  |

For AGP 7.4.x, pin the plugin and all Booster modules to `4.16.3` in your buildscript. The 5.x examples below require AGP 8 or later.

> 使用 AGP 7.4.x 时，请将插件和各 Booster 模块的版本统一固定为 `4.16.3`。下文中的 Booster 5.x 示例需要 AGP 8 或更高版本。

```groovy
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath 'com.didiglobal.booster:booster-gradle-plugin:4.16.3'
        classpath 'com.didiglobal.booster:booster-transform-r-inline:4.16.3'
    }
}
```

## Best Practise | 最佳实践

The best practise of using Booster is integrating the specific module to solve the problems you have encountered as following:

> 集成 Booster 的最佳方式是集成真正需要的模块来解决项目中遇到的特定问题。

```groovy
buildscript {
    ext.booster_version = '5.1.0'
    repositories {
        google()
        mavenCentral()

        // OPTIONAL If you want to use SNAPSHOT version, sonatype repository is required.
        maven { url 'https://oss.sonatype.org/content/repositories/public' }
    }
    dependencies {
        classpath "com.didiglobal.booster:booster-gradle-plugin:$booster_version" // ① 
        // ② figure out the features you really need, then choose the right module for integration
        // ② 弄清楚真正需要的特性，然后从下面的模块列表中选择正确的模块进行集成
    }
}

allprojects {
    repositories {
        google()
        mavenCentral()

        // OPTIONAL If you want to use SNAPSHOT version, sonatype repository is required.
        maven { url 'https://oss.sonatype.org/content/repositories/public' }
    }
}

apply plugin: 'com.android.application'
apply plugin: 'com.didiglobal.booster' // ③
```

### Check a transformation report | 查看转换报告

With `booster-transform-r-inline` on the buildscript classpath, run the debug build for the module that applies Booster. Replace `:app` and `debug` with your module and variant as needed.

> 在 buildscript 中引入 `booster-transform-r-inline`，然后构建应用了 Booster 的模块。请根据项目替换模块名和构建变体。

```sh
./gradlew :app:assembleDebug --rerun-tasks
cat app/build/reports/booster-transform-r-inline/debug/report.txt
```

Look for a resource field and its inlined integer value. Reports belong to individual transformers. Check the module's build directory and the transformer's output when the build finishes. A dry run only lists tasks. An up-to-date or cached task can also skip report generation.

> 报告会列出被内联的资源字段和对应的整数值。报告由各转换器写入，请在构建结束后查看对应模块的构建目录。`--dry-run` 只列出任务。任务已是最新状态或命中构建缓存时，也可能跳过报告生成。

Booster 5.3+ logs the selected transform mode. Look for `transformDebugClassesWithAsm` in instrumentation mode or `transformDebugClassesWithBooster` in scoped-artifacts mode. Other plugins can also register ASM visitors, so check the report for evidence that R inlining ran.

> Booster 5.3 及以上版本会打印转换模式。两种模式对应的任务分别为 `transformDebugClassesWithAsm` 和 `transformDebugClassesWithBooster`。其他插件也可能注册 ASM 访问器，请通过报告确认资源内联是否执行。

Please note that *Booster* only registers the class transformation when at least one `booster-transform-*` module (or a custom `Transformer`) is on the buildscript classpath, otherwise nothing is registered and the build is not affected at all.

> 请注意，只有当 buildscript classpath 中至少存在一个 `booster-transform-*` 模块（或自定义的 `Transformer`）时，*Booster* 才会注册字节码转换，否则不会注册任何转换，也不会对构建产生任何影响。


The `plugins` DSL also supported since Booster *3.0.0*

> *Booster* 从 *3.0.0* 开始支持 `plugins` *DSL* 的方式来启用

```groovy
plugins {
    id 'com.didiglobal.booster' version '5.1.0'
}
```

## Transform Mode | 转换模式

Since *5.3.0*, *Booster* has two modes to transform classes, and chooses one automatically by the [`TransformScope`](./booster-transform-spi/src/main/kotlin/com/didiglobal/booster/transform/TransformScope.kt) which transformers declare:

- `instrumentation`: transforms each class independently with [AGP instrumentation](https://developer.android.com/reference/tools/gradle-api/current/com/android/build/api/variant/Instrumentation), the boundaries of inputs (project classes, subprojects and external libraries) are preserved, so that only the changed classes and jars are re-transformed and re-dexed in incremental builds. Chosen when all transformers declare `TransformScope.CLASS`, which is the case for all the built-in `booster-transform-*` modules.
- `scoped-artifacts`: merges all classes into a single jar, the transformers have the whole program at hand (full classpath, `Collector`, all artifacts), but a change of a single class causes the whole jar to be re-dexed, see [#498](https://github.com/didi/booster/issues/498). Chosen when any transformer declares `TransformScope.PROGRAM` (the default of the SPI, and always the case for `JavassistTransformer`).

> 从 *5.3.0* 开始，*Booster* 有两种转换模式，并根据 Transformer 声明的 [`TransformScope`](./booster-transform-spi/src/main/kotlin/com/didiglobal/booster/transform/TransformScope.kt) 自动选择：
>
> - `instrumentation`：通过 [AGP instrumentation](https://developer.android.com/reference/tools/gradle-api/current/com/android/build/api/variant/Instrumentation) 逐个转换 class，输入的边界（工程 class、子工程和外部依赖）得以保留，因此增量构建时只有变化的 class 和 jar 会被重新转换和 DEX。当所有 Transformer 都声明 `TransformScope.CLASS` 时选用，内置的 `booster-transform-*` 模块均满足。
> - `scoped-artifacts`：将所有 class 聚合为单个 jar，Transformer 拥有全程序视图（完整 classpath、`Collector`、所有产物），但单个 class 的变化会导致整个 jar 重新 DEX，详见 [#498](https://github.com/didi/booster/issues/498)。当任一 Transformer 声明 `TransformScope.PROGRAM`（SPI 的默认值，`JavassistTransformer` 始终如此）时选用。

An application or dynamic feature variant which depends on other projects of the build is transformed in `scoped-artifacts` mode as well, even if all transformers declare `TransformScope.CLASS`, and the build says so:

```
Booster transforms variant `debug` of :app in `scoped-artifacts` mode: it depends on other projects, ...
```

To transform the artifact of a project, e.g. to dex a library module with desugaring, *AGP* asks *Gradle* for the instrumented dependencies of that project, and *Gradle* instruments the external ones before the merged manifest and the symbol list of the application are produced. A transformer which reads them through `TransformContext.artifacts` then fails in a clean build, or sees the files of the previous build in an incremental one. Nothing can be ordered before that step, so *Booster* doesn't instrument such variants. Library variants and applications without project dependencies are not affected, they are still instrumented.

`-Pbooster.transform.mode=instrumentation` forces instrumentation for such variants. It's only safe if none of the transformers reads `TransformContext.artifacts`: among the built-in ones those are `booster-transform-toast`, `booster-transform-logcat` and `booster-transform-media-player`. Otherwise the build fails with `Artifact ... is not produced yet` when an artifact is read too early in a clean build, but stale artifacts in incremental builds can't be detected.

> 依赖了其它工程模块的 application 或 dynamic feature 变体，即使所有 Transformer 都声明了 `TransformScope.CLASS`，也会以 `scoped-artifacts` 模式转换，构建日志中会有如下提示：
>
> ```
> Booster transforms variant `debug` of :app in `scoped-artifacts` mode: it depends on other projects, ...
> ```
>
> 为了转换工程模块的产物（例如对库模块做带 desugaring 的 DEX），*AGP* 需要该模块的依赖的插桩结果，而 *Gradle* 会在 application 的合并清单和符号表（R.txt）生成之前就对其中的外部依赖进行插桩。此时通过 `TransformContext.artifacts` 读取这些产物的 Transformer 在 clean build 中会失败，在增量构建中则会读到上一次构建的文件。这一步无法通过任务依赖来排序，所以 *Booster* 不对这类变体使用 instrumentation。库模块的变体以及没有工程依赖的 application 不受影响，仍然使用 instrumentation。
>
> 可以通过 `-Pbooster.transform.mode=instrumentation` 强制这类变体使用 instrumentation，但只有在所有 Transformer 都不读取 `TransformContext.artifacts` 时才是安全的：内置的 Transformer 中只有 `booster-transform-toast`、`booster-transform-logcat` 和 `booster-transform-media-player` 满足。否则，clean build 中过早读取产物时构建会以 `Artifact ... is not produced yet` 失败，而增量构建中读到过期产物的情况无法检测。

Custom transformers which transform each class independently should declare `TransformScope.CLASS` to keep incremental builds fast:

> 逐个 class 独立转换的自定义 Transformer 应当声明 `TransformScope.CLASS` 以保持增量构建的速度：

```kotlin
@AutoService(ClassTransformer::class)
class MyTransformer : ClassTransformer {
    override val scope = TransformScope.CLASS
    ...
}
```

The finalized scope and the transformers which require the whole program are printed at the beginning of the build.

> 最终的 scope 以及要求全程序视图的 Transformer 会在构建开始时打印出来。

The differences between the two modes | 两种模式的差异：

| | `instrumentation` | `scoped-artifacts` |
|---|---|---|
| Incremental build | only changed classes/jars are re-transformed and re-dexed | the whole merged jar is re-dexed |
| `TransformContext.klassPool` | backed by AGP class hierarchy | backed by `URLClassLoader` |
| `TransformContext.artifacts` | `MERGED_MANIFESTS`, `SYMBOL_LIST` only, and only reliable for variants without project dependencies | all artifacts |
| `TransformContext.dependencies` | identifiers of runtime dependencies, e.g. `androidx.core:core:1.12.0` | paths of input jars |
| `TransformContext.compileClasspath` / `runtimeClasspath` | empty | input jars and directories |
| `Collector` | not supported | supported |
| `Transformer.onPostTransform` | called once when the build finishes | called when the transform task finishes |

## Migrate from Booster 4.x to 5.x | 从 Booster 4.x 迁移到 5.x

Due to AGP 8's incompatible changes, AGP 7.x and below are no longer supported, if you are still using AGP 7.x, please use Booster 4.x

> 由于 AGP 8 的不兼容性变更，AGP 7.x 及以下版本已经不再支持，如果你仍在使用 AGP 7.x，请使用 Booster 4.x

Most `Task` based modules are no longer supported in Booster 5.0.0, however, the `Transform` based modules are still supported without breaking changes.

> 大部分基于 `Task` 的模块在 Booster 5.0.0 中已经不再支持，但是基于 `Transform` 的模块仍然支持且没有破坏性变更。

About the details, please see [Migrate from Booster 4.x to 5.x](https://booster.johnsonlee.io/en/migration/)

> 详情请参见 [从 Booster 4.x 迁移到 5.x](https://booster.johnsonlee.io/zh/migration

## Samples | 示例

- [transformer-with-asm](https://github.com/boostersamples/transformer-with-asm)
- [transformer-with-javassist](https://github.com/boostersamples/transformer-with-javassist)

## Documentation | 文档

- [Compare builds with and without Booster | 对比接入前后的效果](./docs/comparing-builds.md)

About the details, please see [Booster Inside（深入理解 Booster）](https://booster.johnsonlee.io)

## API Reference

About the API reference, please see [Booster API Reference](https://reference.johnsonlee.io/booster/)

## Contributing

Welcome to contribute by creating issues or sending pull requests. See [Contributing Guideline](./CONTRIBUTING.md).

> 欢迎大家以 issue 或者 pull request 的形式为本项目作贡献。详见 [Contributing Guideline](./CONTRIBUTING.md)。

## Community

![Booster交流群](https://user-images.githubusercontent.com/2344882/84267118-271e7280-ab58-11ea-8c79-4feced83dd3f.png)

## License

Booster is licensed under the [Apache License 2.0](./LICENSE.txt).
