#!/usr/bin/env bash
# Turns compiler, test and lint failures from a Gradle log into GitHub
# annotations, so they show on the pull request without opening the raw log.
set -euo pipefail

log="${1:-build.log}"
[ -f "$log" ] || { printf 'no log at %s\n' "$log" >&2; exit 0; }

tmp="$(mktemp "${TMPDIR:-/tmp}/errors.XXXXXX")"
trap 'rm -f -- "$tmp"' EXIT

# Kotlin errors start with "e: ", javac and aapt errors contain "error:",
# failed tests and the Gradle failure summary are kept too.
LC_ALL=C grep -E '^e: |error:|ERROR:|: Error: |FAILED|What went wrong|Exception|expected:<' -- "$log" >"$tmp" || true
# AAR metadata failures list each problem on its own numbered line under the summary.
LC_ALL=C grep -E "Dependency '[^']+' requires|is not compatible with|requires .* or later" -- "$log" >>"$tmp" || true
# Lint prints the first error a few lines after its summary, as "file:line: Error: message [Id]".
LC_ALL=C grep -A6 -m1 -- 'First failure:' "$log" >>"$tmp" || true

if [ ! -s "$tmp" ]; then
    tail -n 60 -- "$log" >"$tmp"
fi

# GitHub keeps at most 10 error annotations per step, so errors are packed
# 25 lines to an annotation.
escape() {
    local s="$1"
    s="${s//'%'/'%25'}"
    s="${s//$'\r'/'%0D'}"
    s="${s//$'\n'/'%0A'}"
    printf '%s' "$s"
}

chunk=""
count=0
n=0
while IFS= read -r line; do
    chunk+="${line:0:400}"$'\n'
    n=$((n + 1))
    if [ "$n" -ge 25 ]; then
        printf '::error title=Build errors %s::%s\n' "$((count + 1))" "$(escape "$chunk")"
        chunk=""
        n=0
        count=$((count + 1))
        [ "$count" -ge 10 ] && exit 0
    fi
done <"$tmp"

if [ -n "$chunk" ]; then
    printf '::error title=Build errors %s::%s\n' "$((count + 1))" "$(escape "$chunk")"
fi
