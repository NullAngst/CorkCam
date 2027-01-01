<p align="center">
  <img src="docs/icon.svg" width="128" alt="CorkCam's icon: a ring of film around the blades of a lens">
</p>

<h1 align="center">CorkCam</h1>

<p align="center">
  <img src="docs/screenshots/camera.png" width="31%" alt="The camera screen: viewfinder, f-stop scale with a needle, shutter speed wheel, film cartridge, shutter button and lens">
  <img src="docs/screenshots/films.png" width="31%" alt="The film list, with what the camera sees on each of the five films">
  <img src="docs/screenshots/lenses.png" width="31%" alt="The lens list, with lines in the viewfinder for what a 50mm and a 135mm would take in">
</p>

<p align="center">
  <img src="docs/screenshots/sideways.png" width="95%" alt="The camera screen held sideways, with the film and the lens on the left and the wheel and the shutter button on the right">
</p>

<p align="center">
  <sub>The camera screen, its film list, its lens list, and the same screen held sideways. The camera is looking at a color pattern here, shown in each film's own viewfinder colors.</sub>
</p>

CorkCam is a FOSS Android camera for people who want film photos out of a phone: it shoots RAW and develops each frame as if it came off a Canon AE-1. By default that's with a 50mm f/1.8 lens and Kodak Gold 200, and there are four more films and three more lenses to swap in. Looks are Darktable styles (`.dtstyle`), so a look made in Darktable works here and the other way round.

It is built for the Pixel 11 Pro XL. Other Android 14+ phones with Camera2 RAW support should work, with features switched off where the hardware doesn't report them.

## What it does

- Shoots RAW (DNG) with the phone's rear cameras. Auto by default; shutter priority, aperture priority and manual when you want them. Auto picks the shutter speed the film camera would use with the loaded film, and the phone shoots at that speed with the lowest ISO it can, so the grain you see is the film's and not the sensor's. It uses a slower handheld shutter when the lens has optical stabilization, and stacks several frames once the phone's own ISO gets high.
- Emulates four layers you can mix: camera body, lens, film color, grain. Four presets: Camera + lens + film, Camera + film, Film, Grain.
- The camera screen works like an SLR: the viewfinder has a needle for the f-stop, and the film and the lens are buttons. Held sideways, the controls turn and move to where your hands are.
- Shows the loaded film's colors in the viewfinder, and the film list shows what you're pointing at on every film at once.
- Develops frames in the background while you keep shooting. New shots show up in the gallery right away with a spinner and fill in when done, the gallery shows a progress bar, and the gallery button on the camera screen shows a negative of your shot until it's done, with the number still processing when there's more than one. Nothing is baked in: every frame is a DNG plus a recipe file, and edit mode only changes the recipe.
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
4. Shoot. That's it for the defaults, and the next section has what each control does.
5. Optional: in Settings, pick your LUT folder, your profile folder (for `.dtstyle` files) and your camera profiles folder. Each picker asks for exactly one folder. Point the LUT folder at the same one Darktable uses as its LUT 3D root folder, since styles store LUT paths relative to it.

## The camera screen

Hold the phone upright and the controls are under the picture. Hold it sideways and they move to both sides of it: film, lens and gallery on your left, the wheel and the shutter on your right. Every control works the same both ways.

| Control | What it does |
| --- | --- |
| Viewfinder | Shows only what's in the frame, in the film's colors. Tap to focus there. Without a film camera it also meters there. |
| Scale with the needle | The f-stop the AE-1 would use. Red at the ends is light the lens can't handle, and the viewfinder says "Too dark" or "Too bright". |
| Wheel | The shutter speed. On **A** the app picks it and shows it next to the A. Turn to a speed to set it yourself. |
| **M**, on the wheel past the A | Turns Manual on and off. It starts from the speed and ISO that Auto had picked. |
| Film cartridge | Opens the film list. |
| Lens | Opens the lens list. While it's open, lines in the viewfinder show how much each longer lens would take in. |
| Mode, at the end of both lists | All the look options: the four modes, grain, camera body and phone camera. |
| Backlight | The AE-1's backlight button. Tap it when the light is behind your subject, and the photo comes out 1.5 EV brighter. |
| ISO, in the Backlight button's place in Manual | Turns the wheel into an ISO wheel. Tap it again to go back to shutter speeds. |
| EV, in the Backlight button's place in Film and Grain modes | Turns the wheel into exposure compensation. |
| Focus | Switches between autofocus and a focusing ring at the bottom of the picture. |
| Piece of film | Opens the gallery. It shows the last frame, and a negative of it while it's developing. |
| Flash, self-timer, gear | Flash off, on or auto. Timer off, 2 or 10 seconds. Settings. |

