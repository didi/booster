package com.didiglobal.booster.gradle

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.gradle.testkit.runner.UnexpectedBuildFailure
import org.jf.dexlib2.dexbacked.DexBackedDexFile
import org.jf.dexlib2.iface.ClassDef
import org.jf.dexlib2.iface.Method
import org.jf.dexlib2.iface.instruction.ReferenceInstruction
import org.jf.dexlib2.iface.reference.FieldReference
import org.jf.dexlib2.iface.reference.MethodReference
import org.jf.dexlib2.iface.reference.TypeReference
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

private const val INSTRUMENTATION = "instrumentation"
private const val SCOPED_ARTIFACTS = "scoped-artifacts"

private const val INSTRUMENT = "Lcom/didiglobal/booster/instrument/"
private const val SHADOW_THREAD = "${INSTRUMENT}ShadowThread;"
private const val SHADOW_TIMER = "${INSTRUMENT}ShadowTimer;"
private const val SHADOW_EXECUTORS = "${INSTRUMENT}ShadowExecutors;"
private const val SHADOW_TOAST = "${INSTRUMENT}ShadowToast;"
private const val SHADOW_MEDIA_PLAYER = "${INSTRUMENT}ShadowMediaPlayer;"
private const val SHADOW_LOG = "${INSTRUMENT}ShadowLog;"
private const val RES_CHECKER = "${INSTRUMENT}ResChecker;"
private const val ACTIVITY_THREAD_HOOKER = "${INSTRUMENT}ActivityThreadHooker;"
private const val FINALIZER_WATCHDOG_DAEMON_KILLER = "${INSTRUMENT}FinalizerWatchdogDaemonKiller;"

private const val THREAD = "Ljava/lang/Thread;"
private const val TIMER = "Ljava/util/Timer;"
private const val EXECUTORS = "Ljava/util/concurrent/Executors;"
private const val TOAST = "Landroid/widget/Toast;"
private const val MEDIA_PLAYER = "Landroid/media/MediaPlayer;"
private const val LOG = "Landroid/util/Log;"

private const val APPLICATION = "Ldemo/app/DemoApplication;"
private const val WORKERS = "Ldemo/app/Workers;"
private const val PLATFORM = "Ldemo/app/Platform;"
private const val RES = "Ldemo/app/Res;"
private const val LIBRARY_WORKERS = "Ldemo/library/LibraryWorkers;"
private const val CORE_WORKERS = "Ldemo/core/CoreWorkers;"
private const val FEATURE_WORKERS = "Ldemo/feature/FeatureWorkers;"

/**
 * Builds the multi-module app in `gradle/integrationTest/fixture` with every built-in transformer and
 * checks the bytecode that ends up in its APKs and bundles.
 *
 * Each AGP adapter module runs these tests against its own AGP version with a subclass. The fixture
 * resolves Booster from the local Maven repository, so run `publishToMavenLocal` first.
 */
abstract class BoosterEndToEndTest(private val agpVersion: String, private val gradleVersion: String) {

    @get:Rule
    val projectDir = TemporaryFolder()

    @Test
    open fun `instrumentation transforms a minified multi-module app`() = checkApplication(INSTRUMENTATION)

    @Test
    open fun `scoped artifacts transform a minified multi-module app`() = checkApplication(SCOPED_ARTIFACTS)

    @Test
    open fun `instrumentation keeps dynamic feature classes in their split`() = checkDynamicFeature(INSTRUMENTATION)

    @Test
    open fun `scoped artifacts keep dynamic feature classes in their split`() = checkDynamicFeature(SCOPED_ARTIFACTS)

    /**
     * To dex a library module AGP needs the instrumented form of that module's own dependencies, and
     * Gradle instruments the external ones as soon as it resolves them, before the merged manifest and
     * R.txt of the app exist. So by default a variant with project dependencies is not instrumented.
     */
    @Test
    fun `the default mode transforms an app with project dependencies with scoped artifacts`() {
        copyFixture()
        addExternalDependencyToLibrary()
        val result = build(null, "assembleDebug")
        assertTrue("Booster transforms variant `debug` of :app in `$SCOPED_ARTIFACTS` mode" in result.output, "The fallback is not explained")
        assertNotNull(result.task(":app:transformDebugClassesWithBooster"), "Found ${result.tasks.map { it.path }}")

        val where = "AGP $agpVersion, default mode, debug"
        val dex = apk("app/build/outputs/apk/debug")
        dex.assertThreadsAreOptimized(where, WORKERS, LIBRARY_WORKERS, CORE_WORKERS)
        dex.assertStartupHooksAreInstalled(where)
        assertFalse(dex.method(LIBRARY_WORKERS, "name").readsResourceField(), "$where: LibraryWorkers.name() still reads an R field")
    }

