# Maintenance

A check every couple of months. It takes about an hour, most of it on the phone.

Last checked: not yet

## 1. Dependencies

1. Open the Dependabot pull requests. Merge the ones whose checks pass.
2. If a Gradle plugin or Kotlin update fails the build, read the error annotations on the checks run, fix, and merge.
3. AGP, Kotlin and the Gradle wrapper come in one grouped pull request. Merge it whole or not at all: a new wrapper with an old AGP (or the reverse) breaks every build.
4. If an AndroidX or Compose update fails `checkDebugAarMetadata` with "requires ... to compile against version X or later", raise `compileSdk` in `app/build.gradle.kts` to X. A version like 37.1 is written as `release(37) { minorApiLevel = 1 }`. A passing check run means it worked.

## 2. Android and Camera2

1. Read the Android release notes for the newest version. Look for changes to Camera2, `DngCreator`, stream use cases (cropped RAW), foreground services and the Storage Access Framework.
2. If a new Android version is out, raise `compileSdk` and `targetSdk` in `app/build.gradle.kts`, build, and fix what breaks.

## 3. Darktable

1. Check the latest Darktable release notes for parameter version bumps in: exposure, rgb levels, LUT 3D, sigmoid, color balance rgb, color equalizer, rgb curve, vignetting, grain.
2. For any bump, add the new layout in `app/src/main/java/.../core/styles/decoders/`, register it in `ModuleOrder.kt`, and add a test with a style saved from the new Darktable.
3. Re-export the Kodak Gold 200 styles from the current Darktable into a scratch folder and confirm CorkCam reads them with nothing skipped (Settings shows skipped modules).

## 4. On the phone

1. Turn on Debug in Settings.
2. Shoot in each mode: Camera + lens + film, Camera + film, Film, Grain. Shoot once with stack mode on, and once in a dark room in Auto to check it stacks on its own. Shoot with each phone camera in Camera + film mode.
3. Open a frame in edit mode, change a few Basic and Advanced settings, export PNG and JPG.
4. Download the debug log. Check:
   - which RAW mode was used (`path=`), whether `cropped_raw` or `max_res` fell back (`doesn't work here` lines), and the `format=` of full-resolution sessions,
   - develop and export times,
   - any `ERROR` lines.
5. Open the exports on a computer and in Darktable: check the PNG and JPG metadata and that a style saved from CorkCam imports cleanly.
6. Open a 50mm DNG in Darktable and compare its detail with CorkCam's export of the same frame; RCD in both should look alike.
7. Swipe through the viewer, share one frame to another app, and force-stop the app during a batch export to check it resumes on the next launch.

## 5. Release

If anything changed, add an entry to `CHANGELOG.md` ([Better Changelogs](https://github.com/NullAngst/Better_Changelogs) format), follow "Making a release" in the README, and change the "Last checked" date at the top. Releases bump the minor version (1.5.0 to 1.6.0); after x.9.0 comes the next major.