Film and Grain modes have no film camera to put a needle on, so the phone's own shutter speed and ISO are there instead.

If a camera body of yours has aperture priority, tap an f-stop on the scale to hold it. Turn the wheel back to A to let go. The AE-1 doesn't have it.

The grid, level, histogram, zebras, focus peaking and the focusing screen's circles are in Settings.

## The four modes

| Mode | Camera body | Lens | Film color | Grain |
| --- | --- | --- | --- | --- |
| Camera + lens + film (default) | on | on | on | on |
| Camera + film | on | off | on | on |
| Film | off | off | on | on |
| Grain | off | off | off | on |

The mode is stored per frame, so you can change it later in edit mode.

## Films

| Film | ISO | Look | Where its color comes from |
| --- | --- | --- | --- |
| Kodak Gold 200 (default) | 200 | Warm, with golden highlights | Darktable style, made by hand |
| Kodak Portra 400 | 400 | Soft color, natural skin, fine grain | spektrafilm |
| CineStill 800T | 800 | Cool shadows, red glow around lights | spektrafilm's Kodak Vision3 500T, plus strong halation |
| Kodak Tri-X 400 | 400 | Black and white, strong contrast | Darktable style, made by hand |
| Kodak T-Max P3200 | 3200 | Black and white, heavy grain | Darktable style, made by hand |

