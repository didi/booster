package com.didiglobal.booster.android.gradle.v8_2

import org.gradle.testkit.runner.GradleRunner
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.jf.dexlib2.Opcode
import org.jf.dexlib2.dexbacked.DexBackedDexFile
import org.jf.dexlib2.iface.ClassDef
import org.jf.dexlib2.iface.instruction.NarrowLiteralInstruction
import org.jf.dexlib2.iface.instruction.ReferenceInstruction
import org.jf.dexlib2.iface.reference.FieldReference
import java.io.File
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DynamicFeatureTest {

    @get:Rule
    val projectDir = TemporaryFolder()

    @Test
    fun `feature classes stay in their split with instrumentation`() = checkBundles("instrumentation")

    @Test
    fun `feature classes stay in their split with scoped artifacts`() = checkBundles("scoped-artifacts")

    private fun checkBundles(mode: String) {
        write("settings.gradle", """
            dependencyResolutionManagement {
                repositories {
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = 'feature-test'
            include ':app', ':feature'
        """)
        write("app/build.gradle", """
            plugins { id 'com.android.application'; id 'com.didiglobal.booster' }
            android {
                namespace 'demo.app'
                compileSdk 34
                defaultConfig { minSdk 24; versionCode 1; versionName '1.0' }
                dynamicFeatures = [':feature']
                buildTypes.release { minifyEnabled true; proguardFiles 'rules.pro' }
            }
        """)
        write("app/rules.pro", "-keep class demo.** { *; }")
        write("app/src/main/AndroidManifest.xml", "<manifest/>")
        write("app/src/main/res/values/strings.xml", """<resources><string name="base_title">Demo</string></resources>""")
        write("app/src/main/java/demo/app/Base.java", """
            package demo.app;
            public class Base { public int title() { return R.string.base_title; } }
        """)
        write("feature/build.gradle", """
            plugins { id 'com.android.dynamic-feature'; id 'com.didiglobal.booster' }
            android {
                namespace 'demo.feature'
                compileSdk 34
                defaultConfig { minSdk 24 }
            }
            dependencies { implementation project(':app') }
        """)
        write("feature/src/main/AndroidManifest.xml", """
            <manifest xmlns:dist="http://schemas.android.com/apk/distribution">
                <dist:module dist:instant="false" dist:title="@string/base_title">
                    <dist:delivery><dist:on-demand/></dist:delivery>
                    <dist:fusing dist:include="true"/>
                </dist:module>
            </manifest>
        """)
        write("feature/src/main/res/values/strings.xml", """<resources><string name="label">Feature</string></resources>""")
        write("feature/src/main/java/demo/feature/Feature.java", """
            package demo.feature;
            public class Feature {
                public int label() { return R.string.label; }
                public int baseTitle() { return demo.app.R.string.base_title; }
            }
        """)

        GradleRunner.create()
            .withProjectDir(projectDir.root)
            .withPluginClasspath(System.getProperty("dynamic.feature.classpath").split(File.pathSeparator).map(::File))
            .withArguments(":app:bundleDebug", ":app:bundleRelease", "-Pbooster.transform.mode=$mode")
            .build()

        for (variant in listOf("debug", "release")) {
            val report = projectDir.root.resolve("feature/build/reports/booster-transform-r-inline/$variant/report.txt")
            val lines = report.readLines()
            val label = lines.single { "demo/feature/Feature.label()I" in it }
                .substringAfter("=> ").substringBefore(':').toInt()
            assertFalse(lines.any { "Unresolvable symbol" in it })
            ZipFile(projectDir.root.resolve("app/build/outputs/bundle/$variant/app-$variant.aab")).use { bundle ->
                val base = bundle.dex("base")
                val feature = bundle.dex("feature")
                assertTrue(base.any { it.type == "Ldemo/app/Base;" })
                assertFalse(base.any { it.type == "Ldemo/feature/Feature;" })
                assertFalse(feature.any { it.type == "Ldemo/app/Base;" })

                val klass = feature.single { it.type == "Ldemo/feature/Feature;" }
                val inlined = klass.instructions("label")
                assertFalse(inlined.any { it.opcode == Opcode.SGET }, "$mode $variant label still reads a field")
                assertTrue(inlined.any { it is NarrowLiteralInstruction && it.narrowLiteral == label },
                    "$mode $variant label should load $label")

                val read = klass.instructions("baseTitle").single { it.opcode == Opcode.SGET } as ReferenceInstruction
                val field = read.reference as FieldReference
                assertEquals("Ldemo/app/R\$string;", field.definingClass)
                assertEquals("base_title", field.name)
                assertTrue(base.single { it.type == field.definingClass }.staticFields.any {
                    it.name == field.name && it.type == field.type
                }, "$mode $variant must retain the referenced base field")
            }
        }
    }

    private fun ClassDef.instructions(name: String) = methods.single {
        it.name == name && it.parameterTypes.isEmpty() && it.returnType == "I"
    }.implementation!!.instructions

    private fun ZipFile.dex(module: String): List<ClassDef> = entries().asSequence().filter {
        it.name.startsWith("$module/dex/") && it.name.endsWith(".dex")
    }.flatMap { entry ->
        getInputStream(entry).use { DexBackedDexFile(null, it.readBytes()).classes.asSequence() }
    }.toList()

    private fun write(path: String, text: String) {
        projectDir.root.resolve(path).apply {
            parentFile.mkdirs()
            writeText(text.trimIndent())
        }
    }

}
