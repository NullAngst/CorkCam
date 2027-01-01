#!/usr/bin/env bash
# Bakes the bundled film LUTs with spektrafilm, one for each .toml file in
# tools/film_luts, into app/src/main/assets/luts.
#
# Needs spektrafilm-lut, which comes with spektrafilm:
# https://github.com/andreavolpato/spektrafilm
#
#     bash tools/bake_film_luts.sh
set -euo pipefail
shopt -s inherit_errexit

die() {
  printf 'bake_film_luts: %s\n' "$1" >&2
  exit 1
}

missing=()
for tool in spektrafilm-lut find cp mktemp; do
  command -v "$tool" >/dev/null 2>&1 || missing+=("$tool")
done
[ "${#missing[@]}" -eq 0 ] || die "missing commands: ${missing[*]}"

here=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd)
specs="$here/film_luts"
out="$here/../app/src/main/assets/luts"
[ -d "$out" ] || die "no folder $out, run this from a full copy of the repo"

work=$(mktemp -d "${TMPDIR:-/tmp}/corkcam_luts.XXXXXX")
trap 'rm -rf -- "${work:?}"' EXIT

for spec in "$specs"/*.toml; do
  [ -e "$spec" ] || die "no .toml files in $specs"
  name=$(basename -- "$spec" .toml)
  spektrafilm-lut build --from "$spec" --out "$work"
  cubes=()
  while IFS= read -r -d '' cube; do
    cubes+=("$cube")
  done < <(find "$work/$name" -name '*.cube' -print0)
  [ "${#cubes[@]}" -eq 1 ] || die "expected one .cube for $name, got ${#cubes[@]}"
  cp -- "${cubes[0]}" "$out/$name.cube"
  # The license asks to travel with every copy of the LUTs.
  cp -- "$work/$name/SPEKTRAFILM_LICENSE.txt" "$out/SPEKTRAFILM_LICENSE.txt"
  printf 'baked %s\n' "$name.cube"
done
