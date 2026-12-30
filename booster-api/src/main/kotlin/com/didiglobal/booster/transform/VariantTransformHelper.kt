package com.didiglobal.booster.transform

import com.android.SdkConstants
import com.android.build.api.variant.ApplicationVariant
import com.android.build.api.variant.DynamicFeatureVariant
import com.android.build.api.variant.LibraryVariant
import com.android.build.api.variant.Variant
import com.didiglobal.booster.gradle.*
import com.didiglobal.booster.kotlinx.search
import java.io.File

val Variant.artifactManager: ArtifactManager
    get() = VariantArtifactManager(this)

/**
 * Keep the lazy file collections, without retaining the variant and its project services in the task.
 */
private class VariantArtifactManager(variant: Variant) : ArtifactManager {

    private val files = with(variant) {
        val producesApk = this is ApplicationVariant || this is DynamicFeatureVariant
        val supportsResources = producesApk || this is LibraryVariant
        mapOf(
            ArtifactManager.AAR to if (this is LibraryVariant) aar else null,
            ArtifactManager.ALL_CLASSES to allClasses,
            ArtifactManager.APK to if (producesApk) apk else null,
            ArtifactManager.MERGED_ASSETS to if (supportsResources) mergedAssets else null,
            ArtifactManager.MERGED_RES to mergedRes,
            ArtifactManager.MERGED_MANIFESTS to mergedManifests,
            ArtifactManager.PROCESSED_RES to processedRes,
            ArtifactManager.SYMBOL_LIST to if (supportsResources) symbolList else null,
            ArtifactManager.SYMBOL_LIST_WITH_PACKAGE_NAME to symbolListWithPackageName,
            ArtifactManager.DATA_BINDING_DEPENDENCY_ARTIFACTS to AGP.run { dataBindingDependencyArtifacts }
        )
    }

    override fun get(type: String): Collection<File> {
        val artifacts = files.getValue(type) ?: return emptyList()
        return when (type) {
            ArtifactManager.MERGED_MANIFESTS -> artifacts.search { SdkConstants.FN_ANDROID_MANIFEST_XML == it.name }
            ArtifactManager.PROCESSED_RES -> artifacts.search { it.name.startsWith(SdkConstants.FN_RES_BASE) && it.name.endsWith(SdkConstants.EXT_RES) }
            else -> artifacts.files
        }
    }

}
