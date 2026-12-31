package com.didiglobal.booster.gradle

import com.android.build.api.artifact.ScopedArtifact
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.instrumentation.InstrumentationScope
import com.android.build.api.variant.AndroidComponentsExtension
import com.android.build.api.variant.ApplicationVariant
import com.android.build.api.variant.DynamicFeatureVariant
import com.android.build.api.variant.LibraryVariant
import com.android.build.api.variant.ScopedArtifacts
import com.android.build.api.variant.Variant
import com.android.build.gradle.AppExtension
import com.android.build.gradle.BaseExtension
import com.android.build.gradle.LibraryExtension
import com.android.build.gradle.api.BaseVariant
import com.android.build.gradle.internal.tasks.AndroidVariantTask
import com.didiglobal.booster.kotlinx.capitalized
import com.didiglobal.booster.task.spi.VariantProcessor
import com.didiglobal.booster.transform.CompositeTransformer
import com.didiglobal.booster.transform.TransformListener
import com.didiglobal.booster.transform.TransformScope
import com.didiglobal.booster.transform.Transformer
import com.didiglobal.booster.transform.artifactManager
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.file.FileCollection
import org.gradle.api.initialization.dsl.ScriptHandler
import java.util.concurrent.Callable

/**
 * Represents the booster gradle plugin
 *
 * @author johnsonlee
 */
class BoosterPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        project.extensions.findByName("android") ?: throw GradleException("$project is not an Android project")
        registerTransform(project)
        setupTasks(project)
    }

    private fun setupTasks(project: Project) {
        val processors = loadVariantProcessors(project)
        project.setup(processors)

        if (project.state.executed) {
            project.legacySetup(processors)
        } else {
            project.afterEvaluate {
                project.legacySetup(processors)
            }
        }
    }

    private fun Project.setup(processors: List<VariantProcessor>) {
        val androidComponents = project.extensions.getByType(AndroidComponentsExtension::class.java)
        androidComponents.beforeVariants { variantBuilder ->
            processors.forEach { processor ->
                processor.beforeProcess(variantBuilder)
            }
        }
        androidComponents.onVariants { variant ->
            processors.forEach { processor ->
                processor.process(variant)
            }
        }
    }

    private fun Project.legacySetup(processors: List<VariantProcessor>) {
        val android = extensions.findByName("android") as? BaseExtension ?: return
        when (android) {
            is AppExtension -> android.applicationVariants
            is LibraryExtension -> android.libraryVariants
            else -> emptyList<BaseVariant>()
        }.takeIf<Collection<BaseVariant>>(Collection<BaseVariant>::isNotEmpty)?.let { variants ->
            variants.forEach { variant ->
                processors.forEach { processor ->
                    processor.process(variant)
                }
            }
        }
    }

    private fun registerTransform(project: Project) {
        val classLoader = project.buildscript.classLoader
        if (lookupTransformers(classLoader).isEmpty()) {
            // Registering a class transformation without transformer only costs build time,
            // see https://github.com/didi/booster/issues/498
            project.logger.info("No transformer found for ${project.path}, skip registering class transformation")
            return
        }

        val transformers = loadTransformers(classLoader)
        val requested = project.findProperty(PROPERTY_TRANSFORM_MODE)?.toString()
        val mode = resolveTransformMode(requested, transformers)
        project.logger.lifecycle(describeTransformScope(project.path, mode, transformers))
        when (mode) {
            TRANSFORM_MODE_INSTRUMENTATION -> registerInstrumentation(project, classLoader, requested == TRANSFORM_MODE_INSTRUMENTATION)
            TRANSFORM_MODE_SCOPED_ARTIFACTS -> registerScopedArtifactsTransform(project, classLoader)
        }
    }

    /**
     * Transforms classes one by one with AGP instrumentation, the boundaries of the inputs are preserved,
     * so that only the changed classes/jars are re-instrumented and re-dexed in incremental builds.
     *
     * A variant which instruments its dependencies and depends on other projects is transformed with
     * [ScopedArtifacts] instead, unless instrumentation is [forced], see [instrumentsDependenciesTooEarly]
     */
    private fun registerInstrumentation(project: Project, classLoader: ClassLoader, forced: Boolean) {
        val androidComponents = project.extensions.getByType(AndroidComponentsExtension::class.java)
        val service = project.gradle.sharedServices.registerIfAbsent(
            BoosterInstrumentationService.nameOf(project.path),
            BoosterInstrumentationService::class.java
        ) {}
        val inputsOfInstrumentedDependencies = project.dependOnInputsOfInstrumentedDependencies()

        androidComponents.onVariants { variant ->
            val scope = if (variant is LibraryVariant) InstrumentationScope.PROJECT else InstrumentationScope.ALL
            if (scope == InstrumentationScope.ALL && variant.runtimeConfiguration.instrumentsDependenciesTooEarly) {
                project.logger.lifecycle(describeProjectDependencies(project.path, variant.name, forced))
                if (!forced) {
                    transformScopedArtifacts(project, classLoader, androidComponents, variant)
                    return@onVariants
                }
            }

            service.get().register(project.path, variant.name, loadTransformers(classLoader))
            val mergedManifests = variant.mergedManifests
            val symbolList = variant.symbolList
            if (scope == InstrumentationScope.ALL) {
                inputsOfInstrumentedDependencies[variant.name] = listOf(mergedManifests, symbolList)
            }
            variant.instrumentation.transformClassesWith(BoosterAsmClassVisitorFactory::class.java, scope) { params ->
                params.projectPath.set(project.path)
                params.variantName.set(variant.name)
                params.applicationId.set(variant.namespace)
                params.dynamicFeatureBuild.set(variant.isDynamicFeatureBuild)
                params.dependenciesInstrumented.set(scope == InstrumentationScope.ALL)
                params.debuggable.set(variant.isDebuggable)
                params.dataBindingEnabled.set(project.isDataBindingEnabled)
                params.properties.set(project.boosterProperties)
                params.dependencies.set(variant.runtimeConfiguration.incoming.resolutionResult.rootComponent.map(ResolvedComponentResult::dependencyIds))
                params.projectDir.set(project.layout.projectDirectory)
                params.bootClasspath.set(androidComponents.sdkComponents.bootClasspath)
                params.mergedManifests.from(mergedManifests)
                params.symbolList.from(symbolList)
                params.service.set(service)
            }
        }
    }

    /**
     * Transforms all classes into a single jar with [ScopedArtifacts], a change of single class causes
     * the whole jar to be re-dexed in incremental builds.
     */
    private fun registerScopedArtifactsTransform(project: Project, classLoader: ClassLoader) {
        val androidComponents = project.extensions.getByType(AndroidComponentsExtension::class.java)
        androidComponents.onVariants { variant ->
            transformScopedArtifacts(project, classLoader, androidComponents, variant)
        }
    }

    private fun transformScopedArtifacts(
        project: Project,
        classLoader: ClassLoader,
        androidComponents: AndroidComponentsExtension<*, *, *>,
        variant: Variant
    ) {
        val transform = project.tasks.register(
            "transform${variant.name.capitalized()}ClassesWithBooster",
            BoosterTransformTask::class.java
        ) {
            // A parent project can supply Booster while a child adds its own providers.
            val scripts = generateSequence(project) { owner -> owner.parent }.toList().asReversed()
            it.transformerClasspath.from(scripts.map { owner ->
                owner.buildscript.configurations.getByName(ScriptHandler.CLASSPATH_CONFIGURATION)
            })
            it.discoverTransformers(classLoader)
            it.variantName = variant.name
            it.dynamicFeatureBuild = variant.isDynamicFeatureBuild
            it.debuggable = variant.isDebuggable
            it.dataBindingEnabled = project.isDataBindingEnabled
            it.projectDirectory.set(project.layout.projectDirectory)
            it.artifactManager = variant.artifactManager
            if (variant is ApplicationVariant || variant is DynamicFeatureVariant || variant is LibraryVariant) {
                it.inputs.files(variant.mergedManifests, variant.symbolList, variant.mergedRes)
            }
            it.applicationId = variant.namespace.get()
            it.bootClasspath = androidComponents.sdkComponents.bootClasspath
        }
        variant.artifacts.forScope(ScopedArtifacts.Scope.ALL)
            .use(transform).toTransform(
                ScopedArtifact.CLASSES,
                BoosterTransformTask::allJars,
                BoosterTransformTask::allDirectories,
                BoosterTransformTask::output
            )
    }

}

/**
 * The property to switch the transform mode, [TRANSFORM_MODE_AUTO] by default
 */
const val PROPERTY_TRANSFORM_MODE = "booster.transform.mode"

