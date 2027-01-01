# Changelog

Format: [Better Changelogs](https://github.com/NullAngst/Better_Changelogs)

## 2027.01.01 - README screenshots

* Added the icon and screenshots of the camera screen to the top of the README.
* Added the Update screenshots workflow, which draws them again from the real camera screen and commits them.
* Fixed the checks failing when Maven Central is busy. What the camera screen's tests download is kept between runs now.

Why: The README described the new camera screen without showing it.

## 2027.01.01 - v0.9.0 - New camera screen, sideways layout, live film list - Release [here](https://github.com/NullAngst/CorkCam/releases/tag/v0.9.0)

* BREAKING: Aperture priority is gone from Film and Grain modes. The phone's aperture can't change, so all it did there was pick a shutter speed. Set the speed on the wheel instead. Camera bodies that have aperture priority keep it.
* Added a layout for holding the phone sideways. The controls turn and move to your hands, and the camera keeps running while they do.
* Added live pictures to the film list, so you see what you're pointing at on every film before you pick one.
* Added lines in the viewfinder that show how much each longer lens would take in while the lens list is open.
* Added a warning in the viewfinder when a shot is too dark or too bright for the lens. It replaces UNDER and OVER.
* Added `color` to film profiles, for the label on a film's cartridge.
* Changed the whole camera screen to work like an SLR: an f-stop scale with a needle, a wheel for the shutter speed, and a film cartridge and a lens as buttons.
* Changed Auto, shutter priority and Manual to be on the wheel. A is Auto, a number sets the speed, and M is Manual.
* Changed the button next to the self-timer to fit the mode: Backlight with the AE-1, ISO in Manual, and EV in Film and Grain modes.
* Changed the viewfinder to only show what's in the frame. The part that gets cut off used to be dimmed.
* Changed the gallery button to a piece of film with your last frame on it. It shows a negative while the photo develops.
* Changed the other look options (mode, grain, camera body, phone camera) to open from Mode at the end of the film and lens lists.
* Changed a photo's orientation to follow the camera screen. A phone held near 45 degrees no longer jumps between the two.
* Removed the "Keep the camera screen dark" setting. The camera screen is always black now.
* Removed the "Frame lines" setting, since the viewfinder is the frame.
* Fixed the histogram only measuring the bottom left corner of the picture.
* Fixed the level line leaning with the phone instead of staying level, and never reading level when the phone was sideways.
* Fixed the app turning sideways on unfolded foldables and tablets with Android 16. The camera screen is meant to stay put.

Why: The old camera screen was rows of text on top of the picture, and it only worked upright.

## 2027.01.01 - v0.8.0 - New films and lenses, exposure and Darktable fixes - Release [here](https://github.com/NullAngst/CorkCam/releases/tag/v0.8.0)

* Added Kodak Portra 400 and CineStill 800T. Their color comes from spektrafilm, which simulates film from the manufacturers' datasheets.
* Added Kodak Tri-X 400 and Kodak T-Max P3200, the first black and white films.
* Added the Canon New FD 28mm f/2.8, FD 50mm f/1.4 S.S.C. and New FD 135mm f/2.8.
* Added film profiles (`*.film.json`), which hold a stock's ISO, halation and film LUT. A stock without one gets its ISO from the number in its name.
* Added `glow` and `tint` to lens profiles.
* Added support for styles from Darktable 5.8.
* Changed the viewfinder to show the loaded film's own colors. It showed a rough Gold 200 for every film before.
* Changed Auto to pick the shutter speed the film camera would use, with the phone's ISO as low as that speed allows. The film's grain no longer has as much sensor noise under it.
* Changed the viewfinder readout to the film camera's shutter speed, ISO and f-stop when a camera or lens is on.
* Changed automatic stacking to start by the phone's own ISO, whichever film is loaded.
* Changed Save as style to also save a film profile, so the new look keeps its ISO, halation and film LUT.
* Changed the recipe format. Older frames open fine, but v0.7.0 and older can't read frames shot or edited with this version.
* Changed thumbnails to develop again once after the update.
* Fixed every film being metered at ISO 200, whatever its speed.
* Fixed Auto showing UNDER and developing with the lens wide open in normal indoor and evening light.
* Fixed Auto photos coming out 0.3 EV darker than metered. Auto underexposes that much to protect highlights, and developing now lifts it back. Frames you already took keep their brightness.
* Fixed the grain not following a change of film in edit mode.
* Fixed the exposure, rgb levels and LUT 3D modules never loading from a Darktable 5.6 style.
* Fixed modules with one of Darktable 5.8's new flexi masks being applied to the whole photo. They're skipped like any other mask.
* Fixed Save as style and the copy button in Settings making files that end in `.dtstyle.xml`, which CorkCam doesn't list. If your profile folder has any, rename them to end in `.dtstyle`.
* Fixed Darktable dropping the levels from a style saved in CorkCam.
* Fixed a style's own rgb levels being overwritten by the Levels sliders in edit mode when nobody had touched them.
* Fixed lens distortion being a fraction of what the profile says, about a fifth for a 50mm, and the red and blue fringes being swapped. Frames with a lens on look slightly different than before.
* Fixed corner falloff moving along with the crop when you cropped a frame. Cropping now enlarges the grain too, like a bigger print would.
* Fixed halation and flare looking different in the 1:1 view than in the export.
* Fixed square glows around small bright lights.
* Fixed the Before view in edit mode still having the film's tone and halation.
* Fixed a lens missing from the profiles folder being replaced by whichever one came first in the list. It falls back to the 50mm f/1.8 now.

Why: The app treated every film as Gold 200 and every lens as the 50mm f/1.8, so that had to be fixed before there could be more of either.

## 2026.12.23 - v0.7.0 - Code review fixes, build fix - Release [here](https://github.com/NullAngst/CorkCam/releases/tag/v0.7.0)

* Fixed builds failing after the AndroidX and Compose updates: the app now compiles against Android SDK 37.1. It still targets SDK 36.
* Fixed a lens change during a capture being able to reconfigure the camera mid-shot.
* Fixed leaving the camera in the middle of a shot permanently turning off 50 MP or cropped RAW for the phone.
* Fixed a failed 50 MP background save reopening the camera after you had left it.
* Fixed frames leaking when a shot timed out or failed, which could run the camera out of buffers or hand a later shot the old frame.
* Fixed a possible crash on the camera thread when the RAW reader was full.
* Fixed a quick double tap on the shutter starting two captures.
* Fixed leaving the camera screen cancelling the save of a frame that had already been captured.
* Fixed a possible crash when a save finished after you left the app: Android refuses to start the background service from the background, and that is now handled.
* Fixed the develop queue being able to start twice when work arrived from two threads at once.
* Changed folder listing to one query per folder. Refreshing the gallery, taking a shot, exporting and deleting each queried every file separately before, which got slow with a few hundred frames.
* Fixed a failed export leaving a half-written PNG or JPG behind, and leaking GPU memory.
* Changed Display P3 JPG export to tag the image in place instead of copying it.
* Fixed the viewfinder showing STACK on the 50 MP path, which never stacks.
* Changed changes.md to CHANGELOG.md in the Better Changelogs format.

Why: A code review found these, and main stopped building after the December AndroidX and Compose updates.

## 2026.12.16 - v0.6.0 - Background 50 MP saves - Release [here](https://github.com/NullAngst/CorkCam/releases/tag/v0.6.0)

* Changed 50 MP frames to save in the background. The shutter is ready again once the frame is copied out of the camera, instead of after the remosaic and write (about 3 seconds).
* Added a limit of two 50 MP saves waiting at once (about 100 MB each). A shot beyond that waits for a slot.
* Added a "Saving" state: a saving frame shows in the gallery and the progress bar right away. The viewer holds off developing, editing, exporting or sharing it until the save is done, and gallery export and delete skip it.
* Fixed a failed background save leaving its DNG behind. The camera now falls back from 50 MP and says the shot was lost.
* Fixed new frames developing their first thumbnail with default settings before their recipe was read.

Why: The 50 MP remosaic and write blocked the shutter for about 3 seconds per shot.

## 2026.12.16 - Sensor log fix

* Fixed 50 MP shots logging zero gyro and accelerometer readings in the debug log. Motion is now logged before the DNG is written.

Why: The sensor buffer had moved past the shot by the time the 50 MP write finished.

## 2026.12.16 - v0.5.0 - Quad-Bayer remosaic - Release [here](https://github.com/NullAngst/CorkCam/releases/tag/v0.5.0)

* Fixed purple 50 MP photos. The Pixel 11 Pro XL's 50 MP RAW is quad-Bayer (each 2x2 block one color), so CorkCam now detects quad-Bayer data and remosaics it into the sensor's Bayer layout before writing the DNG, which Darktable needs too.
* Changed 50 MP frames to gain luminance detail over the binned 12 MP crop (about 2 dB in tests on real photos). Color detail stays about the same, and noise per pixel is higher, since binning averages four pixels.

Why: The full-resolution layout detection in v0.4.0 showed every color site reading the same, which only quad-Bayer data does.

## 2026.12.16 - v0.4.0 - Crash fix, 50 MP levels and layout - Release [here](https://github.com/NullAngst/CorkCam/releases/tag/v0.4.0)

* Fixed a crash when a develop finished before Android had started the background service. The service now stops itself once the queue is idle.
* Fixed a DNG whose write failed being left empty in RAW. Empty DNGs are now skipped and cleaned up.
* Fixed 50 MP DNGs carrying the binned mode's black and white levels (12-bit, black 256) instead of their own (10-bit, black 64).
* Added detection of the full-resolution color filter layout from the frame itself, remembered per Android build.

Why: A crash report and debug log from the Pixel 11 Pro XL. A failed 50 MP write left an empty DNG, its thumbnail failed instantly, and the queue stopped the service before it had started.

## 2026.12.16 - v0.3.0 - 50 MP DNG writing, top bar fix - Release [here](https://github.com/NullAngst/CorkCam/releases/tag/v0.3.0)

* Fixed 50 MP DNGs failing to write. DngCreator refuses frames bigger than the sensor size the phone officially reports, so it now writes the metadata around a blank 12 MP frame and the app rebuilds the DNG with the 50 MP samples.
* Fixed the camera screen's top bar pushing the flash, timer and settings buttons off screen. The look chip shortens its label instead.

Why: The Pixel 11 Pro XL delivered 50 MP frames, but DngCreator rejected them.

## 2026.12.16 - v0.2.0 - UX overhaul, image quality, experimental 50 MP RAW - Release [here](https://github.com/NullAngst/CorkCam/releases/tag/v0.2.0)

* Added a new app icon: a film strip bent into a ring around an aperture iris, with a one-color version for themed icons.
* Changed the mode names to say what's on (Camera + lens + film, Camera + film, Film, Grain), with a line explaining each in the look picker.
* Changed Auto to allow a slower shutter on lenses with optical stabilization (two stops, never slower than 1/15 s).
* Added automatic stacking in Auto when a dark scene pushes ISO 1.5 stops past box speed. The viewfinder shows STACK and the frame count, and Settings can turn it off.
* Changed full-size develops to RCD demosaicing, replacing Malvar-He-Cutler: fewer zipper and maze artifacts on fine detail.
* Changed the raw develop steps to run only on the part of the sensor the frame can reach, plus a margin.
* Added a full-screen viewer: swipe, pinch and double-tap zoom, capture details, Edit, Export, Share and Delete.
* Added Share, which sends the JPG or PNG export, exporting first when there isn't one.
* Added crash reports, saved even with debug off and offered on the next launch.
* Changed queued exports to be saved and resumed after the app is killed. An export that kills the app twice is dropped.
* Added experimental 50 MP RAW for tight lenses on the main camera, including phones that only list it as RAW10.
* Added memory of RAW paths that fail, per Android build, so they're skipped automatically.
* Fixed system back in the editor dropping edits. It saves, like the on-screen back arrow.
* Changed the app to use a large heap for 50 MP frames, and stopped copying DNG samples that have no border.

Why: The Pixel 11 Pro XL test shots ran at ISO 1000 to 1400 indoors because Auto ignored stabilization, and 50mm frames were 2.6 MP because the phone ignores cropped RAW.

## 2026.12.16 - UX overhaul, bug fixes

* Added new shots to the gallery right away, with a spinner until they develop.
* Added a progress bar in the gallery, a ring and count on the camera screen's gallery button, and progress in the notification.
* Added delete in the gallery and the editor, with a choice to also delete the frame's PNG and JPG exports.
* Added tap to reset and long-press to type an exact value on slider values.
* Fixed a faint ring in photos taken with the lens layer on: corner softness switched on at a set radius instead of growing from the center.
* Fixed two shots in the same second overwriting each other's export. Exports are now named after the frame.
* Fixed the app claiming a sensor crop when a phone lists cropped RAW but returns the full view. It now says so and shows the low-resolution warning.
* Fixed leaving the editor without changes re-developing the thumbnail.
* Fixed thumbnails being queued twice when the folder was rescanned mid-develop.

Why: Testing on a Pixel 11 Pro XL and a Pixel 10a. There was no sign a shot was processing, and the ring sat exactly where the softness blur switched on.

## 2026.12.15 - v0.1.0 - Build tooling update - Release [here](https://github.com/NullAngst/CorkCam/releases/tag/v0.1.0)

* Changed the Android Gradle Plugin from 8.12.0 to 9.5.3, to match the Gradle 9.9.4 wrapper.
* Removed the separate Kotlin Android plugin, since AGP 9 has Kotlin built in.
* Changed org.json (tests only) from 20240303 to 20260814.
* Changed Dependabot to group AGP, Kotlin and the Gradle wrapper into one pull request.

Why: The Gradle 9.9.4 wrapper removed an internal API that AGP 8.12 used, which broke every build until AGP moved to 9.x.

## 2026.12.15 - First build

* Added RAW capture through Camera2 on the logical rear camera, with DNGs written by DngCreator using the active physical camera's characteristics.
* Added RAW paths for tight lens crops: cropped RAW, then full-resolution RAW, then a binned crop with a warning.
* Added exposure modes: Auto (default), shutter priority, aperture priority and manual, with AE-1 body emulation.
* Added an optional multi-frame stack for low light.
* Added emulation layers (body, lens, film color, grain) and the four presets.
* Added a Darktable style reader and writer for exposure, rgb levels, LUT 3D, sigmoid, color balance rgb, color equalizer, rgb curve, vignetting and grain (Darktable 5.6 parameter versions).
* Added grain that blends with each frame's exposure offset, including pushes above box speed.
* Added the GPU develop pipeline: lens shading, demosaic, highlight reconstruction, DNG color, lens correction, lens emulation, film color, halation, sigmoid, LUT, vignette and grain.
* Added LUT support for .cube, .3dl and HaldCLUT .png from a picked folder.
* Added body and lens profiles from a picked folder.
* Added the gallery with background developing, import, delete, recipe copy and paste, and before and after.
* Added edit mode with Basic and Advanced panels, undo and redo, 1:1 view and save as style.
* Added PNG (8 or 16-bit) and JPG export into PNG-Export and JPG-Export, with EXIF and XMP.
* Added Light, Dark and OLED black themes.
* Added a debug menu that logs everything and downloads the log to Downloads.
* Added GitHub Actions checks on pull requests and a hand-run release workflow with build provenance.

Why: The first one-shot build from the build spec.
