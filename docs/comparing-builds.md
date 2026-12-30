# Measuring the effect of a Booster module

Start with one question. For example, does resource ID inlining change the size of the APK you ship? Enable only the R inline transformer and keep the source commit, dependencies, build tools, variant, signing key and shrinker settings fixed.

## Build the same variant twice

For an app using the buildscript classpath, replace the line that applies Booster in `app/build.gradle` with this temporary switch. Leave the classpath dependencies in place and apply the Android plugin first.

```groovy
if (!providers.gradleProperty('withoutBooster').isPresent()) {
    apply plugin: 'com.didiglobal.booster'
}
```

Run the following in a POSIX shell from the Android project root. This example uses a single debug APK. Switch both commands and paths to your release variant for a shipping-size comparison. For splits, compare the same ABI, density and language in both builds.

```sh
set -eu
out=$(mktemp -d)
apk=app/build/outputs/apk/debug/app-debug.apk

./gradlew :app:clean :app:assembleDebug --no-build-cache -PwithoutBooster
cp "$apk" "$out/before.apk"

./gradlew :app:clean :app:assembleDebug --no-build-cache
cp "$apk" "$out/after.apk"
cat app/build/reports/booster-transform-r-inline/debug/report.txt

before=$(wc -c < "$out/before.apk")
after=$(wc -c < "$out/after.apk")
printf 'APK bytes before %d, after %d, change %+d\n' "$before" "$after" "$((after - before))"
printf 'Artifacts in %s\n' "$out"
```

Check that the report lists a field used by your code. Open both artifacts in Android Studio's APK Analyzer to compare DEX and resources separately. Repeat the baseline build to check for unrelated variation. APK signing, compression and alignment can hide small differences. A change of zero is a valid result.

## Measure runtime effects separately

For thread or stability changes, repeat the same workload on the same device and OS. Record startup latency, slow frames and peak thread count across several runs. Compare medians and tail latencies. For crash and ANR rates, use comparable rollout cohorts over the same time window. Record affected users and total active users in each cohort, and break results down by device and Android version. A transform report only confirms that code was changed.
