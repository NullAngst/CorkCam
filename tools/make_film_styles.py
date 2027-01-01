#!/usr/bin/env python3
"""Writes the bundled film stocks: their Darktable styles and film profiles.

Run it from the top folder of the repo after changing a number below:

    python3 tools/make_film_styles.py

It only needs Python 3. It overwrites the files of the stocks listed in STOCKS
in app/src/main/assets/styles and touches nothing else, so the Kodak Gold 200
styles, which were made in Darktable, stay as they are.

Color stocks get their color from a film LUT baked by tools/bake_film_luts.sh.
In Darktable the same style uses its spektrafilm module, which runs the model
the LUT was baked from. Black and white stocks are plain Darktable modules.
"""

import json
import pathlib
import struct

OUT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/styles"

GRAIN_SCALE = 213.2  # Darktable's slider shows scale * this

# Grain is (coarseness, strength %, midtones bias %) at box speed, a stop over
# and a stop under. Kodak Gold 200, the stock everything else is judged
# against, is (1000, 16, 80), (850, 11, 85), (1250, 22, 70). Kodak's Print
# Grain Index is 44 for Gold 200 and 37 for Portra 400, where 25 is the point
# grain becomes visible, so Portra 400 gets about 12/19 of Gold's strength.
# The other three are set by eye.
STOCKS = [
    {
        "name": "Kodak Portra 400",
        "iso": 400,
        "color": "#CF8E79",
        "about": "Kodak Portra 400: soft contrast, natural skin, muted greens, fine grain.",
        "halation": (0.02, 0.5),
        "spektrafilm": {"film": "kodak_portra_400", "paper": "kodak_portra_endura"},
        "film_lut": "kodak_portra_400.cube",
        "grain": ((900, 10, 80), (780, 7, 85), (1150, 15, 70)),
    },
    {
        "name": "CineStill 800T",
        "iso": 800,
        "color": "#3E8C93",
        "about": "CineStill 800T: Kodak Vision3 500T without its anti-halation backing. Red glow around lights, cool shadows.",
        "halation": (0.6, 1.3),
        # 8 is as far as Darktable's halation slider goes. Losing the backing is worth more than that.
        "spektrafilm": {"film": "kodak_vision3_500t", "paper": "kodak_2383", "halation_amount": 8.0},
        "film_lut": "cinestill_800t.cube",
        "grain": ((1150, 18, 75), (1000, 13, 80), (1450, 26, 65)),
    },
    {
        "name": "Kodak Tri-X 400",
        "iso": 400,
        "color": "#C9C4B8",
        "about": "Kodak Tri-X 400: black and white with strong contrast, pale skies and visible grain.",
        "halation": (0.03, 0.5),
        # Brightness of each hue before it turns grey. Like most panchromatic
        # film, Tri-X sees blue brighter and green darker than the eye does.
        "mono": {"red": 1.03, "orange": 1.02, "yellow": 1.0, "green": 0.95, "cyan": 1.02, "blue": 1.14, "lavender": 1.14, "magenta": 1.06},
        "contrast": 1.95, "skew": 0.0, "black": 0.15,
        "grain": ((1300, 25, 60), (1100, 18, 70), (1650, 33, 50)),
    },
    {
        "name": "Kodak T-Max P3200",
        "iso": 3200,
        "color": "#77716A",
        "about": "Kodak T-Max P3200: black and white for the dark. Heavy grain, lifted blacks, gritty highlights.",
        "halation": (0.04, 0.6),
        "mono": {"red": 1.06, "orange": 1.04, "yellow": 1.0, "green": 0.95, "cyan": 1.0, "blue": 1.08, "lavender": 1.1, "magenta": 1.07},
        "contrast": 1.7, "skew": -0.1, "black": 0.8,
        "grain": ((2000, 38, 50), (1700, 29, 60), (2500, 48, 40)),
    },
]

