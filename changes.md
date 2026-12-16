# Changes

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
