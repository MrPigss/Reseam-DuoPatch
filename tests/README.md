# Local verification

This fixture pins the arm64-v8a/xxxhdpi split set for Duolingo 6.107.4, not all APK variants or device behavior.

| Version (build code) | Readiness target (DEX, zero-based index) | Profile DEX / methods | Energy required-field helper |
|---|---|---|---|
| 6.107.4 (2510) | `Leol;->a()Z` (`classes6.dex`, 5) | 10 / 69,776 | `nxq.P` |

`VerifyDuolingo` uses installed JADX dexlib and cached Android apksig. Preflight pins the archive, split hashes and original signer, then checks DEX integrity, original targets/headers (including zero tries), readiness references/branches and the two exact callers, and validates the original profiles. Output verification checks the raw edits in `classes.dex` and the readiness DEX (`classes6.dex`), the callers, the profiles and the signatures on all three APKs. Apart from those edits and the two runtime pins below, it requires the original payload inventory and bytes. `verify_energy.py` models 5,120 inputs using fresh JADX fallback output; do not run it with `-O`.

## Offline preflight (from `my-patches/`)

```sh
set -eu
ROOT="$PWD"
XAPK="$ROOT/../Duolingo_+Learn+Languages_6.107.4_APKPure.xapk"
XAPK_SHA=95a1ad74eb7beea826efa219dc3b166dc53fb1172bf0206150c9e6c411d886ef
RUN=$(mktemp -d "/tmp/duolingo-6.107.4-verify.XXXXXX")
INPUT="$RUN/original"
mkdir "$INPUT"
printf '%s  %s\n' "$XAPK_SHA" "$XAPK" | shasum -a 256 -c -
unzip -q "$XAPK" com.duolingo.apk config.arm64_v8a.apk config.xxxhdpi.apk -d "$INPUT"
: "${JAVA17:?Set JAVA17 to the JDK 17 directory}"
: "${DEXLIB:?Set DEXLIB to the JADX 1.5.6 all-in-one JAR}"
: "${APKSIG:?Set APKSIG to the Android apksig 9.4.1 JAR}"
CP="$RUN:$DEXLIB:$APKSIG"
"$JAVA17/bin/javac" -cp "$DEXLIB:$APKSIG" -d "$RUN" tests/VerifyDuolingo.java
verify() { "$JAVA17/bin/java" -Xmx3g -cp "$CP" VerifyDuolingo "$@"; }
verify preflight "$XAPK" "$INPUT"
```

## Compile, build and patch without replacing existing artifacts

Run in the same shell. Use the published Reseam 1.3.1 plugin and SDK; add `--offline` only after the wrapper distribution and dependencies are cached. Build in a fresh workspace to preserve existing artifacts.

```sh
unset RESEAM_WORKSPACE RELEASE_TOKEN
export JAVA_HOME="$JAVA17"
export ANDROID_HOME="${ANDROID_HOME:?Set ANDROID_HOME to the SDK with Android Platform 36}"
mkdir "$RUN/workspace"
( tar -cf - apps/example/patch/build.gradle.kts apps/example/patch/src gradle gradlew settings.gradle.kts manifest.toml ) |
  tar -xf - -C "$RUN/workspace"

# Get the exact SDK and Kotlin stdlib selected by Gradle.
cat > "$RUN/classpath.gradle" <<'EOF'
gradle.beforeProject { p ->
    if (p.path == ':apps:example:patch') {
        p.tasks.register('printCompileClasspath') {
            doLast { println p.configurations.getByName('compileClasspath').asPath }
        }
    }
}
EOF
( cd "$RUN/workspace"
  ./gradlew --no-daemon :apps:example:patch:compileKotlin
  ./gradlew --no-daemon -q -I "$RUN/classpath.gradle" :apps:example:patch:printCompileClasspath > "$RUN/compile-classpath"
)
PATCH_CP="$CP:$RUN/workspace/apps/example/patch/build/classes/kotlin/main:$(cat "$RUN/compile-classpath")"
"$JAVA17/bin/javac" -cp "$PATCH_CP" -d "$RUN" tests/VerifyPatchMappings.java
"$JAVA17/bin/java" -cp "$PATCH_CP" VerifyPatchMappings
```

