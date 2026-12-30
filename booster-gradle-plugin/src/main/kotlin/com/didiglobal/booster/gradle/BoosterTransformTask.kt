package com.didiglobal.booster.gradle

import com.didiglobal.booster.kotlinx.NCPU
import com.didiglobal.booster.kotlinx.search
import com.didiglobal.booster.kotlinx.touch
import com.didiglobal.booster.transform.ClassEmitter
import com.didiglobal.booster.transform.AbstractTransformContext
import com.didiglobal.booster.transform.ArtifactManager
import com.didiglobal.booster.transform.CompositeTransformer
import com.didiglobal.booster.transform.TransformListener
import com.didiglobal.booster.transform.Transformer
import com.didiglobal.booster.transform.util.CompositeCollector
import com.didiglobal.booster.transform.util.collect
import com.google.common.collect.Sets
import org.apache.commons.compress.archivers.jar.JarArchiveEntry
import org.apache.commons.compress.archivers.jar.JarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ParallelScatterZipCreator
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.parallel.InputStreamSupplier
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.CompileClasspath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.io.IOException
import java.net.URLClassLoader
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.inject.Inject

abstract class BoosterTransformTask : DefaultTask() {

    @get:Input
    abstract var applicationId: String

    @get:Input
    abstract val boosterProperties: MapProperty<String, String>

    /** Additional settings for third-party transformers. */
    @get:Input
    abstract val transformProperties: MapProperty<String, String>

    init {
        val owner = project
        boosterProperties.convention(owner.provider { owner.boosterProperties })
        transformProperties.convention(owner.provider { owner.transformProperties })
    }

    @get:Classpath
    abstract val transformerClasspath: ConfigurableFileCollection

    @get:Input
    abstract val transformerProviders: ListProperty<String>

    @Transient
    private var discoveredTransformers: Collection<Transformer>? = null

    @Transient
    private var restoredLoader: URLClassLoader? = null

    private var customTransformers: Collection<Transformer>? = null

    /**
     * Explicit instances may carry constructor state that service discovery cannot reproduce.
     * They must be configuration-cache compatible. Register a service provider instead for
     * transformers that hold JVM resources such as management beans or class loaders.
     */
    @get:Internal
    var transformers: Collection<Transformer>
        get() = customTransformers ?: discoveredTransformers ?: restoreTransformers()
        set(value) {
            customTransformers = value
        }

    internal fun discoverTransformers(classLoader: ClassLoader) {
        val services = loadTransformers(classLoader)
        transformerProviders.set(services.providerNames())
        discoveredTransformers = services
    }

    private fun restoreTransformers(): Collection<Transformer> {
        val urls = transformerClasspath.files.map { it.toURI().toURL() }.toTypedArray()
        val loader = URLClassLoader(urls, BoosterTransformTask::class.java.classLoader)
        restoredLoader = loader
        val services = loadTransformers(loader)
        val actual = services.providerNames()
        val expected = transformerProviders.get()
        check(actual == expected) {
            "Transformer providers changed for $path after cache restoration. Expected $expected, found $actual"
        }
        discoveredTransformers = services
        return services
    }

    @get:Input
    var variantName: String = ""

    @get:Input
    var dynamicFeatureBuild: Boolean = false

    @get:Input
    var debuggable: Boolean = false

    @get:Input
    var dataBindingEnabled: Boolean = false

    @get:Internal
    abstract val projectDirectory: DirectoryProperty

    @get:Internal
    abstract var artifactManager: ArtifactManager

    @get:CompileClasspath
    abstract var bootClasspath: Provider<List<RegularFile>>

    @get:InputFiles
    abstract val allJars: ListProperty<RegularFile>

    @get:InputFiles
    abstract val allDirectories: ListProperty<Directory>

    @get:OutputFile
    abstract val output: RegularFileProperty

    @get:Inject
    abstract val providers: ProviderFactory

    // The concurrent key set is execution state and cannot be serialized by the configuration cache.
    @Transient
    @Volatile
    private var seen: MutableSet<String>? = null

    private val entries: MutableSet<String>
        get() = seen ?: synchronized(this) {
            seen ?: Sets.newConcurrentHashSet<String>().also { seen = it }
        }

    private val consumerRules = ConsumerRules()

    @TaskAction
    fun taskAction() {
        try {
            transformClasses(transformers)
        } finally {
            restoredLoader?.close()
        }
    }

