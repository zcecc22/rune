# Releasing Rune

Releases are built, signed and published by GitHub Actions
([`.github/workflows/release.yml`](../.github/workflows/release.yml)) when a signed version tag is
pushed to GitHub.

```sh
git tag -s v0.1.0 -m "Rune 0.1.0"
git push github v0.1.0
```

Push `main` first and wait for CI to pass on the commit, the emulator job included: a tag can't be
moved, and the release workflow doesn't type on an emulator.

## Before the first release

1. Create the repository on GitHub and push `main`.
2. Run `tools/gen-signing-key.sh` and add the secrets and the variable it prints to the repository.
3. Back up `~/.local/share/rune-signing/`.
4. Add a repository rule that stops `v*` tags from being moved or deleted.

## What the workflow does

Two jobs. `build` runs Gradle, the dependencies and the tests, and has no secrets and no write
access. `publish` has both, and runs only `apksigner`, `gh`, GitHub's own actions and scripts from
`tools/`.

`build`:

1. Checks that the tag is `vMAJOR.MINOR.PATCH` (a `0.x` version is published as a prerelease) and
   signed by a key in [`.github/release-signers`](../.github/release-signers). To sign tags with
   another key, add its public half there first.
2. Runs the invariant check, the unit tests and lint. Every dependency is checked against
   `gradle/verification-metadata.xml` on the way; a missing or wrong checksum stops the release.
3. Builds the APK, unsigned, with `-Prune.versionName=0.1.0`. The versionCode comes from the tag:
   `major*1000000 + minor*1000 + patch`. Nothing in the repository holds a version; local builds
   are `0.1.0-dev`.

`publish`:

4. Signs the APK with the key in the `RUNE_RELEASE_*` repository secrets, checks that signing
   changed nothing else, and checks the certificate against the `RUNE_CERT_SHA256` repository
   variable, so a wrong key fails the release instead of shipping. (Without the variable it only
   warns.)
5. Has GitHub attest which commit and workflow built it.
6. Publishes `rune-0.1.0.apk` and its `.sha256` on the release page, with GitHub's generated
   notes, the certificate fingerprint and how to check the APK.

A release that failed is fixed under the next version number.

## Checking a release

`tools/reproduce.sh 0.1.0` builds the tag again and compares it with the published APK. It needs the
same JDK and SDK versions as CI. CI's `reproducible` job builds every push twice, in different
folders, repeats the shrinking step (R8) five times, and fails if any differ.

## The signing key

`tools/gen-signing-key.sh` creates the key once and prints what to add to the repository:

| Name | Kind |
|---|---|
| `RUNE_RELEASE_KEYSTORE_BASE64` | secret: the keystore, base64 |
| `RUNE_RELEASE_STORE_PASSWORD` | secret |
| `RUNE_RELEASE_KEY_ALIAS` | secret |
| `RUNE_RELEASE_KEY_PASSWORD` | secret |
| `RUNE_CERT_SHA256` | variable: the certificate's SHA-256 |

The key must never change once a release is out: Android refuses to update an app signed with a
different key.

## Building a release locally

A local release build reads `RUNE_RELEASE_STORE_FILE`, `RUNE_RELEASE_STORE_PASSWORD`,
`RUNE_RELEASE_KEY_ALIAS` and `RUNE_RELEASE_KEY_PASSWORD` from the environment or
`~/.gradle/gradle.properties`. To check R8 without the key, sign with the debug key instead; such
an APK is for local checks only and must never be distributed:

```sh
./gradlew assembleRelease -Prune.allowDebugSignedRelease=true
```
