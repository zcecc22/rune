# CLAUDE.md

## What this is
**Rune Board** (`xyz.frentzel.rune`): a minimal, Selenized Dark Android keyboard without suggestions or
correction, forked from [HeliBoard](https://github.com/HeliBorg/HeliBoard) `v4.2`. GPLv3. The companion of
Caret (`../caret`): same palette, build, CI and release rules. The branch is `main`. Remotes: `github`
(`git@github.com:zcecc22/rune.git`, runs CI and releases) and `origin` (the user's own git server).
**Never push to upstream HeliBoard.**
The full name is "Rune Board" (the user's call, 2026-12-31): titles, the app's label, release titles.
"Rune" in running text after that; `rune` in the package, repository and build properties.

The README and `NOTICE` credit HeliBoard, OpenBoard and AOSP, say Rune is not affiliated with them, and say in
one line that it is developed with the help of an AI coding assistant. Keep `NOTICE`'s list matching what ships.

## Commit policy
- Never `git commit`, `git push`, `git tag`. The user signs commits with a YubiKey and says when.
- Leave changes in the working tree. When asked, propose conventional-commit messages
  (`feat(scope): ...`, `fix(...)`, `refactor(...)`, `chore(...)`).

## Build
- `ANDROID_HOME=/opt/android-sdk`, JDK 21, platform `android-37.2`, build-tools `37.0.0`. No NDK.
- Gate, run after every change set:

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug && tools/check-invariants.sh
```

- Release R8 check: `./gradlew assembleRelease -Prune.allowDebugSignedRelease=true` (local only).
- Reproducible build: `tools/reproduce.sh X.Y.Z` (a release) or `--twice` (the current commit, committed files only).
- `RenderTest` and `AppTest` write pictures of the keyboard and settings to `app/build/screenshots`: look at
  them after changing how something is drawn.
- No adb/device on this machine: say in the report what still needs a device, and list it under Open checks.
- `tools/device-tests.sh` types on the shrunk build in CI's `device` job, emulator only.
  `app/src/androidTest` is Java, with no test library and none of Rune's classes: it runs inside the shrunk app.
- The local SDK's binaries aren't executable for this user: run apksigner as
  `java -jar /opt/android-sdk/build-tools/37.0.0/lib/apksigner.jar`.
- Workflow actions are pinned to commit SHAs, with the tag in a comment.

## The code
`app/src/main/java/xyz/frentzel/rune`:
- `Layouts` (every key, row by row), `Key` (what a key is), `Keyboard` (`Metrics`: sizes and places), `Field` (what the app
  says about its text field).
- `KeyboardView` draws everything in one view that fills the window; `RuneService.onComputeInsets` gives
  the part above the keys back to the app. `PopupPanel` is the long-press panel.
- `Touches` turns fingers into key presses, `ShiftState` decides the page and capitals, `Editor` writes to the app.
- `Aim` decides which of two letters a tap near their border means, from the user's aim, `Words` (the English list, made by
  `tools/words.py`) and `OwnWords`. `Touches` asks it when a finger comes down.
- `RuneService` joins them. `Settings` and `SettingsActivity` are the four switches, and `Settings` saves what `Aim` learned.

HeliBoard's code was ported, not pruned: `git show 0c60dffb:PATH` (HeliBoard v4.2, in this history) has the original. Files derived from it carry AOSP's and HeliBoard's copyright: keep those headers.

## Releases
- `.github/workflows/release.yml` runs on a pushed `vMAJOR.MINOR.PATCH` tag. The version comes only from the tag,
  via `-Prune.versionName`. Never hard-code versionName/versionCode. `0.x` tags publish as prereleases.
- Two jobs: `build` (no secrets, read only) and `publish` (signs, attests, releases). Never give `build` a secret or
  write access. Tags must be signed by a key in `.github/release-signers`.
- Never create or push a tag unless the user asks. Before every pre-release, do a deep bug search first.
- The signing key is the user's, made with `tools/gen-signing-key.sh`. Never read its password file or print
  secret values. HeliBoard's tags are not in this clone: never fetch them, they would look like Rune's versions.

## Invariants
`tools/check-invariants.sh` enforces most of these.
- No permissions, and no launcher activity (Android would add a drawer icon).
- Nothing typed is logged. `Settings.kt` alone saves anything: four switches, the user's aim and their own words (the user's
  call, 2026-12-31). Never learn in password fields or where the app forbids it. Keep `PRIVACY.md` true.
- `Aim` acts only as a letter is tapped: nothing typed is ever changed or suggested. The middle half of a letter always types it,
  and only letters in a row share a border. It must work in Caret, whose terminal is a visible password field. `AimTest`
  simulates thumbs: any change to its numbers must keep making fewer mistakes there, in English and in shell commands.
- No dependencies in the app but Kotlin's standard library. Ask the user before adding one.
- Colours come from `Selenized.kt`; `res/values/colors.xml` copies what XML needs (`SelenizedTest` compares them).
- The letter and symbol pages follow the iPhone's (the user's call and screenshots, 2026-12-31): no hints on the letters,
  no comma or period beside the space bar except in address fields. `LayoutsTest` spells the pages out, and checks that
  every printable ASCII character can be typed (the backtick is under `'`). All keys are rounded rectangles, `'` goes
  back to letters, and the accents are the iPhone's, the likeliest first (it opens under the finger). The README's "Typing"
  section describes all this: keep it matching.
- Row heights and the letters' places are frozen at HeliBoard v4.2's defaults: Caret's Key Row continues them. `LayoutsTest`
  compares them, and the number and phone pads, with `app/src/test/resources/heliboard-keys.txt`, recorded from HeliBoard's own code.
- Less is more. Removed on purpose, don't bring back without asking (the user's calls, 2026-12-31): suggestions, predictions,
  auto-correction, spell checker, personal dictionary, double space for a period, emoji, the strip and
  toolbar, clipboard history, gesture typing, swipes on space and delete, one-handed, floating and split modes, number row,
  resizing, themes, light mode, other languages, TalkBack support, inline autofill, sliders for volume, vibration or delay.
- Dependency verification is on (`gradle/verification-metadata.xml`, SHA-256). Any change to build tools or test libraries
  regenerates it after `./gradlew clean`, from an empty Gradle home (a task that is up to date records nothing): `GRADLE_USER_HOME=$(mktemp -d) ./gradlew --no-daemon
  --write-verification-metadata sha256 --no-configuration-cache assembleDebug assembleRelease testDebugUnitTest lintDebug
  :app:compileDebugAndroidTestJavaWithJavac -Prune.allowDebugSignedRelease=true`. Then the same
  command once more without `--no-configuration-cache`, which adds the files only that cache asks for. Review the diff,
  and build a clean copy from another empty Gradle home to confirm.
- Lint runs with `warningsAsErrors` and no baseline: fix findings. Stable dependencies only.

## Open checks (need a phone)
- The iPhone layout under real thumbs: sliding from `.?123` to a symbol, and holding letters for accents.
- Android's back gesture starting on Shift leaves no capitals behind (only simulated in `TypingTest`).
- No icon in the drawer; settings open from Android's keyboard list; vibration and sound.
- Typing before the first unlock after a restart.
- KeePassDX's dropdown at a login field.
- A terminal session in Caret, and Rune's keys lining up under its Key Row, in portrait and landscape.
- The keyboard's ground behind the navigation bar, with gestures and with three buttons, on Android 12 to 14 and 15+.
- No chevron or switch button under the keys with gestures on Android 13+, and the keys clear of the handle
  and of the screen's rounded corners, in portrait and landscape.
- Whether "Adapt to My Typing" really makes fewer typos over some days, in Caret too: simulated thumbs only so far.
- CI's `device` job types on an Android 15 emulator only: other versions and real phones are unproven.