[spektrafilm](https://github.com/andreavolpato/spektrafilm) simulates film from the manufacturers' datasheets. CorkCam uses tables baked from it, and in Darktable 5.8 the same two styles use Darktable's own spektrafilm module.

The film's ISO sets the meter, the simulated f-stop and the grain. Faster film gets you faster shutter speeds, and in bright sun the viewfinder says "Too bright" with P3200, since the AE-1 stops at 1/1000 s.

CineStill 800T is made for tungsten light, but CorkCam develops every frame with the phone's white balance. If you want its blue look in daylight, set White balance to Tungsten in edit mode.

## Styles, grain and exposure

The bundled styles are always available. A style in your profile folder with the same name replaces a bundled one. Settings has a button that copies the bundled styles into your profile folder so you can open them in Darktable.

Supported Darktable modules: exposure, rgb levels, LUT 3D, sigmoid, color balance rgb, color equalizer, rgb curve, vignetting and grain, at the parameter versions of Darktable 5.6 and 5.8. From Darktable 5.8's spektrafilm module, CorkCam only reads which film is chosen, and uses its own table for it. White balance in a style is reported and skipped, since its coefficients belong to the camera the style was made on. Plugins that use a mask are skipped. Each style's info lists what was skipped and why.

In every mode with film color, the grain comes from the stock's grain styles, never from the color style's own grain module. Grain follows each frame's exposure: it blends from the underexposed style at -1 EV through box speed to the overexposed style at +1 EV. When there isn't enough light for the film even with the lens wide open, that counts as a push, so it coarsens the grain too.

### Adding a film stock

1. Put a style named `film|<Stock>` in your profile folder. That's the only file you need. CorkCam takes the ISO from the number in the name, so `film|Ektar 100` is ISO 100. Without a number it's 200.
2. For grain that follows exposure, add `film|<Stock> grain`, `film|<Stock> grain (overexposed)` and `film|<Stock> grain (underexposed)`.
3. For the things Darktable has no setting for, add a `<Stock>.film.json` next to them:

   ```json
   {
     "style": "film|Kodak Ektar 100",
     "iso": 100,
     "halation": { "strength": 0.02, "radius": 0.5 },
     "film_lut": "kodak_ektar_100.cube",
     "spektrafilm": "kodak_ektar_100",
     "color": "#2F7FB5"
   }
   ```

What each line does:

* `style`: the style's name, exactly as it's written in Darktable.
* `iso`: the film's box speed.
* `halation`: the glow around highlights. Portra has a strength of 0.02, Gold has 0.12 and CineStill has 0.6.
* `film_lut`: a film simulation table in your LUT folder. Leave it out if your style does the color by itself.
* `spektrafilm`: the film's name in spektrafilm, so CorkCam knows which table to use for a style with Darktable's spektrafilm module.
* `color`: the color of the cartridge's label on the camera screen. Without it CorkCam picks one.

To bake a table for another film spektrafilm knows:

1. Install [spektrafilm](https://github.com/andreavolpato/spektrafilm).
2. Copy `tools/film_luts/kodak_portra_400.toml` and change `name` and `film_profile` in the copy. DON'T CHANGE THE COLOR SPACES. CorkCam only reads tables with V-Log in and sRGB out, and anything else gives you wrong colors.
3. Run `spektrafilm-lut build --from kodak_ektar_100.toml --out .`, or whichever name you gave the copy.
4. Copy the `.cube` from the new folder into your LUT folder, and put its file name in `film_lut`.

Now the stock shows up in the film list, in the viewfinder and in edit mode.

## Lenses and camera profiles

These are the lenses, and the size of a frame on the Pixel 11 Pro XL:

| Lens | Phone camera | From 12 MP RAW | From 50 MP RAW |
| --- | --- | --- | --- |
| Canon New FD 28mm f/2.8 | Main | 8 MP | 33 MP |
| Canon FD 50mm f/1.8 S.C. (default) | Main | 2.6 MP | 10 MP |
| Canon FD 50mm f/1.4 S.S.C. | Main | 2.6 MP | 10 MP |
| Canon New FD 135mm f/2.8 | Telephoto | 7 MP | not used |

Distortion and color fringing of the three newer ones come from [Lensfun](https://lensfun.github.io)'s measurements. For the 28mm and 135mm those were taken on a smaller sensor, so the far corners are an estimate, and their corner falloff is based on Nikon lenses of the same focal length. Softness, glow and flare are set by eye.

Bodies are `*.body.json` and lenses are `*.lens.json`, loaded from the camera profiles folder. The bundled ones are in `app/src/main/assets/profiles/`, so copy one of those as a starting point. A lens's `focal_mm` decides which phone camera frames it and how much is cropped, so a 24mm or a 200mm works without an app update. An 85mm or 100mm works too, but those fall between the Pixel's main camera and its telephoto, so the frames are under 4 MP.

What's in a lens file:

* `vignetting`, `softness` and `glow`: pairs of f-stop and amount. Vignetting is in stops at the corner. Softness and glow go from 0 to 1, and glow is the haze a fast lens has wide open.
* `distortion`: how far the corner of the frame moves, so -0.02 is 2% barrel and 0.02 is 2% pincushion.
* `lateral_color`: the size of the red and blue images next to the green one.
* `flare`: haze from light bouncing around in the lens, from 0 to 1.
* `tint`: how much red, green and blue the glass lets through. `[1, 0.99, 0.95]` is a lens that has yellowed a little.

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

## Changing the bundled films

* `python3 tools/make_film_styles.py` writes the styles and film profiles of every bundled film except Gold 200. The numbers are in `STOCKS` near the top of the script.
* `bash tools/bake_film_luts.sh` bakes the film LUTs again from the specs in `tools/film_luts`. It needs spektrafilm.

## Updating the screenshots

1. Go to Actions, click the **Update screenshots** workflow, click **Run workflow**.
2. Pick the branch to put them on, and run it.

It draws the camera screen again without a phone and commits the new pictures to that branch. If nothing looks different, it commits nothing.

## Making a release

1. Add the version to the newest entry in `CHANGELOG.md` (like `## 2027.01.10 - v1.2.0 - Description`).
2. Go to Releases, draft a new release, create a new tag there matching that version (like `v1.2.0`). Title it with the entry's header minus the date and the link, paste in the entry's notes (plus any entries below it without a version, down to the previous release), and publish it.
3. Go to Actions, click the **Build release** workflow, click **Run workflow**.
4. Under "Use workflow from", pick that tag, and run it.
5. The workflow builds a signed APK from the tag and attaches it to that release. Running it again on the same tag replaces the file.

The workflow refuses to run on a branch, or when no release exists for the tag yet. Each APK gets a signed SLSA build provenance attestation. It needs these repo secrets: `KEYSTORE_BASE64` (the keystore file, base64-encoded), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

## More

* [CHANGELOG.md](CHANGELOG.md): what changed in each update
* [maintenance.md](maintenance.md): what to check every couple of months

## Credits

* The film LUTs for Portra 400 and CineStill 800T are baked with [spektrafilm](https://github.com/andreavolpato/spektrafilm) by Andrea Volpato and licensed [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). The full text is in [SPEKTRAFILM_LICENSE.txt](app/src/main/assets/luts/SPEKTRAFILM_LICENSE.txt).
* Lens measurements come from the [Lensfun](https://github.com/lensfun/lensfun) database, licensed [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/).
* The lettering on the camera screen is [Barlow](https://github.com/jpt/barlow) by Jeremy Tribby, licensed under the SIL Open Font License 1.1. The full text is in [BarlowSemiCondensed-OFL.txt](app/src/main/assets/licenses/BarlowSemiCondensed-OFL.txt).

## License

GPL-3.0, except for the film LUTs in `app/src/main/assets/luts`, which are CC BY-SA 4.0, and the font in `app/src/main/res/font`, which is under the SIL Open Font License 1.1.
