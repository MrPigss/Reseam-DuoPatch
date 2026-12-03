# Duolingo patches (experimental)

These patches target Duolingo **6.104.5** and **6.107.4**:

- `app.example.patches.energyPatch`: sets constructor current energy to 25.
- `app.example.patches.interstitialPatch`: disables one automatic interstitial readiness decision.

Compatibility metadata checks the version name, not build code or ABI. The inspected variants are builds 2494 and 2510, both arm64-v8a/xxxhdpi with base, ABI and density APKs. Neither change proves device behavior: lesson limits and ads require phone testing.

## Build and verification

Use JDK 17, Android SDK, and Reseam CLI and Gradle plugin 0.39.1. Keep the existing publisher key (`~/.reseam/bundle-signing.key`) private. Follow [tests/README.md](tests/README.md) to compile, build and patch offline in a fresh directory, verify the expected publisher and APK signer, and check both versions.

Duolingo 6.107.4 was patched and signed locally with engine 0.39.1. Raw DEX, profile, signature, payload, energy model and negative checks passed. Both compiled version mappings passed; 6.104.5 was verified end to end with the earlier bundle but was not rerun with this update. Phone acceptance and update testing remain pending.

## Release and phone steps

Repository: https://github.com/MrPigss/Reseam-DuoPatch

Reseam Manager can use the latest published patch source:
- Index: https://github.com/MrPigss/Reseam-DuoPatch/releases/latest/download/patches.json
- [Add to Reseam Manager](https://reseam.app/add/?url=https%3A%2F%2Fgithub.com%2FMrPigss%2FReseam-DuoPatch%2Freleases%2Flatest%2Fdownload%2Fpatches.json)

After completing local verification, audit tracked files for secrets and binaries. Set `BUNDLE_SIGNING_KEY_B64` privately to the base64-encoded **same** publisher key (base64 is not encryption). The existing tag-triggered workflow can publish the bundle and `patches.json`. Compare its public key with the expected publisher key in [tests/README.md](tests/README.md) before trusting it in Manager. Test installation, lesson limits, ads, login, results, restart and sync on the phone, noting subscription status; test updates separately.

The [release workflow](.github/workflows/release.yml) builds the Linux CLI from
pinned Reseam 0.39.1 source because its binary download is unavailable. The
build uses Rust 1.98.1, BoltFFI 0.31.0, JDK 17 and Android SDK platform 36.

The bundle publisher key and APK signing key are different identities. A store-signed installation normally cannot be replaced by a differently signed APK, and Manager may use a different APK identity from the CLI. Sync progress and understand local-data loss before any uninstall; never uninstall automatically.

## License

AGPL-3.0-or-later, with additional terms under section 7 in [NOTICE](NOTICE).
