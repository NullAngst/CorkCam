# Maintenance

How to check CorkCam every couple of months. It takes about an hour, most of it on the phone.

Last checked: not yet

## What can go stale

* Gradle, Kotlin, AndroidX and Compose versions in `gradle/libs.versions.toml`. If they drift apart, every build fails.
* `compileSdk` and `targetSdk` in `app/build.gradle.kts`. New AndroidX releases refuse to build against an old SDK.
* Android's camera behavior: cropped RAW, full-resolution RAW and `DngCreator`. An Android update can change which RAW mode works.
* Darktable's module versions in `app/src/main/java/io/github/nullangst/corkcam/core/styles/ModuleOrder.kt`. When Darktable raises one, CorkCam skips that module in every new style.
* The portrait lock in `app/src/main/AndroidManifest.xml`. Foldables and tablets only respect it because of the property next to it, which is for target SDK 36. If a newer target SDK ignores the property, the window turns along with the controls there and the camera screen ends up sideways.
* The screenshots in `docs/screenshots`. They show the old camera screen until someone runs the **Update screenshots** workflow.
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
10. Turn the phone sideways both ways. The controls should turn upright and move to the sides each time, and the picture should never freeze or go black for more than a moment.
11. Take a photo upright and one each way sideways. All three should be the right way up in the gallery.
12. Open the film list. Every film should show what the camera sees, and the pictures should follow when you move the phone.
13. Take a photo with each film. The viewfinder should change to the film's colors, and the photo should match it. The gallery button should show a negative first and the photo after it.
14. Take a photo with each lens, and one with each phone camera in Camera + film mode. The 135mm should use the telephoto, which is the `physical=` number in the debug log.
15. Turn the wheel to a few speeds, then to M, and set an ISO with the ISO button. The picture should get darker and brighter with both in Manual.
16. Tap Focus and drag the focusing ring. The picture should go in and out of focus.
17. Shoot in all four modes, and once with stacking on. Every frame should finish developing.
18. Shoot in Auto outdoors and in a normally lit room. The viewfinder shouldn't say "Too dark" in either.
19. Shoot in Auto in a dark room. The viewfinder should say Stack and a number.
20. Open a frame in edit mode, change the film, a few Basic and Advanced settings and the crop, and export PNG and JPG. Both should match the editor and have their metadata.
21. Swipe through the viewer and share a frame to another app. The other app should get the JPG.
22. Force-stop CorkCam during a batch export. The export should carry on at the next launch.
23. Download the debug log. `path=` should show the same RAW modes as last time, develop and export times should be about the same, and there should be no `ERROR` lines.
24. Open a 50mm DNG in Darktable next to CorkCam's export of it. The detail should look alike, since both use RCD.
25. Change the "Last checked" date at the top.

## If something is wrong

* `checkDebugAarMetadata` fails with "requires ... to compile against version X or later": raise `compileSdk` in `app/build.gradle.kts` to X. A version like 37.1 is written as `release(37) { minorApiLevel = 1 }`.
* A Gradle or Kotlin update fails the build: read the error annotations on the checks run, and fix it in the same pull request.
* A style's info says a module is "newer than the supported" version: add the new layout in `core/styles/decoders/`, keep the old one, list both versions in `ModuleOrder.kt`, and add a test for it in `DarktableVersionsTest.kt`.
* A style's info says "no film profile has a film LUT baked from this stock": bake one, as described in the README under Adding a film stock.
* Portra 400 or CineStill 800T look flat and plain: the debug log has a line about the film LUT that says why. `bash tools/bake_film_luts.sh` makes the bundled ones again.
* The log says a RAW path "doesn't work here" when it used to: turn **Settings > Experimental: 50 MP RAW for tight lenses** off and on, which makes CorkCam try them all again.
* The checks fail with "Failed to fetch maven artifact" and a 429: Maven Central is busy. Run the failed job again in half an hour.
* A test in `FinderScreenTest` fails with "text that doesn't fit": the message has the text, the room it needs and the room it has. Make more room in `ui/finder/FinderLayout.kt`, or shorten the text.
* The camera screen looks wrong but the checks pass: download **reports** from the checks run, and open the pictures in `finder`. They're the real screen, drawn without a phone.

## When you change something

1. If you changed a film in `tools/make_film_styles.py`, run `python3 tools/make_film_styles.py`. If you changed a spec in `tools/film_luts`, run `bash tools/bake_film_luts.sh`.
2. If you changed how the camera screen looks, run the **Update screenshots** workflow on your branch. A new bundled film shows its cartridge in the film list's screenshot until it has a picture in `app/src/test/resources/readme`.
3. Open a pull request. The checks should pass.
4. Add an entry to `CHANGELOG.md`. For a release, follow "Making a release" in the README. Releases bump the minor version (1.5.0 to 1.6.0), and after x.9.0 comes the next major.
