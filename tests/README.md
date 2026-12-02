# Local verification

These fixtures pin the arm64-v8a/xxxhdpi split set for each version, not all APK variants or device behavior.

| Version (build code) | Readiness target (DEX, zero-based index) | Profile DEX / methods | Energy required-field helper |
|---|---|---|---|
| 6.107.4 (2510) | `Leol;->a()Z` (`classes6.dex`, 5) | 10 / 69,776 | `nxq.P` |
| 6.104.5 (2494) | `Lf7l;->a()Z` (`classes5.dex`, 4) | 9 / 66,340 | `nvi.k0` |

`VerifyDuolingo` uses installed JADX dexlib and cached Android apksig. Preflight pins the archive, split hashes and original signer, then checks DEX integrity, original targets/headers (including zero tries), readiness references/branches and the two exact callers, and validates the original profiles. Output verification allows only `classes.dex`, that version's readiness DEX and the verified profile paths to change; it checks the raw edits, callers, other payloads and signed splits. `verify_energy.py` models 5,120 inputs using fresh JADX fallback output; do not run it with `-O`.

## Offline preflight (from `my-patches/`)

```sh
set -eu
ROOT="$PWD"
VERSION=6.107.4
XAPK="$ROOT/../Duolingo_+Learn+Languages_6.107.4_APKPure.xapk"
XAPK_SHA=95a1ad74eb7beea826efa219dc3b166dc53fb1172bf0206150c9e6c411d886ef
# For 6.104.5, set VERSION=6.104.5, XAPK to the matching build 2494 archive,
# and XAPK_SHA=88ffdaa3156e996bf32e94a3529ad91af16834c666dd739aa25a69b6a1cb6f36.
RUN=$(mktemp -d "/tmp/duolingo-$VERSION-verify.XXXXXX")
INPUT="$RUN/original"
mkdir "$INPUT"
printf '%s  %s\n' "$XAPK_SHA" "$XAPK" | shasum -a 256 -c -
unzip -q "$XAPK" com.duolingo.apk config.arm64_v8a.apk config.xxxhdpi.apk -d "$INPUT"
JAVA17="$HOME/.sdkman/candidates/java/17.0.15-tem"
DEXLIB=/opt/homebrew/Cellar/jadx/1.5.6/libexec/lib/jadx-1.5.6-all.jar
APKSIG="$HOME/.gradle/caches/modules-2/files-2.1/com.android.tools.build/apksig/9.4.1/4b5fb2950c949258167c18b868e66d7a6f49ec3a/apksig-9.4.1.jar"
CP="$RUN:$DEXLIB:$APKSIG"
"$JAVA17/bin/javac" -cp "$DEXLIB:$APKSIG" -d "$RUN" tests/VerifyDuolingo.java
verify() { "$JAVA17/bin/java" -Xmx3g -cp "$CP" VerifyDuolingo "$VERSION" "$@"; }
verify preflight "$XAPK" "$INPUT"
```

## Compile, build and patch without replacing existing artifacts

Run in the same shell. Use only a locally cached Gradle 9.8.0 wrapper distribution and dependencies: `--offline` does not prevent the wrapper from downloading Gradle itself if the distribution is missing. Copy the sources into the fresh directory so neither a compile nor a bundle build overwrites the existing build artifacts.

```sh
mkdir "$RUN/workspace"
( tar -cf - apps/example/patch/src gradle gradlew settings.gradle.kts manifest.toml ) |
  tar -xf - -C "$RUN/workspace"
( cd "$RUN/workspace"
  JAVA_HOME="$JAVA17" ANDROID_HOME="$HOME/Library/Android/sdk" \
    ./gradlew --offline --no-daemon :apps:example:patch:compileKotlin
)
```

Check both compiled mappings without the native engine, using the same cached SDK and Kotlin stdlib as the compiler:

```sh
CACHE="$HOME/.gradle/caches/modules-2/files-2.1"
SDK=$(find "$CACHE/app.reseam/reseam-patch-sdk/0.39.1" -name '*.jar')
STDLIB=$(find "$CACHE/org.jetbrains.kotlin/kotlin-stdlib/2.4.20" -name '*.jar')
PATCH_CP="$CP:$RUN/workspace/apps/example/patch/build/classes/kotlin/main:$SDK:$STDLIB"
"$JAVA17/bin/javac" -cp "$PATCH_CP" -d "$RUN" tests/VerifyPatchMappings.java
"$JAVA17/bin/java" -cp "$PATCH_CP" VerifyPatchMappings
```

