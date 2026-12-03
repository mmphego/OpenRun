# Native planning renders

`NativePlanningTest` runs the actual Android View code through Robolectric 4.17 Native Graphics, API 35. These are host-side native renders and interaction checks, **not emulator or S23 screenshots**. No HTML recreation is used.

First build the app with JDK 21 and the standalone builder, then resolve these host test dependencies with Gradle 8.11.1: `org.robolectric:robolectric:4.17`, `junit:junit:4.13.2` and `org.robolectric:android-all:15-robolectric-12650502`. Extract `classes.jar` from transitive AndroidX AARs. Compile the test against those jars, `build/standalone/classes` and `build/runtime-deps/*.jar`.

Put `com/android/tools/test_config.properties` on the test classpath with absolute `android_merged_manifest`, `android_merged_resources`, `android_merged_assets`, `android_resource_apk` paths pointing at the standalone manifest/resources.apk and app/src/main resources/assets. Set `android_custom_package=app.rwun`.

Run JUnitCore `app.rwun.NativePlanningTest` with `-Drwun.evidence=/absolute/output/path` and `-Drobolectric.dependency.repo.url=https://repo.maven.apache.org/maven2`. An initial run downloads instrumented Android framework/native graphics dependencies. Use a trusted HTTPS proxy if your environment requires one. Do not disable certificate checks.

Physical acceptance remains in `../s23/CHECKLIST.md`.

`ProgressUiTest` covers chronological monthly history, readable source names, month filtering,
detail/back navigation across recreation, saved-route previews and large-font layouts.
Its images use synthetic activity fixtures, not personal routes or health records.

Automated reproduction after the standalone APK build:

```sh
JAVA_HOME=/path/to/jdk21 python3 tests/native/run.py
```

The runner uses the retained Gradle wrapper for host-only test dependencies. `RWUN_NATIVE_QA_LIB` can reuse an already-resolved dependency folder; `RWUN_NATIVE_QA_OUTPUT` selects the output folder. It does not install an APK or operate a device.


## GPS recorder regression (1.4.2)

The runner now also executes `GpsRecordingTest` against the actual Android service. Its ten methods cover delayed and fresh 2 km sequences, provider timestamp boundaries, duplicate callbacks, pause/resume, accuracy/jump/gap protection, a visible zero-distance warning and a known-distance walk save. These are controlled Android-framework host tests, not a physical GPS measurement or a Samsung background-delivery test.

`VoiceCoachTest` covers actual native coaching screens, missing-data states, settings,
reviewed stage changes/undo, pain holds, large fonts, saved-run reflection, indoor
step continuity and controlled audio interruptions. Synthetic host renders do not
validate physical TTS, Bluetooth/music/call routing, GPS or Samsung background behaviour.

## Plan-change history

`PlanChangesUiTest` exercises the actual Plan/Coach entry points, honest empty state,
history/recreation, cancel/confirm undo, a hold arriving while undo is open, backup restore
and preference listener observations of the atomic commit. It emits synthetic-data renders
for empty/history/1.6x-font states under `app/build/reports/native-qa` in Gradle.
These are Robolectric host renders, not installation, launch or S23 evidence.

## API-key AI Coach

`AiCoachUiTest` covers empty setup, consent gating, recreation, large-font rendering and notification opt-out using synthetic data. It does not submit API keys or call providers.

## Home navigation and compact entry actions

`HomeNavigationUiTest` checks all five navigation icons without a plan, direct Home navigation from setup and other tabs, recreation, default-font action fit at 360 × 780, fixed navigation with scrollable 1.6× text at 320 × 640, and the compact existing-plan hub. Renders include synthetic system insets. These are host checks; Samsung and physical-device acceptance remain separate.

## Planned workout journeys

The reminder, shorter-run and weekly recap fixtures live in
`ReminderSetupUiTest`, `GpsRecordingTest` and `NativePlanningTest`. Run the native
interaction tests from the repository root with JDK 21 and Android SDK 36.

```sh
./gradlew :app:testDebugUnitTest --tests app.rwun.ReminderSetupUiTest --tests app.rwun.GpsRecordingTest --tests app.rwun.NativePlanningTest
```

The shorter alternative reuses the native WorkoutFactory timed steps,
WorkoutEngine and TrackingService. These are the integration points for the
native portion of #53. A saved alternative uses the original session key and a
distinct workout type. Cancel or discard leaves the session pending. Deleting
the activity reopens the session, and undo restores its attribution. Time-only
shorter activities retain an unknown distance.

The weekly recap counts each workout in its original Monday–Sunday local week.
A move shows the effective date while keeping that denominator. Recorded time
and distance come from saved or explicitly matched activities. Dismiss hides
that occurrence’s check-in and keeps the workout unresolved. The weekly
check-in is entirely in-app.

CI runs the reminder journey on its disposable API 35 upgrade emulator before
seeding upgrade fixtures. To run it locally, start **a fresh disposable API 35
AVD** and replace the serial below with that emulator’s serial. The fixture
writes a synthetic plan and reminder preferences.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb -s emulator-5554 install app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5554 install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5554 shell svc wifi disable
adb -s emulator-5554 shell svc data disable
adb -s emulator-5554 shell pm grant app.rwun android.permission.POST_NOTIFICATIONS
adb -s emulator-5554 shell am instrument -w -e upgradePhase reminder app.rwun.test/app.rwun.SmokeInstrumentation
```

Require the explicit result `upgradeCheck=passed`. The test supplies the due
time, posts via Android's notification manager and sends the posted content
PendingIntent. Physical acceptance still requires scheduled lock-screen delivery,
channel sound and privacy, locked-screen offline TTS transitions, real GPS
distance and an in-place update on the S23.
