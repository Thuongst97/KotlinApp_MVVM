# 06. Building and running Compose UI tests

Run these commands from the **project root** (where `gradlew` is). Examples use serial `emulator-5554`. Replace it with the real serial.

## 1. Check the environment (read only, install nothing)

```bash
java -version
```

```bash
echo "$ANDROID_HOME"; cat local.properties 2>/dev/null
```

```bash
adb devices -l
```

| Missing | Tell the user |
|---|---|
| JDK (17+ required) | "JDK 17 or newer is needed to run Gradle" |
| Android SDK | "The Android SDK is needed; point `ANDROID_HOME` or `sdk.dir` in `local.properties` at it" |
| `adb` / no device | Building still works, but the UI tests **cannot run** |

**Do not install anything** without the user's agreement.

## 2. Build

Build the app APK and the test APK:

```bash
./gradlew assembleDebug assembleDebugAndroidTest
```

Outputs:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`

Check no lint errors were added and existing unit tests are still green:

```bash
./gradlew lintDebug testDebugUnitTest
```

Common compile errors:

| Error | Fix |
|---|---|
| `Unresolved reference 'toPixelMap'` (or `getOrNull`, `captureToImage`...) | Missing extension import. See the import table in `05-writing-compose-tests.md` section 5 |
| `'createComposeRule' is deprecated` (warning) | Switch the import to `androidx.compose.ui.test.junit4.v2.createComposeRule` |
| `Unresolved reference 'R'` | Import `<namespace>.R`, e.g. `com.example.climate.R` |
| `Cannot access 'XxxTestTags'` / `private` | Tag constants must be `public` (or `internal`), not `private` |

## 3. Before running on a device

1. **Ask the user** whether you may install the app and run tests. If several devices are connected, ask which serial to use.
2. If the target is AAOS, confirm the version:
   ```bash
   adb -s emulator-5554 shell getprop ro.build.version.sdk
   ```
   ```bash
   adb -s emulator-5554 shell pm list features | grep automotive
   ```
3. The screen must be **on and unlocked**. Compose tests need the Activity in the foreground, and `captureToImage` needs the screen to actually draw.
4. In a car: it must be **parked** if the app does not declare `distractionOptimized`. Otherwise AAOS covers the app and tests cannot find any node.

**Never** root, remount, reboot, force-stop or uninstall other apps, or change system settings (`wm size`, `wm density`, `settings put`...).

## 4. Option 1: run through Gradle

Whole suite:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest
```

One class:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.climate.ux.ClimateUiTest
```

One test:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.climate.ux.ClimateUiTest#buttons_haveFigmaSize
```

Gradle installs both APKs, runs the tests, then **uninstalls** both when done.

Reports:
- HTML: `app/build/reports/androidTests/connected/debug/index.html` (the path may vary slightly by AGP version: look for `index.html` under `app/build/reports/androidTests/`).
- XML (for tooling): `app/build/outputs/androidTest-results/connected/`.

## 5. Option 2: manual install and `am instrument` (AAOS multi-user)

AAOS has **User 0** (the headless system user, no screen) and **User 10+** (drivers). If Gradle installs for one user and runs instrumentation as another, you get errors like `Unable to find instrumentation info`, or tests hang because the Activity opens for a user nobody sees. In that case do it by hand, always with `--user current`:

```bash
./gradlew assembleDebug assembleDebugAndroidTest
```

```bash
adb -s emulator-5554 install -r --user current app/build/outputs/apk/debug/app-debug.apk
```

```bash
adb -s emulator-5554 install -r --user current app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
```

Whole suite:

```bash
adb -s emulator-5554 shell am instrument -w --user current com.example.climate.test/androidx.test.runner.AndroidJUnitRunner
```

Only the UX tests:

```bash
adb -s emulator-5554 shell am instrument -w --user current -e class com.example.climate.ux.ClimateUiTest com.example.climate.test/androidx.test.runner.AndroidJUnitRunner
```