    /**
     * Instrumentation can still be forced. Whether the artifacts are produced in time is then up to
     * Gradle, but the build must never fail with a bare `FileNotFoundException` or skip R inlining.
     */
    @Test
    fun `forced instrumentation works or explains which artifact is missing`() {
        copyFixture()
        addExternalDependencyToLibrary()
        val runner = runner(INSTRUMENTATION, "assembleDebug")
        val result = try {
            runner.build()
        } catch (e: UnexpectedBuildFailure) {
            val output = e.buildResult.output
            assertTrue("of variant `debug` of :app is not produced yet" in output, output.takeLast(4000))
            assertTrue("WARNING: `$INSTRUMENTATION` mode is forced by booster.transform.mode for variant `debug` of :app" in output, "The risk is not explained")
            return
        }
        assertTrue("WARNING: `$INSTRUMENTATION` mode is forced by booster.transform.mode for variant `debug` of :app" in result.output, "The risk is not explained")
        val where = "AGP $agpVersion, $INSTRUMENTATION, debug"
        val dex = apk("app/build/outputs/apk/debug")
        dex.assertThreadsAreOptimized(where, WORKERS, LIBRARY_WORKERS, CORE_WORKERS)
        dex.assertStartupHooksAreInstalled(where)
        assertFalse(dex.method(LIBRARY_WORKERS, "name").readsResourceField(), "$where: LibraryWorkers.name() still reads an R field")
    }

    @Test
    fun `scoped artifacts build a library module with external dependencies`() {
        copyFixture()
        addExternalDependencyToLibrary()
        build(SCOPED_ARTIFACTS, "assembleDebug")
        apk("app/build/outputs/apk/debug").assertThreadsAreOptimized("AGP $agpVersion, $SCOPED_ARTIFACTS, debug", WORKERS, LIBRARY_WORKERS, CORE_WORKERS)
    }

    private fun checkApplication(mode: String) {
        copyFixture()

        val first = build(mode, "assembleDebug", "assembleRelease", "--configuration-cache")
        assertTrue("Configuration cache entry stored" in first.output, "The first build stores the configuration cache")
        val debug = apk("app/build/outputs/apk/debug")
        val release = apk("app/build/outputs/apk/release")
        for ((variant, dex) in listOf("debug" to debug, "release" to release)) {
            val where = "AGP $agpVersion, $mode, $variant"
            dex.assertThreadsAreOptimized(where, WORKERS, LIBRARY_WORKERS, CORE_WORKERS)
            dex.assertPlatformCallsAreRedirected(where, debuggable = variant == "debug")
            dex.assertStartupHooksAreInstalled(where)
            dex.assertRuntimeIsPackaged(where)

            // Without feature modules nothing else reads R fields, so every reference becomes a constant
            for (method in listOf("title", "layout", "libraryName")) {
                assertFalse(dex.method(RES, method).readsResourceField(), "$where: Res.$method() still reads an R field")
            }
            assertFalse(dex.method(LIBRARY_WORKERS, "name").readsResourceField(), "$where: LibraryWorkers.name() still reads an R field")
            for (type in listOf("Ldemo/app/R\$string;", "Ldemo/library/R\$string;")) {
                val fields = dex.classes[type]?.fields?.map { it.name } ?: emptyList()
                assertEquals(emptyList(), fields, "$where: inlined fields remain in $type")
            }
        }

        val second = build(mode, "assembleDebug", "assembleRelease", "--configuration-cache")
        assertTrue("Configuration cache entry reused" in second.output, "An identical build reuses the configuration cache")
        val transforms = second.tasks.filter { it.path.matches(TRANSFORM_TASK) }
        assertTrue(transforms.isNotEmpty(), "No class transform task in ${second.tasks.map { it.path }}")
        transforms.forEach {
            assertEquals(TaskOutcome.UP_TO_DATE, it.outcome, "${it.path} must not run again without changes")
        }

        // A transformer setting is an input of the transform in both modes
        build(mode, "assembleDebug", "--configuration-cache", "-Pbooster.transform.thread.ignores=demo/core/*")
        val ignored = apk("app/build/outputs/apk/debug")
        assertTrue(ignored.method(CORE_WORKERS, "pool").invokes(EXECUTORS), "AGP $agpVersion, $mode: demo/core/* is ignored")
        assertFalse(ignored.method(CORE_WORKERS, "pool").invokes(SHADOW_EXECUTORS), "AGP $agpVersion, $mode: demo/core/* is ignored")
        assertTrue(ignored.method(WORKERS, "pool").invokes(SHADOW_EXECUTORS), "AGP $agpVersion, $mode: other classes are still transformed")
    }