For the signed run, use the official Linux x64 CLI matching the plugin pin. Run it in a Linux x64 environment, not directly on macOS. Check the version before using either signing key. The bundle publisher and APK signer are different existing identities; do not replace them. Do not install or publish during verification.

```sh
CLI="$RUN/reseam"
version=$(sed -n 's/.*id("app.reseam.workspace") version "\(.*\)".*/\1/p' settings.gradle.kts)
curl -fsSL -o "$CLI" "https://cdn.reseam.app/engine/v$version/reseam-linux-x64"
chmod +x "$CLI"
cli_version=$("$CLI" --version)
[ "$cli_version" = "reseam $version" ]
APKKEY="$ROOT/../patched/reseam.pk8"
APKCERT="$ROOT/../patched/reseam.der"
PUB=ad1ecee86cfe34a5449036141d8aaef54cfaf370bea845234096bc588a61367e
BUNDLE="$RUN/workspace/build/reseam/duolingo-patches.reseam"
( cd "$RUN/workspace"
  RESEAM_BUNDLE_KEY="$HOME/.reseam/bundle-signing.key" RESEAM_BIN="$CLI" \
    ./gradlew --no-daemon bundle -PreleaseTag=v0.1.1
)
"$CLI" bundle list "$BUNDLE" --trust "$PUB" --verbose
"$CLI" patch "$INPUT/com.duolingo.apk" --split "$INPUT/config.arm64_v8a.apk" \
  --split "$INPUT/config.xxxhdpi.apk" --bundle "$BUNDLE" --trust "$PUB" --preset none \
  --enable app.example.patches.energyPatch --enable app.example.patches.interstitialPatch \
  --key "$APKKEY" --cert "$APKCERT" --output-dir "$RUN/patched"
verify output "$INPUT" "$RUN/patched" "$APKCERT"
```

Confirm the catalog reports the expected trusted publisher and only `app.example.patches.energyPatch` and `app.example.patches.interstitialPatch`, each listing exactly 6.107.4. `verify output` requires the false-return stub in the exact method and DEX, both callers unchanged, and every original non-target DEX byte-identical. A different original archive must fail preflight at `archive hash`.

Repeat the patch command in fresh output directories with (1) a different valid publisher key in `--trust` and (2) a copy of the bundle with one byte changed in the JAR payload but the signed manifest left intact. Require trust and payload-integrity failures respectively, with no patched APKs. Catalog listing alone does not test payload integrity.

## Reseam 1.3.1 runtime pins (base APK only)

