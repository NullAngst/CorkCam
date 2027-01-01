# Maintenance

How to check CorkCam every couple of months. It takes about an hour, most of it on the phone.

Last checked: not yet

## What can go stale

* Gradle, Kotlin, AndroidX and Compose versions in `gradle/libs.versions.toml`. If they drift apart, every build fails.
* `compileSdk` and `targetSdk` in `app/build.gradle.kts`. New AndroidX releases refuse to build against an old SDK.
* Android's camera behavior: cropped RAW, full-resolution RAW and `DngCreator`. An Android update can change which RAW mode works.
* Darktable's module versions in `app/src/main/java/io/github/nullangst/corkcam/core/styles/ModuleOrder.kt`. When Darktable raises one, CorkCam skips that module in every new style.
* The film LUTs in `app/src/main/assets/luts`. They keep working, but spektrafilm's film models get better over time.

## Every couple of months

### Dependencies

1. Merge the Dependabot pull requests whose checks pass. AGP, Kotlin and the Gradle wrapper come in one grouped pull request. Merge it whole or not at all, since a new wrapper with an old AGP (or the reverse) breaks every build.
2. Look at the newest run of the **Checks** workflow on `main`. It should be green.

### Android

3. Read the release notes of the newest Android version for changes to Camera2, `DngCreator`, stream use cases (cropped RAW), foreground services and the Storage Access Framework. Nothing CorkCam uses should be removed or restricted.
4. If there's a new Android version, raise `compileSdk` and `targetSdk` in a pull request. The checks should pass.

### Darktable

5. Read the notes of the newest Darktable release for new parameter versions of exposure, rgb levels, LUT 3D, sigmoid, color balance rgb, color equalizer, rgb curve, vignetting and grain. The number is in `DT_MODULE_INTROSPECTION` near the top of `src/iop/<module>.c`. Each one should be in `ModuleOrder.kt`.
6. Import the Kodak Gold 200 styles into the newest Darktable, export them again, put those in the profile folder, and look at them in Settings. They should be listed with nothing skipped.
7. Save a look in CorkCam with **Save as style**. It should show up in the film list. Import it in Darktable too, where it should apply without a message about a module's version.
8. Apply the bundled Portra 400 style in Darktable. The spektrafilm module should turn on with Portra 400 chosen, and the photo should look close to CorkCam's.

### On the phone

9. Turn on Debug in Settings.
10. Take a photo with each film. The viewfinder should change to the film's colors, and the photo should match it.
11. Take a photo with each lens, and one with each phone camera in Camera + film mode. The 135mm should use the telephoto, which is the `physical=` number in the debug log.
12. Shoot in all four modes, and once with stacking on. Every frame should finish developing.
13. Shoot in Auto outdoors and in a normally lit room. The viewfinder shouldn't say UNDER in either.
14. Shoot in Auto in a dark room. The viewfinder should say STACK.
15. Open a frame in edit mode, change the film, a few Basic and Advanced settings and the crop, and export PNG and JPG. Both should match the editor and have their metadata.
16. Swipe through the viewer and share a frame to another app. The other app should get the JPG.
17. Force-stop CorkCam during a batch export. The export should carry on at the next launch.
18. Download the debug log. `path=` should show the same RAW modes as last time, develop and export times should be about the same, and there should be no `ERROR` lines.
19. Open a 50mm DNG in Darktable next to CorkCam's export of it. The detail should look alike, since both use RCD.
20. Change the "Last checked" date at the top.

## If something is wrong

* `checkDebugAarMetadata` fails with "requires ... to compile against version X or later": raise `compileSdk` in `app/build.gradle.kts` to X. A version like 37.1 is written as `release(37) { minorApiLevel = 1 }`.
* A Gradle or Kotlin update fails the build: read the error annotations on the checks run, and fix it in the same pull request.
* A style's info says a module is "newer than the supported" version: add the new layout in `core/styles/decoders/`, keep the old one, list both versions in `ModuleOrder.kt`, and add a test for it in `DarktableVersionsTest.kt`.
* A style's info says "no film profile has a film LUT baked from this stock": bake one, as described in the README under Adding a film stock.
* Portra 400 or CineStill 800T look flat and plain: the debug log has a line about the film LUT that says why. `bash tools/bake_film_luts.sh` makes the bundled ones again.
* The log says a RAW path "doesn't work here" when it used to: turn **Settings > Experimental: 50 MP RAW for tight lenses** off and on, which makes CorkCam try them all again.

## When you change something

1. If you changed a film in `tools/make_film_styles.py`, run `python3 tools/make_film_styles.py`. If you changed a spec in `tools/film_luts`, run `bash tools/bake_film_luts.sh`.
2. Open a pull request. The checks should pass.
3. Add an entry to `CHANGELOG.md`. For a release, follow "Making a release" in the README. Releases bump the minor version (1.5.0 to 1.6.0), and after x.9.0 comes the next major.