Use the locally built Reseam 0.39.1 CLI (see below) or another verified 0.39.1 build. Stop if unavailable. Set `CLI` to its absolute path. The package key/cert below are the existing Android identity; the bundle publisher key is separate. Neither should be replaced. Do not install or publish as part of this verification.

```sh
: "${CLI:?Set CLI to the absolute path of an installed Reseam 0.39.1}"
[ "$("$CLI" --version)" = 'reseam 0.39.1' ]
export JAVA_HOME="$JAVA17"
APKKEY="$ROOT/../patched/reseam.pk8"
APKCERT="$ROOT/../patched/reseam.der"
PUB=ad1ecee86cfe34a5449036141d8aaef54cfaf370bea845234096bc588a61367e
BUNDLE="$RUN/workspace/build/reseam/duolingo-patches.reseam"
( cd "$RUN/workspace"
  JAVA_HOME="$JAVA17" ANDROID_HOME="$HOME/Library/Android/sdk" \
    RESEAM_BUNDLE_KEY="$HOME/.reseam/bundle-signing.key" RESEAM_BIN="$CLI" \
    ./gradlew --offline --no-daemon bundle -PreleaseTag=v0.1.1
)
"$CLI" bundle list "$BUNDLE" --trust "$PUB" --verbose
"$CLI" patch "$INPUT/com.duolingo.apk" --split "$INPUT/config.arm64_v8a.apk" \
  --split "$INPUT/config.xxxhdpi.apk" --bundle "$BUNDLE" --trust "$PUB" --preset none \
  --enable app.example.patches.energyPatch --enable app.example.patches.interstitialPatch \
  --key "$APKKEY" --cert "$APKCERT" --output-dir "$RUN/patched"
verify output "$INPUT" "$RUN/patched" "$APKCERT"
```

Run the full recipe separately on both originals to regress both mappings. In particular, `verify output` requires the false-return stub in the version's exact method and DEX, both callers unchanged, and the other DEX (classes5 vs. classes6) byte-identical. An opposite-version preflight must fail at `archive hash` rather than silently accepting a different fixture.

## Energy model and guard/branch negatives

```sh
JAVA_HOME="$HOME/.sdkman/candidates/java/21.0.6-amzn" jadx -r -m fallback \
  --single-class com.duolingo.core.energy.models.EnergyConfig \
  --single-class-output "$RUN/EnergyConfig.original.java" "$INPUT/com.duolingo.apk"
JAVA_HOME="$HOME/.sdkman/candidates/java/21.0.6-amzn" jadx -r -m fallback \
  --single-class com.duolingo.core.energy.models.EnergyConfig \
  --single-class-output "$RUN/EnergyConfig.patched.java" "$RUN/patched/com.duolingo.apk"
python3 tests/verify_energy.py "$VERSION" "$RUN/EnergyConfig.original.java" "$RUN/EnergyConfig.patched.java"
for kind in energy-mask interstitial-registers; do
  verify mutate "$INPUT/com.duolingo.apk" "$kind" "$RUN/$kind.apk"
  if [ "$kind" = energy-mask ]; then
    patch=energyPatch; reason='EnergyPatch.kt:53'
  else
    patch=interstitialPatch; reason='Unexpected readiness method header'
  fi
  if "$CLI" patch "$RUN/$kind.apk" --bundle "$BUNDLE" --trust "$PUB" --preset none \
    --enable "app.example.patches.$patch" --key "$APKKEY" --cert "$APKCERT" \
    --output "$RUN/$kind-output.apk" >"$RUN/$kind.log" 2>&1; then echo 'unexpected success'; exit 1; fi
  grep -F "$reason" "$RUN/$kind.log"
  test ! -e "$RUN/$kind-output.apk"
done
verify mutate "$RUN/patched/com.duolingo.apk" energy-branch "$RUN/energy-branch.apk"
if verify raw "$INPUT/com.duolingo.apk" "$RUN/energy-branch.apk" >"$RUN/energy-branch.log" 2>&1; then echo 'unexpected success'; exit 1; fi
grep -F 'ordinary branch/instruction mismatch' "$RUN/energy-branch.log"
```

`mutate` refuses an existing destination and repairs DEX SHA-1/Adler32 when editing DEX. Fixtures are deliberately unsigned/invalidly signed and must not be installed. The guard checks require the indicated guard failure and no output, not merely any failure.

## Six profile negative tests

