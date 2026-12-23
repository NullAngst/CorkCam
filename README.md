# CorkCam

CorkCam is a FOSS Android camera for people who want film photos out of a phone: it shoots RAW and develops each frame as if it came off a Canon AE-1 with a 50mm f/1.8 lens loaded with Kodak Gold 200. Looks are Darktable styles (`.dtstyle`), so a look made in Darktable works here and the other way round.

It is built for the Pixel 11 Pro XL. Other Android 14+ phones with Camera2 RAW support should work, with features switched off where the hardware doesn't report them.

## What it does

- Shoots RAW (DNG) with the phone's rear cameras. Auto by default; shutter priority, aperture priority and manual when you want them. Auto uses a slower handheld shutter when the lens has optical stabilization, and stacks several frames once a dim scene pushes ISO well past the film's box speed.
- Emulates four layers you can mix: camera body, lens, film color, grain. Four presets: Camera + lens + film, Camera + film, Film, Grain.
- Develops frames in the background while you keep shooting. New shots show up in the gallery right away with a spinner and fill in when done, the gallery shows a progress bar, and the gallery button on the camera screen shows how many are still processing. Nothing is baked in: every frame is a DNG plus a recipe file, and edit mode only changes the recipe.
- Edit mode has a Basic panel (white balance, exposure, levels, lens correction, LUT, grain, crop) and an Advanced panel for the Darktable modules. Tap a slider's value to reset it, long-press the value to type an exact number.
- Exports PNG, JPG or both into their own folders, named after the frame (`IMG_20261215_223321_616` exports as `CorkCam_20261215_223321_616.png`). Nothing goes to the camera roll.
- Tap a frame in the gallery for the full-screen viewer: swipe between frames, pinch or double-tap to zoom, and Edit, Export, Share or Delete. Share sends the JPG export (or the PNG if there's no JPG), exporting first if needed; it never shares the DNG.
- Delete from the gallery (trash icon or Select), the viewer, or the editor's menu. The RAW always goes; tick the box to delete its PNG and JPG exports too.
- Develops with RCD demosaicing, Darktable's default for Bayer sensors.
- Queued exports survive Android killing the app and resume on the next launch.
- If the app crashes, it offers to save a crash report to Downloads on the next launch, with debug logging on or off.
- No network access, no accounts, no analytics. The only permission it asks for is the camera.

## Prerequisites

- Android 14 or newer, a GPU with OpenGL ES 3.2, and a rear camera with RAW support.
- A folder for CorkCam in `Pictures`, such as `Pictures/CorkCam`.
- Optional: a folder of LUTs, a folder of `.dtstyle` files, and a folder of camera profiles. They can be anywhere.

## Setting up

1. Install the APK from the Releases page.
2. Open CorkCam and allow the camera.
3. Make a folder in Pictures (I use `Pictures/CorkCam`) and pick it when asked. CorkCam creates `RAW`, `PNG-Export` and `JPG-Export` inside it, or reuses them if they exist.
4. Shoot. That's it for the defaults.
5. Optional: in Settings, pick your LUT folder, your profile folder (for `.dtstyle` files) and your camera profiles folder. Each picker asks for exactly one folder. Point the LUT folder at the same one Darktable uses as its LUT 3D root folder, since styles store LUT paths relative to it.

## The four modes

| Mode | Camera body | Lens | Film color | Grain |
| --- | --- | --- | --- | --- |
| Camera + lens + film (default) | on | on | on | on |
| Camera + film | on | off | on | on |
| Film | off | off | on | on |
| Grain | off | off | off | on |

The mode is stored per frame, so you can change it later in edit mode.

## Styles, grain and exposure

The four Kodak Gold 200 styles are bundled and always available. A style in your profile folder with the same name replaces a bundled one. Settings has a button that copies the bundled styles into your profile folder so you can open them in Darktable.

Supported Darktable modules: exposure, rgb levels, LUT 3D, sigmoid, color balance rgb, color equalizer, rgb curve, vignetting and grain, at the parameter versions of Darktable 5.6. White balance in a style is reported and skipped, since its coefficients belong to the camera the style was made on. Plugins that use a mask are skipped. Each style's info lists what was skipped and why.

In every mode with film color, the grain comes from the stock's grain styles, never from the color style's own grain module. Grain follows each frame's exposure: it blends from the underexposed style at -1 EV through box speed to the overexposed style at +1 EV. Shooting above the film's box speed counts as a push, so it coarsens the grain too.

Adding another film stock: put a style named `film|<Stock>` in your profile folder. For exposure-aware grain, add `film|<Stock> grain`, `film|<Stock> grain (overexposed)` and `film|<Stock> grain (underexposed)`.

## Camera profiles

Bodies are `*.body.json` and lenses are `*.lens.json`, loaded from the camera profiles folder. The bundled ones are in `app/src/main/assets/profiles/`, so copy one of those as a starting point. A lens's `focal_mm` decides which phone camera frames it and how much is cropped, so a 28mm or a 135mm works without an app update.

## Tight lenses and RAW resolution

A 50mm lens on a 24mm phone camera keeps about the middle quarter of the sensor. The app tries, in order:

1. Cropped RAW: the camera crops in the sensor at full pixel density.
2. Full-resolution RAW: the main camera's whole 50 MP sensor, cropped when developing. Phones that officially support it always get this. On phones that list a full-resolution RAW size but don't officially offer it to other apps, it's tried when **Settings > Experimental: 50 MP RAW for tight lenses** is on (the default). No stacking at full resolution, and the DNGs are about 100 MB each. They save in the background (a few seconds each), so the shutter is ready again right away; up to two can be saving at once. On quad-Bayer sensors (the Pixel 11 Pro XL's main camera is one) the 50 MP data comes out with each 2x2 block one color, and CorkCam remosaics it into a normal Bayer DNG. That gains luminance detail over the 12 MP crop but not color detail, and it's noisier per pixel, so it pays off most in good light.
3. The normal 12 MP binned RAW, cropped when developing, with a low-resolution warning. A 50mm frame from this is about 2.6 MP.

