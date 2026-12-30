# Resource ID inlining

This standalone Android app uses the published Booster plugin and the R inline transformer. It uses the repository's Gradle wrapper and has its own settings file.

## Build and check the result

Use JDK 17 and install Android SDK Platform 34 and Build Tools 34.0.0. Set `ANDROID_HOME` or put `sdk.dir` in `samples/r-inline/local.properties`. Run these commands from the repository root.

```sh
./gradlew -p samples/r-inline :app:assembleDebug
grep 'R$string.greeting' samples/r-inline/app/build/reports/booster-transform-r-inline/debug/report.txt
```

[MainActivity](app/src/main/java/com/example/booster/MainActivity.java) calls `setText(R.string.greeting)`. Look for a line mapping `R$string.greeting` to an integer in `MainActivity.onCreate`. This shows that Booster replaced the field lookup in the compiled class. The resource ID depends on the build.

To try the app on a connected device or emulator, run `./gradlew -p samples/r-inline :app:installDebug` and open **Booster sample**. The screen should show **Hello from Booster!**.