Use fresh fixtures from the current version's signed patch run. Each must fail for the specified reason:

```sh
for spec in 'profile-container|profile section bounds' 'profile-checksum|profile DEX CRC32' \
  'profile-identity|embedded profile method identity mismatch' 'profile-flags|embedded profile method flags mismatch' \
  'profile-mapping|metadata class mapping' 'profile-key|installed DEX key'; do
  kind=${spec%%|*}; reason=${spec#*|}
  verify mutate "$RUN/patched/com.duolingo.apk" "$kind" "$RUN/$kind.apk"
  if verify profiles "$INPUT/com.duolingo.apk" "$RUN/$kind.apk" >"$RUN/$kind.log" 2>&1; then echo 'unexpected success'; exit 1; fi
  grep -F "$reason" "$RUN/$kind.log"
done
```

## Updating fixture pins

Verify the downloaded archive and split signatures first. Check both raw EnergyConfig constructors against every existing guard. Inspect the new readiness DEX index, ordered references and exact callers before adding a version mapping. Parse the original profiles for membership and method counts, check the required-field helper in fresh JADX fallback output, and pin the new hashes and expectations separately from older inputs. Rerun preflight, patch/output checks, model and negatives for each retained version; never infer a patched result from the original DEX scan alone.

Select the correct fixture when reproducing these checks: selecting 6.104.5 for the 6.107.4 archive was rejected at `archive hash`.

## 6.107.4 / 0.39.1 verified outputs

The macOS CLI was built separately in `../tooling/reseam-0.39.1/source` (paths here are relative to `my-patches/`). The installed 0.28.0 CLI was unchanged. For a fresh build, run from the outer workspace where `tooling/reseam-0.39.1` does not already exist:

```sh
set -eu
mkdir -p tooling
mkdir tooling/reseam-0.39.1
cd tooling/reseam-0.39.1
git clone --depth 1 --branch v0.39.1 https://git.reseam.app/reseam/reseam.git source
cd source
test "$(git rev-parse HEAD)" = a47961c6261a7cf61b56d11dbb0b22efd643310e
export PATH="$HOME/.cargo/bin:$PATH"
export JAVA_HOME="$HOME/.sdkman/candidates/java/17.0.15-tem"
export ANDROID_HOME="$HOME/Library/Android/sdk"
# Uses the pinned Rust 1.98.1 toolchain and the existing boltffi_cli 0.31.0.
test "$(boltffi --version)" = 'boltffi 0.31.0'
cargo xtask regen patch-api
cargo xtask runtime
cargo build --release -p reseam-cli
test "$(target/release/reseam --version)" = 'reseam 0.39.1'
```

Set `CLI` to the absolute path of that `target/release/reseam`. The recipe above passed for 6.107.4 (2510): preflight, offline compilation, both compiled mappings, trusted two-patch bundle, raw DEX, 10 profile DEX and 69,776 method identities/flags, three output signatures and unchanged non-target payloads. Fresh JADX fallback passed the 5,120-case model. Both engine guards rejected the mutated originals without output. The changed-branch fixture and all six profile negatives failed for their expected reasons.

Signed base, arm64-v8a and xxxhdpi APKs are in `../patched-6.107.4/`. Copies matched byte-for-byte (`cmp`), passed `shasum -a 256 -c SHA256SUMS` in that directory, and passed `VerifyDuolingo 6.107.4 output` again against the existing `patched/reseam.der` identity (outer-workspace relative). The local unpublished bundle and verification logs are in `../tooling/reseam-0.39.1/duolingo-6.107.4/`. Bundle SHA-256: `0360ad7356389007a10b1471002461a80583cd6a0a04b9b8f69a934d4ada4bb2`. The fresh run and deliberately invalid negative APKs remain in a separate temporary directory.

No installation, update, ART/device behavior or server behavior was tested. The pinned 6.104.5 original was unavailable for a fresh patch regression. Its compiled mapping passed and its historical results follow.

## Historical 6.104.5 outputs and fixtures (no build or signing)

The paths below are distinct: `INPUT` contains the original splits, `PATCHED` contains the signed output splits, and `FIX` contains the compiled verifier and six deliberately invalid unsigned fixtures. These commands use the historical `Verify61045` class saved in `FIX` and work while the temporary files remain present. Do not mix these files with the 6.107.4 fixture.