Some phones list cropped RAW but hand back the full view anyway; the Pixel 11 Pro XL does. The app notices after the first shot and moves on to the next path. A path that fails is remembered for that phone and Android build, so later sessions skip it; an Android update, or turning the experimental setting off and on, tries again.

Only the part of the sensor a frame can reach (plus a margin for straightening) goes through the raw develop steps, so a 50 MP frame doesn't need 50 MP worth of GPU memory.

## Debug

Settings > Debug: turn it on, use the app, then tap **Download log and turn off debug**. The log goes to Downloads as a `.txt` file. It holds the camera's full capabilities, every capture's settings, which RAW mode was used, processing times and any errors. It contains the phone model and file names, so read it before posting it in an issue.

## Building

GitHub Actions builds everything. Pushes to `main` and pull requests run lint, the unit tests and a debug build, and the debug APK is attached to the run as an artifact. Locally, with the Android SDK installed:

```sh
bash ./gradlew assembleDebug
```

## Making a release

1. Add the version to the newest entry in `CHANGELOG.md` (like `## 2027.01.10 - v1.2.0 - Description`).
2. Go to Releases, draft a new release, create a new tag there matching that version (like `v1.2.0`). Title it with the entry's header minus the date, paste in the entry's notes (plus any entries below it without a version, down to the previous release), and publish it.
3. Go to Actions, click the **Build release** workflow, click **Run workflow**.
4. Under "Use workflow from", pick that tag, and run it.
5. The workflow builds a signed APK from the tag and attaches it to that release. Running it again on the same tag replaces the file.

The workflow refuses to run on a branch, or when no release exists for the tag yet. Each APK gets a signed SLSA build provenance attestation. It needs these repo secrets: `KEYSTORE_BASE64` (the keystore file, base64-encoded), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

## More

* [CHANGELOG.md](CHANGELOG.md): what changed in each update
* [maintenance.md](maintenance.md): what to check every couple of months

## License

GPL-3.0.