# Darktable 5.8's spektrafilm parameters (version 3): name:type=default, in
# struct order. I is an unsigned integer, i a flag or choice, f a float.
SPEKTRAFILM_V3 = [
    "film_hash:I=0", "lut_hash:I=0", "paper_hash:I=0", "exposure_ev:f=0.0", "print_exposure_ev:f=0.0",
    "print_auto_exposure:i=0", "print_contrast:f=1.0", "filter_m:f=0.0", "filter_y:f=0.0", "couplers_amount:f=1.0",
    "couplers_diffusion_um:f=20.0", "couplers_tail_um:f=200.0", "couplers_tail_weight:f=0.03",
    "couplers_inhibition_same:f=1.0", "couplers_inhibition_inter:f=1.0", "preflash_exposure:f=0.0",
    "preflash_m_shift:f=0.0", "preflash_y_shift:f=0.0", "scan_film:i=0", "halation_on:i=1", "scatter_amount:f=1.0",
    "scatter_scale:f=1.0", "halation_amount:f=1.0", "halation_scale:f=1.0", "boost_ev:f=0.0", "boost_range:f=0.3",
    "protect_ev:f=4.0", "diffusion_on:i=0", "diffusion_filter_family:i=0", "diffusion_strength:f=0.5",
    "diffusion_scale:f=1.0", "diffusion_warmth:f=0.0", "print_diffusion_on:i=0", "print_diffusion_filter_family:i=0",
    "print_diffusion_strength:f=0.5", "print_diffusion_scale:f=1.0", "print_diffusion_warmth:f=0.0", "grain_on:i=1",
    "grain_amount:f=1.0", "grain_blur:f=1.0", "grain_granularity:f=1.0", "grain_uniformity:f=1.0",
    "grain_sublayer_scale:f=1.0", "grain_density_min:f=1.0", "grain_dye_cloud:f=1.0", "film_format_mm:f=36.0",
    "output_luminance_boost:f=1.0", "output_scale:f=1.0", "grain_usm_sigma:f=0.7", "grain_usm_amount:f=1.5",
    "film_gamma_factor:f=1.0", "film_gamma_factor_fast:f=1.0", "film_gamma_factor_slow:f=1.0",
    "film_developer_exhaustion:f=0.0", "push_pull_stops:f=0.0", "scan_blur:f=0.0", "scan_usm_sigma:f=0.7",
    "scan_usm_amount:f=0.7", "glare_percent:f=0.0", "development_min:f=0.0", "print_development_min:f=0.0",
    "adaptation_bandwidth:i=1", "adaptation_surface:i=0", "gamut_compress:i=1", "print_gamma_r:f=1.0",
    "print_gamma_g:f=1.0", "print_gamma_b:f=1.0", "grain_blur_base:f=0.89", "upsampling_hash:I=0", "pack_hash:I=0",
    "scan_black_correction:i=0", "scan_white_correction:i=0", "scan_black_level:f=0.01", "scan_white_level:f=0.98",
]

HUES = ["red", "orange", "yellow", "green", "cyan", "blue", "lavender", "magenta"]


def name_hash(name):
    """Darktable's hash of a film or paper name: 64-bit djb2, folded to 32 bits."""
    h = 5381
    for b in name.encode():
        h = ((h * 33) ^ b) & 0xFFFFFFFFFFFFFFFF
    return ((h ^ (h >> 32)) & 0xFFFFFFFF) or 1


def spektrafilm_params(film, paper, **changes):
    values = {
        "film_hash": name_hash(film),
        "paper_hash": name_hash(paper),
        "grain_on": 0,  # the style's own grain module does this, as in CorkCam
        "scan_white_correction": 1,  # CorkCam lifts the paper white too
        **changes,
    }
    out = b""
    for field in SPEKTRAFILM_V3:
        name, rest = field.split(":")
        kind, default = rest.split("=")
        value = values.pop(name, float(default))
        out += struct.pack("<" + kind, value if kind == "f" else int(value))
    assert not values, "unknown spektrafilm parameters: %s" % values
    return out


def grain_params(coarseness, strength, bias):
    return struct.pack("<ifff", 2, coarseness / GRAIN_SCALE, strength, bias)


def mono_equalizer_params(bright):
    """Color equalizer, version 4: only the brightness of each hue is set."""
    head = struct.pack("<ffffffi", 0.1, 1.0, 0.0, 1.0, 1.5, 1.0, 1)
    nodes = [1.0] * 8 + [0.0] * 8 + [bright[h] for h in HUES] + [0.0]
    return head + struct.pack("<25f", *nodes)