    private fun checkDynamicFeature(mode: String) {
        copyFixture()
        build(mode, "assembleDebug", ":app:bundleRelease", "-Pdynamic_feature=true")

        val bundle = projectDir.root.resolve("app/build/outputs/bundle/release/app-release.aab")
        val splits = listOf(
            Triple("debug", apk("app/build/outputs/apk/debug"), apk("feature/build/outputs/apk/debug")),
            Triple("release", Dex.of(bundle, "base/dex/"), Dex.of(bundle, "feature/dex/"))
        )
        for ((variant, base, feature) in splits) {
            val where = "AGP $agpVersion, $mode, $variant"
            base.assertThreadsAreOptimized(where, WORKERS, LIBRARY_WORKERS, CORE_WORKERS)
            base.assertPlatformCallsAreRedirected(where, debuggable = variant == "debug")
            base.assertStartupHooksAreInstalled(where)
            base.assertRuntimeIsPackaged(where)
            feature.assertThreadsAreOptimized(where, FEATURE_WORKERS)

            assertFalse(FEATURE_WORKERS in base.classes, "$where: feature classes leaked into the base split")
            assertFalse(WORKERS in feature.classes, "$where: base classes leaked into the feature split")
            val duplicated = feature.classes.keys.filter { it.startsWith(INSTRUMENT) }
            assertEquals(emptyList(), duplicated, "$where: the feature split duplicates the Booster runtime")

            // Each split inlines its own symbols and keeps reading the base module's fields
            assertFalse(base.method(RES, "title").readsResourceField(), "$where: Res.title() still reads an R field")
            assertFalse(feature.method(FEATURE_WORKERS, "label").readsResourceField(), "$where: FeatureWorkers.label() still reads an R field")
            val read = feature.method(FEATURE_WORKERS, "baseTitle").references().filterIsInstance<FieldReference>().singleOrNull()
            assertNotNull(read, "$where: FeatureWorkers.baseTitle() must read the base module's field")
            assertEquals("Ldemo/app/R\$string;", read.definingClass, where)
            val declared = base.classes[read.definingClass]?.fields?.map { it.name } ?: emptyList()
            assertTrue(read.name in declared, "$where: the base split dropped ${read.definingClass}.${read.name}, which the feature reads")
        }
    }

    private fun Dex.assertThreadsAreOptimized(where: String, vararg owners: String) {
        for (owner in owners) {
            when (owner) {
                CORE_WORKERS -> {
                    assertTrue(method(owner, "pool").invokes(SHADOW_EXECUTORS), "$where: $owner.pool() is not optimized")
                    assertFalse(method(owner, "pool").invokes(EXECUTORS), "$where: $owner.pool() still calls Executors")
                }
                else -> {
                    assertTrue(method(owner, "thread").creates(SHADOW_THREAD), "$where: $owner.thread() is not renamed")
                    assertFalse(method(owner, "thread").creates(THREAD), "$where: $owner.thread() still creates a plain Thread")
                }
            }
        }
        if (WORKERS in owners) {
            assertTrue(method(WORKERS, "namedThread").creates(SHADOW_THREAD), "$where: Workers.namedThread() is not renamed")
            assertTrue(method(WORKERS, "pool").invokes(SHADOW_EXECUTORS), "$where: Workers.pool() is not optimized")
            assertFalse(method(WORKERS, "pool").invokes(EXECUTORS), "$where: Workers.pool() still calls Executors")
            assertTrue(method(WORKERS, "timer").creates(SHADOW_TIMER), "$where: Workers.timer() is not renamed")
            assertFalse(method(WORKERS, "timer").creates(TIMER), "$where: Workers.timer() still creates a plain Timer")
        }
    }

    private fun Dex.assertPlatformCallsAreRedirected(where: String, debuggable: Boolean) {
        assertTrue(method(PLATFORM, "toast").invokes(SHADOW_TOAST, "show"), "$where: Toast.show() is not redirected")
        assertFalse(method(PLATFORM, "toast").invokes(TOAST, "show"), "$where: Toast.show() is still called directly")
        assertTrue(method(PLATFORM, "player").invokes(SHADOW_MEDIA_PLAYER, "create"), "$where: MediaPlayer.create() is not redirected")
        assertFalse(method(PLATFORM, "player").invokes(MEDIA_PLAYER, "create"), "$where: MediaPlayer.create() is still called directly")
        // Logs are only silenced in builds that are not debuggable
        assertEquals(!debuggable, method(PLATFORM, "log").invokes(SHADOW_LOG, "d"), "$where: Log.d() redirection")
        assertEquals(debuggable, method(PLATFORM, "log").invokes(LOG, "d"), "$where: direct Log.d() call")
    }