Reseam 1.3.1 adds its [crash-reporting runtime](https://git.reseam.app/reseam/reseam/src/tag/v1.3.1/crates/patcher/src/context/crash_reports.rs) in install mode. Neither patch adds it. The verifier requires these exact SHA-256 values for the uncompressed ZIP entries:

| Base APK entry | SHA-256 |
|---|---|
| `classes11.dex` | `4b206a755b311b5526d9748c2975618b97290fa459df815950e5cddd6766f88d` |
| `AndroidManifest.xml` | `1ad1d3a5e82e3cc307d2b0e1582e1568959c2da9293ea555be30f4e76d88ec42` |

The manifest adds a non-exported `app.reseam.runtime.CrashReports` provider (`com.duolingo.reseam.crashes`, `initOrder=2147483647`) and a query for `app.reseam.manager.crashes`. After a manual engine or fixture bump, compare the parsed original and patched manifests before you update the manifest hash. With only the approved nodes removed, every original event must remain in order. Verify both hashes in a second independent patch run. Do not extend these exceptions to the split APKs.

## Energy model and guard/branch negatives

```sh
: "${JADX_JAVA_HOME:?Set JADX_JAVA_HOME to a Java 21 directory for JADX}"
JAVA_HOME="$JADX_JAVA_HOME" jadx -r -m fallback \
  --single-class com.duolingo.core.energy.models.EnergyConfig \
  --single-class-output "$RUN/EnergyConfig.original.java" "$INPUT/com.duolingo.apk"
JAVA_HOME="$JADX_JAVA_HOME" jadx -r -m fallback \
  --single-class com.duolingo.core.energy.models.EnergyConfig \
  --single-class-output "$RUN/EnergyConfig.patched.java" "$RUN/patched/com.duolingo.apk"
python3 tests/verify_energy.py "$RUN/EnergyConfig.original.java" "$RUN/EnergyConfig.patched.java"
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

Use fresh fixtures from the 6.107.4 signed patch run. Each must fail for the specified reason:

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

Version bumps are manual. Verify the downloaded archive and split signatures first. Check both raw EnergyConfig constructors against every existing guard. Inspect the new readiness DEX index, ordered references and exact callers. Parse the original profiles for membership and method counts and verify the required-field helper in fresh JADX fallback output. Replace the single compatibility target and the independent fixture pins, then rerun the mapping, preflight, patch/output, model and negative checks. Do not infer a patched result from the original DEX scan.

## Historical 6.107.4 / 0.39.1 results

A separate macOS build of CLI 0.39.1 passed preflight, offline compilation, the mapping check, trusted two-patch catalog, raw DEX, 10 profile DEX and 69,776 method identities/flags, three output signatures and unchanged non-target payloads. Fresh JADX fallback passed the 5,120-case model. Both engine guards rejected the mutated originals without output. The changed-branch fixture and all six profile negatives failed for their expected reasons.

Signed base, arm64-v8a and xxxhdpi APKs are in `../patched-6.107.4/`. The local unpublished bundle and verification logs are in `../tooling/reseam-0.39.1/duolingo-6.107.4/`. Bundle SHA-256: `0360ad7356389007a10b1471002461a80583cd6a0a04b9b8f69a934d4ada4bb2`.

No installation, update, ART/device behavior or server behavior was tested. These are not 1.3.1 results.

## Historical 6.104.5 / 0.39.1 results

Bundle: `build/reseam/duolingo-patches.reseam`, SHA-256 `9a60f6679046fdd908f093d92daa2ebfce8e725c0ff4e67f0591773abc09ca18`. Trusted catalog reports engine 0.39.1, version 0.1.1, the same publisher and exactly two patches. Preflight, raw checks on both old and new output, profiles, complete output verification, 5,120-case model, three guard/branch negatives and six profile negatives passed. Old/new fallback EnergyConfig and f7l output is identical. Wrong-trust patching and tampered-payload patching were rejected; catalog listing alone did not detect the payload tamper, so do not treat listing as payload validation. Kotlin LSP lacked the Reseam and standard library classpath; Gradle compilation succeeded.

The official release offers Linux/Windows binaries but no macOS binary or release assets/checksums. The local macOS CLI was built separately from official tag v0.39.1 commit `a47961c6261a7cf61b56d11dbb0b22efd643310e` using the pinned Rust 1.98.1 and BoltFFI 0.31.0; the 0.28.0 CLI was not replaced. Phone behavior and update acceptance remain untested.

## Historical 6.104.5 / 0.28.0 results

Bundle SHA-256: `ec747882a0718660f7366e3d6d3e18941a4f7ec3f890997db4656a4236b541ad`.

Preflight, trusted two-patch bundle listing, three output signatures, raw DEX, independent profiles and strict output checks **PASS**. Profile checks compare nine referenced DEX and 66,340 method identities/flags across original v010/v002, patched v010/v002 and patched v015; the 10 root DEX entries and one nested `assets/audience_network/classes.dex` in each base APK pass integrity checks (11 total per APK). Nine of the root DEX entries are profile-referenced. The remaining 18,234 base and 171 split non-signing payloads are byte-identical. Only the two DEX entries and three individually verified profile paths differ as approved. The 5,120-case model and all three original guard/branch negatives pass. All six profile negatives fail for their indicated reasons. Wrong-trust patching and a tampered bundle are rejected. Note that listing with a wrong trust key returns success but labels the signer **untrusted**.

The v010 profile is regenerated with DEX CRC32 values; v002 metadata and v015 embedded profile are validated against dexlib identities and original semantics. These checks do not establish ART runtime behavior, ad removal or unlimited lessons. Phone acceptance, release and update tests remain pending. Java LSP did not answer; Python LSP was clean. Kotlin LSP has unresolved Reseam/stdlib classpath references despite the successful Gradle build.