/**
 * Chooses [TRANSFORM_MODE_INSTRUMENTATION] if all transformers are [TransformScope.CLASS] scoped,
 * otherwise [TRANSFORM_MODE_SCOPED_ARTIFACTS]
 */
const val TRANSFORM_MODE_AUTO = "auto"

const val TRANSFORM_MODE_INSTRUMENTATION = "instrumentation"

const val TRANSFORM_MODE_SCOPED_ARTIFACTS = "scoped-artifacts"

/**
 * Describes the finalized transform scope and the transformers which require [TransformScope.PROGRAM]
 */
internal fun describeTransformScope(projectPath: String, mode: String, transformers: Collection<Transformer>): String {
    val scope = if (transformers.all { it.scope == TransformScope.CLASS }) TransformScope.CLASS else TransformScope.PROGRAM
    val builder = StringBuilder("Booster transform scope of $projectPath is $scope, classes will be transformed in `$mode` mode")
    if (scope == TransformScope.PROGRAM) {
        builder.append(", the whole program is required by:")
        transformers.filter { it.scope == TransformScope.PROGRAM }.forEach {
            it.describe(builder, 1)
        }
        builder.append("\nIncremental builds are slower in `$TRANSFORM_MODE_SCOPED_ARTIFACTS` mode, see https://github.com/didi/booster/issues/498")
    }
    if (mode == TRANSFORM_MODE_INSTRUMENTATION && scope == TransformScope.PROGRAM) {
        builder.append("\nWARNING: `$TRANSFORM_MODE_INSTRUMENTATION` mode is forced by $PROPERTY_TRANSFORM_MODE, the transformers above may not work as expected")
    }
    return builder.toString()
}

private fun TransformListener.describe(builder: StringBuilder, depth: Int) {
    builder.append("\n").append("  ".repeat(depth)).append("- ").append(javaClass.name).append(": ").append(scope)
    if (this is CompositeTransformer) {
        delegates.forEach {
            it.describe(builder, depth + 1)
        }
    }
}

/**
 * Resolves the transform mode from the property value and the scopes of transformers
 */
internal fun resolveTransformMode(mode: String?, transformers: Collection<Transformer>): String = when (mode) {
    null, "", TRANSFORM_MODE_AUTO -> if (transformers.all { it.scope == TransformScope.CLASS }) TRANSFORM_MODE_INSTRUMENTATION else TRANSFORM_MODE_SCOPED_ARTIFACTS
    TRANSFORM_MODE_INSTRUMENTATION, TRANSFORM_MODE_SCOPED_ARTIFACTS -> mode
    else -> throw GradleException("Unsupported $PROPERTY_TRANSFORM_MODE `$mode`, expected `$TRANSFORM_MODE_AUTO`, `$TRANSFORM_MODE_INSTRUMENTATION` or `$TRANSFORM_MODE_SCOPED_ARTIFACTS`")
}

/**
 * To transform the artifact of a project (e.g. to dex a library module with desugaring), AGP asks Gradle for
 * the instrumented form of the dependencies of that project, and Gradle instruments the external ones as soon as
 * it resolves them: it only waits for what produces those artifacts, not for the parameters of instrumentation.
 * The merged manifest and the symbol list might then be missing, or left over from the previous build,
 * and nothing can be ordered before that step: it's neither a task nor does it depend on any.
 *
 * Variants without project dependencies are safe, all of their dependencies are instrumented by the tasks
 * which [dependOnInputsOfInstrumentedDependencies] takes care of.
 */
internal val Configuration.instrumentsDependenciesTooEarly: Boolean
    get() = allDependencies.any { it is ProjectDependency }

/**
 * Describes how the variant which depends on other projects is transformed
 */
internal fun describeProjectDependencies(projectPath: String, variantName: String, forced: Boolean): String {
    val variant = "variant `$variantName` of $projectPath"
    val reason = "it depends on other projects, and AGP instruments their dependencies before the merged manifest and the symbol list of $projectPath are produced"
    return when {
        forced -> "WARNING: `$TRANSFORM_MODE_INSTRUMENTATION` mode is forced by $PROPERTY_TRANSFORM_MODE for $variant, but $reason. " +
                "The transformers which read those artifacts fail or see the files of the previous build"
        else -> "Booster transforms $variant in `$TRANSFORM_MODE_SCOPED_ARTIFACTS` mode: $reason. " +
                "Incremental builds are slower in this mode, set $PROPERTY_TRANSFORM_MODE=$TRANSFORM_MODE_INSTRUMENTATION if none of the transformers reads those artifacts"
    }
}

