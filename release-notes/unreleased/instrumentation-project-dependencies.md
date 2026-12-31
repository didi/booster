### Apps with project dependencies are no longer instrumented by default

In `instrumentation` mode the merged manifest and the symbol list of an
application are parameters of AGP's class instrumentation. To transform the
artifact of a project, for example to dex a library module with desugaring, AGP
asks Gradle for the instrumented dependencies of that project, and Gradle
instruments the external ones before those two files are produced. A clean build
of an app with a library module which has an external dependency failed in
`mergeExtDex<Variant>` with a `FileNotFoundException` from a transformer's
`onPreTransform`, or left the R fields in place without saying so. With AGP 9
every module depends on kotlin-stdlib, so every multi-module app was affected.

Nothing can be ordered before that step. When `booster.transform.mode` is unset
or `auto`, an application or dynamic feature variant with project dependencies
is now transformed in `scoped-artifacts` mode, and the build says so. Library
variants and applications without project dependencies are still instrumented.

`-Pbooster.transform.mode=instrumentation` still forces instrumentation. It is
safe when no transformer reads `TransformContext.artifacts`. If one reads an
artifact which is not produced yet, the build now fails with
`Artifact ... is not produced yet` and the property to set, instead of a missing
file. Stale artifacts in incremental builds can't be detected.
