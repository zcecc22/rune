<p align="center">
  <img src="docs/logo.svg" width="112" height="112" alt="Rune Board logo: the rune for R, in cyan on dark teal">
</p>

<h1 align="center">Rune Board</h1>

<p align="center">
  <a href="https://github.com/zcecc22/rune/actions/workflows/ci.yml"><img src="https://github.com/zcecc22/rune/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI status"></a>
  <a href="https://github.com/zcecc22/rune/releases"><img src="https://img.shields.io/github/v/release/zcecc22/rune?include_prereleases&sort=semver&label=release&labelColor=103c48&color=41c7b9" alt="Latest release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/zcecc22/rune?labelColor=103c48&color=4695f7" alt="Licence: GPLv3"></a>
  <img src="https://img.shields.io/badge/Android-12%2B-75b938?labelColor=103c48" alt="Android 12 or later">
</p>

<p align="center"><b>A keyboard for Android that types what you press, and nothing else.</b></p>

Rune Board has no suggestions and corrects nothing you typed. It learns how you type to tell which key
you meant ([how](#fewer-typos)), and asks for no permissions, so it can't reach the network. It is a fork of
[HeliBoard](https://github.com/HeliBorg/HeliBoard) cut down to the keys, in Selenized Dark, and
isn't affiliated with it ([credits](#credits)).

## What it does

- An English (US) QWERTY keyboard with the iPhone's letter and symbol pages, and number and phone pads.
- Hold a letter for its accents, or a symbol for others like it ([how](#typing)).
- Shift, caps lock (tap Shift twice, or hold it) and automatic capitals where the app asks for them.
- Delete that takes a whole character at a time, emoji included, and repeats when held.
- An Enter key that does what the field needs: go, search, send, next, done or a new line.
- Hold the space bar to switch to another keyboard.
- Works before the first unlock after a restart.
- Learns where your thumbs land, so that fewer letters come out wrong. You can turn this off.
- Optional vibration, sound and key popup. These four switches are all the settings there are.

It is made to go with [Caret](https://github.com/zcecc22/caret), an SSH client whose Key Row
continues these keys in the same size and colours.

## Typing

- **Symbols:** `.?123` opens the numbers and punctuation, and `#+=` there the rest. A space or a new line
  after a symbol goes back to letters, and `'` does so at once.
- **One symbol, faster:** slide from `.?123` to the symbol and lift. You are back on letters.
- **Accents:** hold a letter. Lift to type the first one, which opens under your finger (`e` gives `é`),
  or slide to another. Slide off the popup to type nothing.
- **The backtick** is under `'`, the dashes under `-`, other currencies under `$`.
- **Email and web addresses** have `@` or `/`, and `.`, beside the space bar. Hold that `.` for `.com` and others.

## Fewer typos

A tap near the border between two letters could mean either. Rune decides as you tap, and never changes a
letter afterwards:

- **Your aim.** It learns how far beside the letters your thumbs land, in portrait and in landscape.
- **The word so far.** After `qui`, a tap between `c` and `v` is more likely a `c`. Rune looks at a list of
  English words, and at the words and commands you have typed three times or more.
- **The middle half of a key always types that key.** Symbols, the space bar and other keys never move.

This also works in terminals. For it, Rune saves the averages of your aim and up to 1,000 words you typed, on
your phone only. It learns nothing in password fields, in private browsing, or from anything with a digit or
a capital in the middle. **But a terminal doesn't say when it asks for a password:** one made only of small
letters would be saved like any word. "Adapt to My Typing" in the settings turns all of this off and forgets it.

## What it doesn't do

Suggestions, auto-correction, spell checking, gesture typing, emoji, clipboard history,
other languages and layouts, themes, resizing, one-handed or split modes. If you want any of them, use
[HeliBoard](https://github.com/HeliBorg/HeliBoard), which does them well.

**Rune does not work with TalkBack**, Android's screen reader. Blind people can't use it.

## Install

Signed APKs are on [GitHub Releases](https://github.com/zcecc22/rune/releases), for Android 12
(API 31) or later. To get updates, point [Obtainium](https://github.com/ImranR98/Obtainium) at
`https://github.com/zcecc22/rune` and turn on "Include prereleases": 0.x versions are marked as
such on GitHub.

**There is no icon in the app drawer.** Search for "keyboard" in Android's settings, open the list of
on-screen keyboards and turn on Rune Board. Android warns that a keyboard can collect what you type, as
it does for every keyboard. Then pick Rune in any text field with the keyboard button. Rune's own
settings open from the same list.

**Android may block or delay the installation.** Google asks developers to register with their identity,
and phones in some countries refuse apps from those who haven't. Rune isn't registered. You can still
install it with `adb install rune-X.Y.Z.apk` from a computer.

### Check what you install

- **The signature:** each release page lists the signing certificate's SHA-256, which never changes.
  Compare it in [AppVerifier](https://github.com/soupslurpr/AppVerifier) or with
  `apksigner verify --print-certs rune-X.Y.Z.apk`.
- **Where it was built:** `gh attestation verify rune-X.Y.Z.apk -R zcecc22/rune` shows the commit
  and workflow, in a statement signed by GitHub.
- **That it is this source:** `tools/reproduce.sh X.Y.Z` builds the version again on your computer
  and compares it with the published APK, byte for byte except the signature.

## Building

JDK 21 and an Android SDK with platform `android-37.2` and build-tools `37.0.0`.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug && tools/check-invariants.sh
```

The app has no dependencies but Kotlin's standard library. The build tools and test libraries are
checked against `gradle/verification-metadata.xml`. [`docs/RELEASING.md`](docs/RELEASING.md) covers
releases.

## Credits

Rune is [HeliBoard](https://github.com/HeliBorg/HeliBoard) 4.2 with most of it taken away. The
number and phone pads, key sizes, look and feel under the finger are the work of the
[HeliBoard contributors](https://github.com/HeliBorg/HeliBoard/graphs/contributors), of
[OpenBoard](https://github.com/openboard-team/openboard) before them, and of the Android Open Source
Project's keyboard before that. Thank you.

The letter and symbol pages follow the iPhone keyboard's arrangement.

Rune is not affiliated with or endorsed by those projects or Apple. Please report Rune's bugs
[here](https://github.com/zcecc22/rune/issues), not upstream. Rune is developed with the help of an
AI coding assistant.

The colours are [Selenized](https://github.com/jan-warchol/selenized) by Jan Warchoł, the icons
[Material Symbols](https://github.com/google/material-design-icons).

## Licence

GPLv3, see [`LICENSE`](LICENSE). The parts from AOSP are also under the Apache License 2.0, see
[`LICENSE-Apache-2.0`](LICENSE-Apache-2.0). [`NOTICE`](NOTICE) has the attribution.