    private fun Dex.assertStartupHooksAreInstalled(where: String) {
        val onCreate = method(APPLICATION, "onCreate")
        assertTrue(onCreate.invokes(ACTIVITY_THREAD_HOOKER, "hook"), "$where: the ActivityThread hook is missing")
        assertTrue(onCreate.invokes(FINALIZER_WATCHDOG_DAEMON_KILLER, "kill"), "$where: the finalizer watchdog hook is missing")
        assertTrue(onCreate.invokes(RES_CHECKER, "checkRes"), "$where: the resource check is missing in onCreate")
        assertTrue(method(APPLICATION, "attachBaseContext").invokes(RES_CHECKER, "checkRes"), "$where: the resource check is missing in attachBaseContext")
    }

    private fun Dex.assertRuntimeIsPackaged(where: String) {
        val runtime = listOf(SHADOW_THREAD, SHADOW_EXECUTORS, SHADOW_TOAST, SHADOW_MEDIA_PLAYER, SHADOW_LOG, RES_CHECKER, ACTIVITY_THREAD_HOOKER, FINALIZER_WATCHDOG_DAEMON_KILLER)
        assertEquals(emptyList(), runtime.filterNot { it in classes }, "$where: runtime classes are missing")
    }

    private fun copyFixture() {
        val fixture = File(System.getProperty("booster.e2e.fixture"))
        assertTrue(fixture.resolve("settings.gradle").isFile, "Fixture not found in $fixture")
        fixture.copyRecursively(projectDir.root, overwrite = true)
        val sdk = System.getProperty("android.sdk.dir").replace("\\", "\\\\")
        projectDir.root.resolve("local.properties").writeText("sdk.dir=$sdk\n")
    }

    private fun addExternalDependencyToLibrary() {
        projectDir.root.resolve("library/build.gradle").appendText("\ndependencies {\n    implementation 'com.google.code.gson:gson:2.10.1'\n}\n")
    }

    private fun build(mode: String?, vararg args: String): BuildResult = runner(mode, *args).build()

    /** Without [mode] Booster chooses one itself. */
    private fun runner(mode: String?, vararg args: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDir.root)
        .withGradleVersion(gradleVersion)
        .withArguments(args.toList() + listOfNotNull(
            "-Pagp_version=$agpVersion",
            "-Pbooster_version=${System.getProperty("booster.version")}",
            mode?.let { "-Pbooster.transform.mode=$it" },
            "--stacktrace"
        ))

    private fun apk(dir: String): Dex {
        val apks = projectDir.root.resolve(dir).listFiles { file -> file.extension == "apk" } ?: emptyArray()
        return Dex.of(apks.singleOrNull() ?: fail("Expected one APK in $dir, found ${apks.map { it.name }}"), "")
    }

}

// AGP names its instrumentation task `...WithAsm`, the scoped artifacts task belongs to Booster
private val TRANSFORM_TASK = Regex(":app:transform(Debug|Release)ClassesWith(Asm|Booster)")

/** The classes of every dex file below a directory of an APK or a bundle. */
private class Dex(val classes: Map<String, ClassDef>) {

    fun method(type: String, name: String): Method {
        val klass = classes[type] ?: fail("$type is missing, found ${classes.keys.filter { it.startsWith("Ldemo/") }}")
        return klass.methods.singleOrNull { it.name == name } ?: fail("$type has no single method $name")
    }

    companion object {
        fun of(archive: File, dir: String): Dex = ZipFile(archive).use { zip ->
            val dex = zip.entries().asSequence().filter {
                it.name.startsWith(dir) && it.name.endsWith(".dex") && '/' !in it.name.removePrefix(dir)
            }.toList()
            assertTrue(dex.isNotEmpty(), "No dex in $archive!/$dir")
            Dex(dex.flatMap { entry ->
                DexBackedDexFile(null, zip.getInputStream(entry).use { it.readBytes() }).classes
            }.associateBy { it.type })
        }
    }

}

private fun Method.references() = implementation?.instructions?.filterIsInstance<ReferenceInstruction>()?.map { it.reference } ?: emptyList()

private fun Method.invokes(owner: String, name: String? = null) = references().filterIsInstance<MethodReference>().any {
    it.definingClass == owner && it.name != "<init>" && (name == null || it.name == name)
}

/** `new-instance` of the type, or a call of one of its constructors. */
private fun Method.creates(type: String) = references().any {
    (it is TypeReference && it.type == type) || (it is MethodReference && it.definingClass == type && it.name == "<init>")
}

private fun Method.readsResourceField() = references().filterIsInstance<FieldReference>().any {
    it.definingClass.substringAfterLast('/').startsWith("R\$")
}