/**
 * The AGP tasks which consume the dependencies instrumented by [com.android.build.gradle.internal.dependency.AsmClassesTransform],
 * either directly or through the dexing artifact transforms
 */
private val CONSUMERS_OF_INSTRUMENTED_DEPENDENCIES = setOf(
    "com.android.build.gradle.internal.tasks.DexArchiveBuilderTask",
    "com.android.build.gradle.internal.tasks.DexFileDependenciesTask",
    "com.android.build.gradle.internal.tasks.DexMergingTask",
    "com.android.build.gradle.internal.tasks.GlobalSyntheticsMergeTask",
    "com.android.build.gradle.internal.tasks.L8DexDesugarLibTask",
    "com.android.build.gradle.internal.tasks.R8Task",
    "com.android.build.gradle.internal.tasks.RecalculateStackFramesTask",
)

/**
 * AGP instruments the dependencies with artifact transforms, however, Gradle only schedules the producers of
 * the transform parameters for project dependencies, not for external dependencies, as a result, the transformers
 * might read the artifacts (e.g. the merged manifest) before they are produced in a clean build.
 * To make sure the inputs of instrumentation are available, the tasks which consume the instrumented
 * dependencies have to depend on the inputs explicitly, see https://github.com/didi/booster/issues/500
 *
 * @return the mutable inputs of instrumentation keyed by variant name
 */
private fun Project.dependOnInputsOfInstrumentedDependencies(): MutableMap<String, List<FileCollection>> {
    val inputs = mutableMapOf<String, List<FileCollection>>()
    tasks.withType(AndroidVariantTask::class.java).configureEach { task ->
        if (task.isConsumerOfInstrumentedDependencies) {
            // the variant name is not available until the task is configured by AGP
            task.dependsOn(Callable {
                inputs[task.variantName].orEmpty()
            })
        }
    }
    return inputs
}

/**
 * Matches by class name to tolerate the AGP tasks which are absent in some versions
 */
private val Task.isConsumerOfInstrumentedDependencies: Boolean
    get() = generateSequence<Class<*>>(javaClass, Class<*>::getSuperclass).any {
        it.name in CONSUMERS_OF_INSTRUMENTED_DEPENDENCIES
    }

private const val PROPERTY_PREFIX = "booster."

internal val Project.boosterProperties: Map<String, String>
    get() = properties.filter { (name, value) ->
        (name.startsWith(PROPERTY_PREFIX) || name == "android.nonTransitiveRClass") && value != null
    }.mapValues {
        it.value.toString()
    }

private val Variant.isDynamicFeatureBuild: Boolean
    get() = this is DynamicFeatureVariant || (this is ApplicationVariant && AGP.run { hasDynamicFeature })

/**
 * Only namespaced scalar extras are implicit transformer inputs. Gradle also puts user-level
 * properties in ext, so leave those to ProviderFactory instead of copying them into the task.
 */
internal val Project.transformProperties: Map<String, String>
    get() {
        val settings = mutableMapOf<String, String>()
        for (owner in generateSequence(this) { it.parent }.toList().asReversed()) {
            for ((name, value) in owner.extensions.extraProperties.properties) {
                if ('.' !in name || name.startsWith(PROPERTY_PREFIX)) continue
                if (value !is String && value !is Number && value !is Boolean) continue
                if (owner.providers.gradleProperty(name).orNull == value) continue
                settings[name] = value.toString()
            }
        }
        return settings
    }

private val Project.isDataBindingEnabled: Boolean
    get() = try {
        (extensions.findByName("android") as? CommonExtension<*, *, *, *>)?.dataBinding?.enable == true
    } catch (e: Throwable) {
        false
    }

/**
 * Returns the identifiers of all transitive dependencies
 */
private fun ResolvedComponentResult.dependencyIds(): List<String> {
    val visited = LinkedHashSet<String>()
    val queue = ArrayDeque<ResolvedComponentResult>()
    queue.add(this)
    while (queue.isNotEmpty()) {
        queue.removeFirst().dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { dependency ->
            if (visited.add(dependency.selected.id.displayName)) {
                queue.add(dependency.selected)
            }
        }
    }
    return visited.sorted()
}