```sh
set -eu
export JAVA_HOME="$HOME/.sdkman/candidates/java/17.0.15-tem"
DEXLIB=/opt/homebrew/Cellar/jadx/1.5.6/libexec/lib/jadx-1.5.6-all.jar
APKSIG="$HOME/.gradle/caches/modules-2/files-2.1/com.android.tools.build/apksig/9.4.1/4b5fb2950c949258167c18b868e66d7a6f49ec3a/apksig-9.4.1.jar"
: "${FIX:?Set FIX to the saved historical verifier and fixture directory}"
: "${INPUT:?Set INPUT to the original 6.104.5 split directory}"
: "${PATCHED:?Set PATCHED to the signed 6.104.5 split directory}"
CERT=../patched/reseam.der
CP="$FIX:$DEXLIB:$APKSIG"
"$JAVA_HOME/bin/java" -Xmx4g -cp "$CP" Verify61045 profiles "$INPUT/com.duolingo.apk" "$PATCHED/com.duolingo.apk"
"$JAVA_HOME/bin/java" -Xmx4g -cp "$CP" Verify61045 output "$INPUT" "$PATCHED" "$CERT"
for spec in 'profile-container|profile section bounds' 'profile-checksum|profile DEX CRC32' \
  'profile-identity|embedded profile method identity mismatch' 'profile-flags|embedded profile method flags mismatch' \
  'profile-mapping|metadata class mapping' 'profile-key|installed DEX key'; do
  kind=${spec%%|*}; reason=${spec#*|}
  if result=$("$JAVA_HOME/bin/java" -Xmx4g -cp "$CP" Verify61045 profiles "$INPUT/com.duolingo.apk" "$FIX/$kind.apk" 2>&1); then
    echo "unexpected success: $kind"; exit 1
  fi
  printf '%s\n' "$result" | grep -F "$reason"
done
```

The six existing fixture paths are `$FIX/profile-container.apk`, `$FIX/profile-checksum.apk`, `$FIX/profile-identity.apk`, `$FIX/profile-flags.apk`, `$FIX/profile-mapping.apk`, and `$FIX/profile-key.apk`. They are negative fixtures, not installable outputs.

## Historical 6.104.5 / 0.39.1 results

Bundle: `build/reseam/duolingo-patches.reseam`, SHA-256 `9a60f6679046fdd908f093d92daa2ebfce8e725c0ff4e67f0591773abc09ca18`. Trusted catalog reports engine 0.39.1, version 0.1.1, the same publisher and exactly two patches. Preflight, raw checks on both old and new output, profiles, complete output verification, 5,120-case model, three guard/branch negatives and six profile negatives passed. Old/new fallback EnergyConfig and f7l output is identical. Wrong-trust patching and tampered-payload patching were rejected; catalog listing alone did not detect the payload tamper, so do not treat listing as payload validation. Kotlin LSP lacked the Reseam and standard library classpath; Gradle compilation succeeded.

The official release offers Linux/Windows binaries but no macOS binary or release assets/checksums. The local macOS CLI was built separately from official tag v0.39.1 commit `a47961c6261a7cf61b56d11dbb0b22efd643310e` using the pinned Rust 1.98.1 and BoltFFI 0.31.0; the 0.28.0 CLI was not replaced. Phone behavior and update acceptance remain untested.

## Historical 6.104.5 / 0.28.0 results

Bundle SHA-256: `ec747882a0718660f7366e3d6d3e18941a4f7ec3f890997db4656a4236b541ad`.

Preflight, trusted two-patch bundle listing, three output signatures, raw DEX, independent profiles and strict output checks **PASS**. Profile checks compare nine referenced DEX and 66,340 method identities/flags across original v010/v002, patched v010/v002 and patched v015; the 10 root DEX entries and one nested `assets/audience_network/classes.dex` in each base APK pass integrity checks (11 total per APK). Nine of the root DEX entries are profile-referenced. The remaining 18,234 base and 171 split non-signing payloads are byte-identical. Only the two DEX entries and three individually verified profile paths differ as approved. The 5,120-case model and all three original guard/branch negatives pass. All six profile negatives fail for their indicated reasons. Wrong-trust patching and a tampered bundle are rejected. Note that listing with a wrong trust key returns success but labels the signer **untrusted**.

The v010 profile is regenerated with DEX CRC32 values; v002 metadata and v015 embedded profile are validated against dexlib identities and original semantics. These checks do not establish ART runtime behavior, ad removal or unlimited lessons. Phone acceptance, release and update tests remain pending. Java LSP did not answer; Python LSP was clean. Kotlin LSP has unresolved Reseam/stdlib classpath references despite the successful Gradle build.
