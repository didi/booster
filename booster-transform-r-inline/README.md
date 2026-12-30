# booster-transform-r-inline

This module is used for resource index inline, such as fields in `R$id`, `R$layout`, `R$string`, etc.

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