One package:

```bash
adb -s emulator-5554 shell am instrument -w --user current -e package com.example.climate.ux com.example.climate.test/androidx.test.runner.AndroidJUnitRunner
```

- `com.example.climate.test` is the `applicationId` + `.test`. Check it with `adb -s <serial> shell pm list instrumentation`.
- `-w` waits until the run ends. A successful run ends with `OK (N tests)`. A failing one prints `FAILURES!!!` with a stack trace per failing test.
- Add `-r` for raw output that `ux_coverage.py` can read. Save it to a `.txt` file.
- `OK (0 tests)` means the class name matched nothing. It is not a pass.

Clean up after a manual run (uninstall only this app's test package):

```bash
adb -s emulator-5554 uninstall --user current com.example.climate.test
```

## 6. Included script

```bash
<skill-dir>/scripts/run-ux-tests.sh
```
No arguments: build only (app, test APK, lint, unit tests). Does not touch any device.

```bash
<skill-dir>/scripts/run-ux-tests.sh emulator-5554 com.example.climate.ux.ClimateUiTest
```
With a serial: checks the SDK version and automotive feature, installs both APKs with `--user current`, and runs `am instrument -r --user current` for the given class or package. The raw output is saved in `app/build/ux-results/`. **Only run it once the user has agreed** to installing on that serial.

## 7. Reading a failing test

Example output:

```
com.example.climate.ux.ClimateUiTest:
Failure in buttons_haveFigmaSize:
java.lang.AssertionError: Actual height is 64.0.dp, expected at least 76.0.dp
```

Classify it using the table in Phase 7 of `SKILL.md`:
- **Code differs from Figma** (as above): keep the test failing. Report the Figma node, expected/actual value, and the source location (`grep -rn "power_button" app/src/main`).
- **Test is wrong**: fix the test.
- **Environment**: locked screen, wrong user, car moving. Fix the environment and rerun.

Logs when needed:

```bash
adb -s emulator-5554 logcat -s TestRunner UX AndroidRuntime:E
```

## 8. Feed the results into coverage

| How the tests ran | `--results` |
|---|---|
| Gradle on a device | `app/build/outputs/androidTest-results/connected` |
| `run-ux-tests.sh` | `app/build/ux-results` |
| JVM (Robolectric) | `app/build/test-results/testDebugUnitTest` |

```bash
python3 <skill-dir>/scripts/ux_coverage.py report <spec-dir> --tests app/src/androidTest/java --results app/build/ux-results --env "AAOS 14 emulator, 1920x1080, build <id>"
```

Delete or move old result files first. The script warns when results are older than the tests, but it cannot know whether they belong to the current build of the app.

## 9. No device

Build everything:

```bash
./gradlew assembleDebug assembleDebugAndroidTest lintDebug testDebugUnitTest
```

Then state clearly: **"The UI tests build successfully but were NOT run because no device/emulator is available."** Run the coverage report without `--results`, so verified coverage is 0%. Include the commands from section 4 or 5 so the user can run them.

### Optional: run the same tests on the JVM with Robolectric

This gives real results in seconds without a car, and suits CI. It adds a dependency to the project, so **ask the user first**.

```kotlin
android {
    testOptions { unitTests { isIncludeAndroidResources = true } }
}
dependencies {
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
}
```

`app/src/test/resources/robolectric.properties` (native graphics is needed for `captureToImage` and real text measurement):

```properties
sdk=34
graphicsMode=NATIVE
qualifiers=w1280dp-h720dp-land-mdpi
```

Put the tests in `app/src/test/java/...`, or in a source folder shared by both kinds of test. The tests in `examples/climate-demo/tests` were run this way.

What it does **not** prove: the target's system bars and display cutouts, real fonts and rendering, response time, rotary hardware, driving restrictions, multi-user behavior. State the environment with `--env`, and run on the target before release.
