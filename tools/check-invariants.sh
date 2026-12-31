#!/usr/bin/env bash
set -euo pipefail

# Usage: check-invariants.sh
#
# Every check scans the working tree, so it takes no arguments: run it from the repository root
# (the gate, CI, the release workflow and the pre-commit hook all do).

code='^[^:]*:[0-9]+:\s*(\*|//|/\*)'

# banned WHY PATTERN PATH...: fails if PATTERN is in PATH outside a comment line.
banned() {
    local why=$1 pattern=$2; shift 2
    if grep -rnE "$pattern" "$@" | grep -vE "$code"; then
        echo "above: $why" >&2
        exit 1
    fi
}

banned "Rune asks for no permission" '<uses-permission' app/src/main
banned "a launcher activity would put an icon in the app drawer" 'category\.(LAUNCHER|LEANBACK_LAUNCHER|INFO)\b' app/src/main
banned "a keyboard has no business on a network" \
    '\b(java|javax|android)\.net\b|HttpURLConnection|\bWebView\b|\bSocket\(|DownloadManager' app/src/main
banned "nothing typed may be logged" '\bLog\.[a-z]+\(|\bprintln\(|printStackTrace' app/src/main
banned "only Settings.kt saves anything: the switches, the user's aim and their own words" \
    'openFileOutput|FileOutputStream|FileWriter|writeText|writeBytes|outputStream\(|SQLite|DataStore|getExternal|ClipboardManager' app/src/main
if grep -rln 'SharedPreferences' app/src/main | grep -v '/Settings\.kt$'; then
    echo "above: only Settings.kt may save anything" >&2
    exit 1
fi

# Colours come from Selenized.kt; res/values/colors.xml copies the few that XML needs. Icons are
# plain white, and tinted when drawn.
if grep -rnE '\b0x[0-9A-Fa-f]{8}\b|\bColor\.(rgb|argb|parseColor|valueOf)\(|\bColor\.(BLACK|WHITE|[A-Z]*GRAY|RED|GREEN|BLUE|CYAN|YELLOW|MAGENTA)\b' app/src/main/java \
    | grep -v '/Selenized\.kt:' | grep -vE "$code"; then
    echo "above: take the colour from Selenized.kt" >&2
    exit 1
fi
if grep -rnE '"#[0-9A-Fa-f]{3,8}"|>#[0-9A-Fa-f]{3,8}<' app/src/main/res \
    | grep -v '/values/colors\.xml:' | grep -vE '"#(FFF|FFFFFF|FFFFFFFF)"'; then
    echo "above: take the colour from res/values/colors.xml" >&2
    exit 1
fi

# The app is Android and Kotlin's standard library, nothing else.
banned "the app has no dependencies" '^\s*(implementation|api|runtimeOnly|compileOnly|debugImplementation|releaseImplementation)\(' app/build.gradle.kts
banned "libraries come from Google and Maven Central only" 'jitpack|mavenLocal|maven\(' settings.gradle.kts
banned "no native code" 'externalNativeBuild|ndkVersion|jniLibs' app/build.gradle.kts
if find app/src/main -name '*.so' -o -name '*.cpp' -o -name '*.c' | grep .; then
    echo "above: no native code" >&2
    exit 1
fi
