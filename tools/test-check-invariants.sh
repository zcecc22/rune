#!/usr/bin/env bash
set -euo pipefail

repo=$(mktemp -d)
trap 'rm -rf "$repo"' EXIT
check="$PWD/tools/check-invariants.sh"
cd "$repo"
src=app/src/main/java
mkdir -p $src app/src/main/res/values
echo 'dependencies { }' > app/build.gradle.kts
echo 'google()' > settings.gradle.kts

# expect STATUS WHAT FILE TEXT: runs the checks with TEXT in FILE, then puts FILE back.
expect() {
    local want=$1 what=$2 file=$3 text=$4 got=0 before=
    [[ ! -e $file ]] || before=$(cat "$file")
    printf '%s\n' "$text" > "$file"
    "$check" > /dev/null 2>&1 || got=$?
    if [[ -n $before ]]; then echo "$before" > "$file"; else rm "$file"; fi
    [[ $got == "$want" ]] || { echo "FAIL: $what (want $want, got $got)" >&2; exit 1; }
    echo "ok: $what"
}

expect 0 "clean tree" $src/A.kt 'class A'
expect 1 "a permission" app/src/main/AndroidManifest.xml '<uses-permission android:name="android.permission.VIBRATE" />'
expect 1 "a launcher activity" app/src/main/AndroidManifest.xml '<category android:name="android.intent.category.LAUNCHER" />'
expect 1 "networking" $src/A.kt 'import java.net.URL'
expect 0 "networking in a comment" $src/A.kt ' * never java.net.URL'
expect 1 "logging" $src/A.kt '    Log.d("typed", text)'
expect 1 "writing a file" $src/A.kt 'context.openFileOutput("typed", 0)'
expect 1 "a database" $src/A.kt 'class A : SQLiteOpenHelper()'
expect 1 "preferences elsewhere" $src/A.kt 'val saved: SharedPreferences'
expect 0 "preferences in Settings.kt" $src/Settings.kt 'val saved: SharedPreferences'
expect 1 "a colour in code" $src/A.kt 'val ink = 0xFF103C48.toInt()'
expect 0 "a colour in Selenized.kt" $src/Selenized.kt 'const val BG_0 = 0xFF103C48.toInt()'
expect 1 "a colour in XML" app/src/main/res/a.xml 'android:fillColor="#103C48"'
expect 0 "a white icon" app/src/main/res/a.xml 'android:fillColor="#FFF"'
expect 0 "a colour in colors.xml" app/src/main/res/values/colors.xml '<color name="bg_0">#103C48</color>'
expect 1 "a dependency" app/build.gradle.kts '    implementation(libs.androidx.core)'
expect 0 "a test dependency" app/build.gradle.kts '    testImplementation(libs.junit)'
expect 1 "JitPack" settings.gradle.kts 'maven("https://jitpack.io")'
expect 1 "native code" app/src/main/a.cpp 'int main() {}'
echo "all tests passed"
