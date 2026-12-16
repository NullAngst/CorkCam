# Changes

2026.12.16 - Backend overhaul

* 50 MP frames save in the background: the shutter is ready again once the frame is copied out of the camera, instead of after the remosaic and write (about 3 seconds)
* Up to two 50 MP saves can wait at once (about 100 MB each); a shot beyond that waits for a slot
* A saving frame shows in the gallery right away and in the progress bar as "Saving"; the viewer holds off developing, editing, exporting or sharing it until the save is done, and gallery export and delete skip it
* If a background save fails, the DNG is deleted, the camera falls back from 50 MP and says the shot was lost
* New frames carry their recipe from the start, so the first thumbnail develops with the right settings instead of defaults
* Queue status updates are atomic now that saves and develops run on different threads

Reasons for changes: the 50 MP remosaic and write blocked the shutter for about 3 seconds per shot.

2026.12.16 - Bug fix

* Debug log: motion around a shot is logged before the DNG is written, so 50 MP shots (a few seconds to write) no longer show zero gyro and accelerometer readings

Reasons for changes: the 50 MP debug log showed "max gyro 0.000" because the sensor buffer had moved past the shot by the time the remosaic finished.

2026.12.16 - Bug fixes

* Fixed a crash when a develop finished before Android had started the background service: the service now stops itself once the queue is idle
* A DNG whose write fails is deleted instead of left empty in RAW, and empty DNGs are skipped and cleaned up
* Fixed purple 50 MP photos. The Pixel 11 Pro XL's 50 MP RAW is quad-Bayer (each 2x2 block one color), not Bayer, so CorkCam now detects quad-Bayer data and remosaics it into the sensor's Bayer layout before writing the DNG, which Darktable needs too. Its own black and white levels (10-bit, black 64) go into the DNG instead of the binned mode's (12-bit, black 256). Phones whose full-resolution output is Bayer with a shifted layout get the layout worked out from the frame, remembered per Android build
* Remosaiced 50 MP frames gain luminance detail over the binned 12 MP crop (about 2 dB in tests on real photos); color detail stays about the same, and noise per pixel is higher, since binning averages four pixels

Reasons for changes: crash report and debug log from the Pixel 11 Pro XL. A failed 50 MP write left an empty DNG; its thumbnail failed instantly, the queue stopped the service before it started, and Android killed the app. The 50 MP frames came out magenta, which is what a color filter layout off by one pixel does: greens get read as red and blue.

2026.12.16 - UX overhaul, image quality, experimental 50 MP RAW

* New app icon: a film strip bent into a ring around an aperture iris, with a one-color version for themed icons
* Mode names say what's on: Camera + lens + film, Camera + film, Film, Grain, with a line explaining each in the look picker
* Auto allows a slower shutter on lenses with optical stabilization (two stops, never slower than 1/15 s)
* Auto stacks frames on its own when a dark scene pushes ISO 1.5 stops past box speed; the viewfinder shows STACK and the frame count (Settings can turn this off)
* RCD demosaicing for full-size develops, replacing Malvar-He-Cutler: fewer zipper and maze artifacts on fine detail
* Raw develop steps run only on the part of the sensor the frame can reach, plus a margin
* Full-screen viewer: swipe, pinch and double-tap zoom, capture details, Edit, Export, Share, Delete
* Share sends the JPG or PNG export, exporting first when there isn't one
* Crash reports saved even with debug off, offered on the next launch
* Queued exports are saved and resume after the app is killed; an export that kills the app twice is dropped
* Experimental 50 MP RAW for tight lenses on the main camera, including phones that only list it as RAW10. DngCreator refuses frames bigger than the officially reported sensor, so it writes the metadata around a blank 12 MP frame and the app rebuilds the DNG with the 50 MP samples
* Camera screen top bar: the look chip shortens its label instead of pushing the flash, timer and settings buttons off screen
* RAW paths that fail are skipped automatically, remembered per Android build
* System back in the editor saves edits, like the on-screen back arrow
* Large heap enabled for 50 MP frames; DNGs without a border are no longer copied in memory