def mono_balance_params():
    """Color balance rgb, version 5, with all chroma removed and nothing else."""
    fields = [0.0] * 12 + [1.0, 0.0, 1.0] + [0.0, 0.0, -1.0, 0.0] + [0.0] * 5 + [0.0] * 4 + [0.1845, 0.0, 0.1845, 0.0]
    return struct.pack("<32fi", *fields, 1)


def sigmoid_params(contrast, skew, black):
    """Sigmoid, version 3, which Darktable 5.8 upgrades on its own."""
    return struct.pack("<ffffif", contrast, skew, 100.0, black, 0, 100.0) + struct.pack("<7fi", *[0.0] * 7, 0)


def blend_params(lab):
    """No mask, normal blending, full opacity (blend version 14), as Darktable writes them."""
    gold = (OUT / ("Kodak_Gold_200_Grain.dtstyle" if lab else "Kodak_Gold_200.dtstyle")).read_text()
    return gold.split("<blendop_params>")[1].split("<")[0]


def plugin(num, operation, version, params, lab=False, enabled=1):
    return """<plugin>
<num>%d</num>
<module>%d</module>
<operation>%s</operation>
<op_params>%s</op_params>
<enabled>%d</enabled>
<blendop_params>%s</blendop_params>
<blendop_version>14</blendop_version>
<multi_priority>0</multi_priority>
<multi_name></multi_name>
<multi_name_hand_edited>0</multi_name_hand_edited>
</plugin>
""" % (num, version, operation, params.hex(), enabled, blend_params(lab))


def style(name, about, plugins):
    return """<?xml version="1.0" encoding="UTF-8"?>
<darktable_style version="1.0">
<info>
<name>%s</name>
<description>%s</description>
</info>
<style>
%s</style>
</darktable_style>
""" % (name, about, "".join(plugins))


def write(stock):
    name, full = stock["name"], "film|" + stock["name"]
    base = name.replace(" ", "_")
    box, over, under = stock["grain"]

    if "spektrafilm" in stock:
        color = [
            plugin(0, "spektrafilm", 3, spektrafilm_params(**stock["spektrafilm"])),
            # Both are tone mappers, so Darktable needs sigmoid off.
            plugin(1, "sigmoid", 3, sigmoid_params(1.5, 0.0, 0.0152), enabled=0),
        ]
    else:
        color = [
            plugin(0, "colorequal", 4, mono_equalizer_params(stock["mono"])),
            plugin(1, "colorbalancergb", 5, mono_balance_params()),
            plugin(2, "sigmoid", 3, sigmoid_params(stock["contrast"], stock["skew"], stock["black"])),
        ]
    color.append(plugin(len(color), "grain", 2, grain_params(*box), lab=True))
    (OUT / (base + ".dtstyle")).write_text(style(full, stock["about"], color))

    for suffix, label, about, grain in (
        ("_Grain", " grain", "grain at box speed", box),
        ("_Grain_Overexposed", " grain (overexposed)", "grain, overexposed a stop: finer and quieter", over),
        ("_Grain_Underexposed", " grain (underexposed)", "grain, underexposed a stop: coarser, reaching into the shadows", under),
    ):
        text = style(full + label, "%s %s. Grain module only." % (name, about), [plugin(0, "grain", 2, grain_params(*grain), lab=True)])
        (OUT / (base + suffix + ".dtstyle")).write_text(text)

    strength, radius = stock["halation"]
    profile = {"style": full, "iso": stock["iso"], "halation": {"strength": strength, "radius": radius}}
    if "film_lut" in stock:
        profile["film_lut"] = stock["film_lut"]
        profile["spektrafilm"] = stock["spektrafilm"]["film"]
    # The cartridge's label on the camera screen. Made up, so it doesn't copy anyone's packaging.
    profile["color"] = stock["color"]
    (OUT / (base + ".film.json")).write_text(json.dumps(profile, indent=2) + "\n")


if __name__ == "__main__":
    for s in STOCKS:
        write(s)
        print("wrote", s["name"])
