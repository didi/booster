package com.didiglobal.booster.transform.thread

private val PROPERTY_PREFIX = Build.ARTIFACT.replace('-', '.')
internal val PROPERTY_IGNORES = "$PROPERTY_PREFIX.ignores"
internal val PROPERTY_OPTIMIZATION_ENABLED = "$PROPERTY_PREFIX.optimization.enabled"

/**
 * Thread optimization is enabled in default (to compatible with older versions)
 */
internal const val DEFAULT_OPTIMIZATION_ENABLED = true
