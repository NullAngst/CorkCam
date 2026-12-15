# Maintenance

A check every couple of months. It takes about an hour, most of it on the phone.

## 1. Dependencies

1. Open the Dependabot pull requests. Merge the ones whose checks pass.
2. If a Gradle plugin or Kotlin update fails the build, read the error annotations on the checks run, fix, and merge.
3. Check `gradle/wrapper/gradle-wrapper.properties` against the latest Gradle release that the current Android Gradle Plugin supports, since Dependabot doesn't bump the wrapper.

## 2. Android and Camera2

1. Read the Android release notes for the newest version. Look for changes to Camera2, `DngCreator`, stream use cases (cropped RAW), foreground services and the Storage Access Framework.
2. If a new Android version is out, raise `compileSdk` and `targetSdk` in `app/build.gradle.kts`, build, and fix what breaks.

## 3. Darktable

1. Check the latest Darktable release notes for parameter version bumps in: exposure, rgb levels, LUT 3D, sigmoid, color balance rgb, color equalizer, rgb curve, vignetting, grain.
2. For any bump, add the new layout in `app/src/main/java/.../core/styles/decoders/`, register it in `ModuleOrder.kt`, and add a test with a style saved from the new Darktable.
3. Re-export the Kodak Gold 200 styles from the current Darktable into a scratch folder and confirm CorkCam reads them with nothing skipped (Settings shows skipped modules).

## 4. On the phone

1. Turn on Debug in Settings.
2. Shoot in each mode: Full, No lens, Film only, Grain only. Shoot once with stack mode on. Shoot with each phone camera in No lens mode.
3. Open a frame in edit mode, change a few Basic and Advanced settings, export PNG and JPG.
4. Download the debug log. Check:
   - which RAW mode was used (`path=`) and that `cropped_raw` or `max_res` didn't fall back,
   - develop and export times,
   - any `ERROR` lines.
5. Open the exports on a computer and in Darktable: check the PNG and JPG metadata and that a style saved from CorkCam imports cleanly.

## 5. Release

If anything changed, add an entry to `changes.md` and follow "Making a release" in the README. Releases bump the minor version (1.5.0 to 1.6.0); after x.9.0 comes the next major.
