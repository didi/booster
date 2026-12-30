package com.didiglobal.booster.transform.finalizer.watchdog.daemon

import com.didiglobal.booster.instrument.FinalizerWatchdogDaemonKiller
import com.didiglobal.booster.transform.AbstractTransformContext
import com.didiglobal.booster.transform.ArtifactManager
import com.didiglobal.booster.transform.asm.AsmTransformer
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FinalizerWatchdogDaemonTransformerTest {

    @Test
    fun `inherited onCreate calls the parent and installs the hook`() {
        val app = transform(Inherited::class.java)
        app.onCreate()
        assertEquals(1, app.calls)
        assertEquals(1, FinalizerWatchdogDaemonKiller.calls)
    }

    @Test
    fun `final onCreate inherited through an intermediate parent is never overridden`() {
        val app = transform(InheritedFinal::class.java)
        assertFalse(app.javaClass.declaredMethods.any { it.name == "onCreate" })
        app.onCreate()
        assertEquals(2, app.calls)
        assertEquals(0, FinalizerWatchdogDaemonKiller.calls)
        assertTrue("final" in report && "FinalParent.onCreate" in report, report)
    }

    @Test
    fun `unavailable method metadata prevents a speculative override`() {
        val app = transform(InheritedFinal::class.java, classpath = emptyList())
        assertFalse(app.javaClass.declaredMethods.any { it.name == "onCreate" })
        app.onCreate()
        assertEquals(2, app.calls)
        assertEquals(0, FinalizerWatchdogDaemonKiller.calls)
        assertTrue("cannot inspect" in report && "Intermediate" in report, report)
    }

    @Test
    fun `declared onCreate keeps its implementation and installs the hook once`() {
        val app = transform(Declared::class.java)
        app.onCreate()
        assertEquals(2, app.calls)
        assertEquals(1, FinalizerWatchdogDaemonKiller.calls)
    }

    @Test
    fun `non-application classes are untouched`() {
        val app = transform(Inherited::class.java, "other.Application")
        app.onCreate()
        assertEquals(1, app.calls)
        assertEquals(0, FinalizerWatchdogDaemonKiller.calls)
    }

    open class Parent {
        var calls = 0
        open fun onCreate() {
            calls++
        }
    }

    class Inherited : Parent()

    open class FinalParent : Parent() {
        final override fun onCreate() {
            super.onCreate()
            calls++
        }
    }

    open class Intermediate : FinalParent()

    class InheritedFinal : Intermediate()

    class Declared : Parent() {
        override fun onCreate() {
            super.onCreate()
            calls++
        }
    }

    private lateinit var report: String

    private fun transform(
        type: Class<out Parent>,
        application: String = type.name,
        classpath: List<File> = listOf(File(type.protectionDomain.codeSource.location.toURI()))
    ): Parent {
        FinalizerWatchdogDaemonKiller.calls = 0
        val manifest = File.createTempFile("finalizer", ".xml")
        val context = object : AbstractTransformContext("app", "debug", emptyList(), runtimeClasspath = classpath) {
            override val artifacts = object : ArtifactManager {
                override fun get(type: String) = if (type == ArtifactManager.MERGED_MANIFESTS) listOf(manifest) else emptyList()
            }
        }
        val input = type.getResourceAsStream("/" + type.name.replace('.', '/') + ".class")!!.use { it.readBytes() }
        val watchdog = FinalizerWatchdogDaemonTransformer()
        val transformer = AsmTransformer(listOf(watchdog))
        val bytes = try {
            manifest.writeText("""<manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application android:name="$application"/>
            </manifest>""")
            transformer.onPreTransform(context)
            try {
                transformer.transform(context, input)
            } finally {
                transformer.onPostTransform(context)
                report = watchdog.getReport(context, "report.txt").readText()
            }
        } finally {
            context.klassPool.close()
            context.bootKlassPool.close()
            manifest.delete()
        }
        return object : ClassLoader(type.classLoader) {
            fun load() = defineClass(type.name, bytes, 0, bytes.size).getDeclaredConstructor().newInstance() as Parent
        }.load()
    }
}
