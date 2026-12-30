### Scoped transform tasks and the configuration cache

`BoosterTransformTask.variant` has been removed. Build logic that accessed this property must migrate to `variantName`, `applicationId`, `debuggable` or `dataBindingEnabled`. Use `androidComponents.onVariants` during configuration for other AGP variant data.

Scoped transforms now track late changes to `booster.*` and namespaced scalar extras such as `ext["myplugin.flag"] = true`. Gradle properties remain available through `TransformContext`. For additional settings, add string values to the task's `transformProperties` map.