    private fun transformClasses(transformers: Collection<Transformer>) {
        val settings = transformProperties.get() + boosterProperties.get()
        val generated = GeneratedClasses()
        val context = object : ClassEmitter by generated, AbstractTransformContext(
            applicationId,
            variantName,
            bootClasspath.get().map(RegularFile::getAsFile),
            compileClasspath,
            compileClasspath
        ) {
            override val projectDir = projectDirectory.get().asFile
            override val artifacts = artifactManager
            override val isDynamicFeatureBuild: Boolean = dynamicFeatureBuild
            override val isDebuggable: Boolean = debuggable
            override val isDataBindingEnabled: Boolean = dataBindingEnabled

            private fun property(name: String) = settings[name] ?: providers.gradleProperty(name).orNull

            override fun hasProperty(name: String): Boolean = property(name) != null
            override fun <T> getProperty(name: String, default: T): T = property(name).toProperty(default)
        }
        val executor = Executors.newFixedThreadPool(NCPU)
        try {
            transformers.map {
                executor.submit {
                    it.onPreTransform(context)
                }
            }.forEach {
                it.get()
            }

            compileClasspath.map { input ->
                executor.submit {
                    input.takeIf {
                        it.collect(CompositeCollector(context.collectors)).isNotEmpty()
                    }
                }
            }.forEach {
                it.get()
            }
            JarArchiveOutputStream(output.get().asFile.touch().outputStream().buffered()).use { jos ->
                val creator = ParallelScatterZipCreator(
                    ThreadPoolExecutor(
                        NCPU,
                        NCPU,
                        0L,
                        TimeUnit.MILLISECONDS,
                        LinkedBlockingQueue<Runnable>(),
                        Executors.defaultThreadFactory()
                    ) { runnable, _ ->
                        runnable.run()
                    }
                )

                compileClasspath.map {
                    executor.submit {
                        it.transform("", creator) { bytecode ->
                            transformers.fold(bytecode) { bytes, transformer ->
                                transformer.transform(context, bytes)
                            }
                        }
                    }
                }.forEach {
                    it.get()
                }
                writeConsumerRules(creator)
                creator.writeTo(jos)
                generated.writeTo(jos, entries)
            }

            transformers.map {
                executor.submit {
                    it.onPostTransform(context)
                }
            }.forEach {
                it.get()
            }
        } finally {
            executor.shutdown()
            executor.awaitTermination(1L, TimeUnit.HOURS)
        }
    }

    private val compileClasspath: Collection<File>
        get() = (allJars.get() + allDirectories.get()).map {
            it.asFile
        }


    /**
     * Transform this file or directory to the output by the specified transformer
     *
     * @param transformer The byte data transformer
     */
    fun File.transform(
        prefix: String,
        creator: ParallelScatterZipCreator,
        transformer: (ByteArray) -> ByteArray = { it -> it }
    ) {
        when {
            isDirectory -> {
                this.toURI().let { base ->
                    val rules = mutableListOf<ConsumerRule>()
                    this.search {
                        it.extension.lowercase() == "class" || base.relativize(it.toURI()).path.isConsumerRule()
                    }.forEach {
                        val name = base.relativize(it.toURI()).path
                        when {
                            name.isConsumerRule() -> rules.add(ConsumerRule(name, it.readBytes()))
                            it.extension.lowercase() == "class" -> it.transform(creator, name, transformer)
                        }
                    }
                    consumerRules.add(rules)
                }
            }

            isFile      -> when (extension.lowercase()) {
                "jar" -> ZipInputStream(this.inputStream()).use {
                    it.transform(creator, ::JarArchiveEntry, transformer)
                }

                "class" -> transform(creator, "$prefix/$name".substring(1), transformer)
                else -> println("Not transform file $path")
            }

            else        -> throw IOException("Unexpected file: ${this.canonicalPath}")
        }
    }

    fun File.transform(creator: ParallelScatterZipCreator, name: String, transformer: (ByteArray) -> ByteArray) {
        // Directory and jar inputs are submitted concurrently. Reserve the path before queuing work.
        if (!entries.add(name)) {
            return
        }
        val entry = JarArchiveEntry(name).apply {
            method = JarArchiveEntry.DEFLATED
        }
        creator.addArchiveEntry(entry) {
            transformer(readBytes()).inputStream()
        }
    }

    fun ZipInputStream.transform(
        creator: ParallelScatterZipCreator,
        entryFactory: (ZipEntry) -> ZipArchiveEntry = ::ZipArchiveEntry,
        transformer: (ByteArray) -> ByteArray
    ) {
        val rules = mutableListOf<ConsumerRule>()
        while (true) {
            val next = nextEntry ?: break
            if (!next.isDirectory && next.name.isConsumerRule()) {
                rules.add(ConsumerRule(next.name, readBytes()))
                continue
            }
            val entry = next.takeIf(::isValidate) ?: continue
            if (entries.add(entry.name)) {
                val zae = entryFactory(entry)
                // AGP can supply uncompressed jars. Match the compression used for directory inputs.
                if (!entry.isDirectory) {
                    zae.method = ZipEntry.DEFLATED
                }
                val data = readBytes()
                val stream = InputStreamSupplier {
                    if (entry.isDirectory) {
                        data.inputStream()
                    } else {
                        transformer(data).inputStream()
                    }
                }
                creator.addArchiveEntry(zae, stream)
            }
        }
        consumerRules.add(rules)
    }

    internal fun writeConsumerRules(creator: ParallelScatterZipCreator) = consumerRules.writeTo(creator)

    private fun isValidate(entry: ZipEntry): Boolean {
        return (entry.isDirectory || entry.name.endsWith(".class")) && !entry.name.startsWith("META-INF/")
    }
}

private fun Iterable<TransformListener>.providerNames(): List<String> = flatMap { provider ->
    val delegates = if (provider is CompositeTransformer) provider.delegates.providerNames() else emptyList()
    listOf(provider.javaClass.name) + delegates
}