Reasons for changes: the Pixel 11 Pro XL test shots ran at ISO 1000 to 1400 indoors because Auto ignored stabilization, and 50mm frames were 2.6 MP because the phone ignores cropped RAW. The mode names didn't say what they did. RCD is what Darktable uses, so detail now matches it more closely. The viewer, share, crash reports and resumable exports came out of testing on two phones.

2026.12.16 - UX overhaul and bug fixes

* New shots show in the gallery right away, with a spinner until they develop, instead of after leaving and reopening the app
* Progress bar in the gallery (what it is on, N of M), a ring and count on the camera screen's gallery button, and progress in the notification
* Delete from the gallery or the editor, with a choice to also delete the frame's PNG and JPG exports
* Tap a slider's value to reset it, long-press it to type an exact value
* Fixed a faint ring in photos taken with the lens layer on: corner softness switched on at a set radius instead of growing from the center
* Exports are named after the frame, so two shots in the same second no longer overwrite each other's export
* When a phone lists cropped RAW but returns the full view (Pixel 11 Pro XL does), the app says so and shows the low-resolution warning instead of claiming a sensor crop
* Leaving the editor without changes no longer re-develops the thumbnail
* Thumbnails are no longer queued twice when the folder is rescanned mid-develop

Reasons for changes: testing on a Pixel 11 Pro XL and a Pixel 10a. There was no sign a shot was processing, no way to delete exports with their frame, and sliders had no quick reset. The ring sat about 640 px from center in every lens-mode photo, exactly where the softness blur's on/off threshold landed. The debug logs showed the Pixel returning a full-view RAW for cropped RAW requests.

2026.12.15 - Build tooling update

* Android Gradle Plugin 8.12.0 to 9.5.3, to match the Gradle 9.9.4 wrapper
* Dropped the separate Kotlin Android plugin, since AGP 9 has Kotlin built in
* org.json (tests only) 20240303 to 20260814
* Dependabot now groups AGP, Kotlin and the Gradle wrapper into one pull request

Reasons for changes: the Gradle 9.9.4 wrapper removed an internal API that AGP 8.12 used, which broke every build until AGP moved to 9.x. Grouping stops the build tools from being merged out of step again.

2026.12.15 - First build

* RAW capture through Camera2 on the logical rear camera, with DNGs written by DngCreator using the active physical camera's characteristics
* RAW paths for tight lens crops: cropped RAW, then full-resolution RAW, then a binned crop with a warning; a path that fails is skipped for the session
* Exposure modes: Auto (default), shutter priority, aperture priority, manual; AE-1 body emulation with its shutter speeds, center-weighted metering and backlight button
* Optional multi-frame stack for low light
* Emulation layers (body, lens, film color, grain) and the four presets
* Darktable style reader and writer for exposure, rgb levels, LUT 3D, sigmoid, color balance rgb, color equalizer, rgb curve, vignetting and grain (Darktable 5.6 parameter versions)
* Grain that blends with each frame's exposure offset, including pushes above box speed
* GPU develop pipeline: lens shading, demosaic, highlight reconstruction, DNG color, lens correction, lens emulation, film color, halation, sigmoid, LUT, vignette, grain
* LUT support for .cube, .3dl and HaldCLUT .png from a picked folder
* Body and lens profiles from a picked folder
* Gallery with background developing, import, delete, recipe copy and paste, before and after
* Edit mode with Basic and Advanced panels, undo and redo, 1:1 view, save as style
* PNG (8 or 16-bit) and JPG export into PNG-Export and JPG-Export, with EXIF and XMP
* Light, Dark and OLED black themes
* Debug menu that logs everything and downloads the log to Downloads
* GitHub Actions checks on pull requests and a hand-run release workflow with build provenance

Reasons for changes: first one-shot build from the build spec.
