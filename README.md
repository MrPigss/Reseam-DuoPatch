# Duolingo patches (experimental)

These patches target only Duolingo **6.107.4**:

- `app.example.patches.energyPatch`: sets constructor current energy to 25.
- `app.example.patches.interstitialPatch`: disables one automatic interstitial readiness decision.

Compatibility metadata checks the version name, not build code or ABI. The verified fixture is build 2510, arm64-v8a/xxxhdpi with base, ABI and density APKs. Version bumps are manual. Neither change proves device behavior: lesson limits and ads require phone testing.

## Build and verification

Use JDK 17, Android SDK Platform 36 (`ANDROID_HOME`), and Reseam CLI and Gradle plugin 1.3.1. Keep the existing publisher key (`~/.reseam/bundle-signing.key`) private. Follow [tests/README.md](tests/README.md) to compile, build and patch in a fresh directory, and verify the expected publisher and APK signer.

In install mode, Reseam 1.3.1 adds a crash-reporting runtime to the base APK, independent of these patches. Local verification pins the added DEX and the changed manifest. The runtime has an on-device handoff to Reseam Manager; what Manager does with reports after the handoff was not verified.

Historical 0.39.1 results and their limits are recorded in [tests/README.md](tests/README.md). Phone acceptance and update testing remain pending.

## Release and phone steps

Repository: https://github.com/MrPigss/Reseam-DuoPatch

Reseam Manager can use the latest published patch source:
- Index: https://github.com/MrPigss/Reseam-DuoPatch/releases/latest/download/patches.json
- [Add to Reseam Manager](https://reseam.app/add/?url=https%3A%2F%2Fgithub.com%2FMrPigss%2FReseam-DuoPatch%2Freleases%2Flatest%2Fdownload%2Fpatches.json)

After completing local verification, audit tracked files for secrets and binaries. Set `BUNDLE_SIGNING_KEY_B64` privately to the base64-encoded **same** publisher key (base64 is not encryption). The existing tag-triggered workflow can publish the bundle and `patches.json`. Compare its public key with the expected publisher key in [tests/README.md](tests/README.md) before trusting it in Manager. Test installation, lesson limits, ads, login, results, restart and sync on the phone, noting subscription status; test updates separately.

The [release workflow](.github/workflows/release.yml) follows the official template: it downloads the Linux x64 CLI matching the Gradle plugin pin and checks its version before installing the signing key. If you override the default GitHub runner, provide Android SDK Platform 36 and set `ANDROID_HOME`. Users on Reseam 0.39.x must update before using the new bundle.

The bundle publisher key and APK signing key are different identities. A store-signed installation normally cannot be replaced by a differently signed APK, and Manager may use a different APK identity from the CLI. Sync progress and understand local-data loss before any uninstall; never uninstall automatically.

## License

AGPL-3.0-or-later, with additional terms under section 7 in [NOTICE](NOTICE).
