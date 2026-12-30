# booster-transform-r-inline

This module is used for resource index inline, such as fields in `R$id`, `R$layout`, `R$string`, etc.

When `android.nonTransitiveRClass` is enabled (the default since AGP 8), each module keeps its own `R.styleable` arrays and attribute indices. Other resource IDs are still inlined. With `android.nonTransitiveRClass=false`, references to library styleable arrays use the application's `R.styleable`.

## Properties

The following table shows the properties that transformer supports:

| Property                         | Description                                                  | Example                            |
| -------------------------------- | ------------------------------------------------------------ | ---------------------------------- |
| `booster.transform.r.inline.ignores` | comma separated wildcard patterns to ignore                  | android/\*,androidx/\*             |

Quote the wildcard patterns on the command line so shells such as zsh pass them to Gradle without expanding them.

```bash
./gradlew assembleDebug -Pbooster.transform.r.inline.ignores='android/*,androidx/*'
```

In `gradle.properties`, leave the value unquoted.

```properties
booster.transform.r.inline.ignores=android/*,androidx/*
```

