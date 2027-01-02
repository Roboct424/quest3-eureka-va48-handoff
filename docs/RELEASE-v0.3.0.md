# Gate4 Installer 2.2 — release-signed build, sanitized kernel, P1 boot stability

Release date: 2027-01-02. This is the P0/P1 follow-up to Gate4 Installer 2.1:
the APK is release-signed, the payload is anonymized, the remaining `candidate46`
labels are gone, and the boot path was hardened and exercised repeatedly.

## Download

- **Gate4Installer-2.2-release.apk** — 48,288,778 bytes
- SHA-256 `4f9271c54f8457b64ec571baec212d79865fb779e95b3eca9342e5294e8d4264`
- package `com.gate4.installer`, versionCode **13**, versionName **2.2**,
  minSdk 29 / targetSdk 34
- release-signed (APK Signature Scheme v2 + v3)
- release certificate: `CN=Gate4 Installer Release, O=Roboct424, C=RU`
- certificate SHA-256: `7e9839cd27bb6fc61f9d30cff666b5c0b54978641ec2c0c7acca7b61d7c93c2b`
- checksum file: `Gate4Installer-2.2-release.apk.sha256`

The 2.1 APK was debug-signed, so its signature does not match 2.2. Uninstall the
old app once (`adb uninstall com.gate4.installer`) before installing 2.2; local
app logs/settings are lost. Verify the new APK with:

```powershell
apksigner verify --min-sdk-version 24 --verbose --print-certs dist\Gate4Installer-2.2-release.apk
```

Use `--min-sdk-version 24` (or 29) for v2/v3 verification; the manifest minSdk is
29. The signer certificate must match the SHA-256 above.

## What changed since 2.1

### Release and privacy

- `build-apk.ps1 -Release` reads the release keystore path/alias/passwords from
  environment variables (`GATE4_KEYSTORE`, `GATE4_KEY_ALIAS`,
  `GATE4_KEYSTORE_PASS`, `GATE4_KEY_PASS`); the keystore stays outside git.
- The release manifest no longer contains `android:debuggable="true"`.
- UI: a single `PAYLOAD_LABEL = "candidate56"` now drives `VERSION`, the subtitle
  and the confirmation dialog. No `candidate46` remains in `classes.dex`
  (verified 0 occurrences). `versionCode 12 -> 13`, `versionName 2.1 -> 2.2`.
- Kernel rebuilt as `5.10.246-va48-H2O #10` with
  `KBUILD_BUILD_USER=builder`, `KBUILD_BUILD_HOST=quest3-build` and
  `KBUILD_BUILD_TIMESTAMP='Fri Jan  1 15:00:00 UTC 2027'`. The banner and
  `/proc/version` now say `builder@quest3-build`.
- Source-path strings were removed with same-length replacements (the old build-home
  prefix -> `/build/anon0`) in `Image.el1`, initrd cpio member content and
  `quest_el1_kexec.ko`. All 11 payload files scan clean for the original build
  username, hostname and home prefix (initrd checked after decompression).

### Boot stability (P1)

- `telemetry` and `ovr_crashuploader64` threads are given nice 19 and CPU
  affinity CPU0 after boot (candidate47).
- The observer sets `dalvik.vm.finalizer-timeout-ms` before zygote starts. It
  was raised from Android's default to 60000 in candidate49 and finally to
  **600000** for P1, preventing the observed `system_server` soft reboot from a
  stuck `MediaPlayer.finalize()`.
- The validated P1 procedure keeps the **screen Asleep before kexec** (prekexec
  state `Asleep` in every accepted matrix run). This precondition was part of
  the tested flow; a screen-awake launch hit a kgsl/GMU failure on the first
  attempt.
- At boot completion the observer stops the late emulated-storage race: a
  helper with zygote's environment runs `sm mount 'emulated;0'` until
  `StorageManagerService` mounts it. This removed the ~57-time `vrshell`
  restart loop from candidate50-56.
- P1.7 cleanup: UFS `R73_UFS` diagnostics moved from `pr_emerg` to `pr_debug`,
  and `android-go3.sh` bounds sync calls with `timeout 10`.

### P1 verification

- **10/10 boot matrix passed** with screen-Asleep precondition and finalizer
  timeout 600000: each run reached `boot_completed` in ~75-80 s, storage was
  MOUNTED, uptime reached ~301 s, `fatal_system=0`, `crash_signals=0`, vrshell
  PID stable during the run. The 10 boot IDs are distinct.
- After P1.7 cleanup, **2/2 validation boots passed** the same checks at
  uptime ~302 s. Run 1 recorded one `crash_signals=1` (run 2: 0); the source
  was not identified because target lacks root access to tombstones. This is
  recorded as an accepted residual risk, not a clean zero-zero result.
- **Why the remaining `vrshell` `EXIT_SELF` is closed:** on a stock boot at
  11:18:41 a new vrshell exit record (`pid=2317 EXIT_SELF`) appeared while
  vrshell resumed (PID 3191) and `system_server` 1503 ran. The same single
  early self-exit also occurs on stock, so it is stock baseline behavior, not
  a target-kernel regression; it is not the old restart loop.
- Earlier observed residuals, retained for the record: an early 2.2 control
  boot had two `app_process32` (zygote_secondary) SIGSEGV tombstones during
  libhwui constructors; they were not seen in the accepted 10/10 matrix. The
  2.1 baseline had a single `toolbox modprobe` SIGABRT in one app-driven boot.

## Payload identity (2.2)

| File | Size (bytes) | SHA-256 |
|---|---:|---|
| `Image.el1` | 34,945,536 | `01577c07426ba9273c353810694f8a27066375d40545ec0db667a7f5edb31fa6` |
| `initrd.cpio.gz` | 30,776,470 | `ee8039f81612718759b42ad6fffdce1a4580736d3063254fac647ddb534532dd` |
| `quest_el1_kexec.ko` | 2,674,424 | `4ad40b61b9972b82827326ee5a5198e342d55be9a7d215b1fc88bd40cc25776e` |
| `android-go3.sh` | 3,158 | `1bc5855159f0c5cc56e6ca817c9154a296df82d11c8fd8eb724d336043b48c2d` |
| `r49-init` inside initrd | 931,088 | `4f5be5fab8463c981208dd2684eaed8b000ec932d3e3c68202eeba2c9c9ee8a3` |

`PAYLOAD_TOTAL = 71,372,119` bytes. The complete 11-file manifest is
[`installer/payload.sha256`](../installer/payload.sha256). `plan-android-device-v7.sh`,
pre-scripts, loaders, DTB and helper binaries other than those listed above are
unchanged from 2.1.

## Known limits after this release

- This is still alpha research, tested on one Quest 3 (`eureka`, Android 14,
  build `52433670048800520`) and one stock build. It is not production or
  Play-ready. It has no per-unit guarantee.
- No full immersive VR session was done yet; the boot matrix reaches ~5 minutes
  of uptime per run with the screen asleep before kexec.
- At the time of this release P2 was untouched. Later on 2027-01-02 the VA48 and
  NTSync probes passed, and the Droidspaces Arch KDE container started; see
  [P2-PROGRESS-2027-01-02.md](P2-PROGRESS-2027-01-02.md) and the 2.3 preview notes in
  [RELEASE-v0.4.0.md](RELEASE-v0.4.0.md). SteamVR/FEX/Proton, VRChat, `msm_video` and
  camera performance are still not validated.
- One single `crash_signals=1` signal in the first post-cleanup validation run
  remains unattributed; there were zero such signals in all 10 matrix boots and
  in the second cleanup run. Treat as an open residual, not proof of a clean
  system.
- Cleanroot allowlist remains static and user-0 only; interactive request
  prompts, killing existing root sessions on revoke, and multi-user/shared-UID
  refinements are in the separate Cleanroot repository.

## Links

- [Updated README](https://github.com/Roboct424/quest3-eureka-va48-handoff/blob/main/README.md)
- [Installer source and build](https://github.com/Roboct424/quest3-eureka-va48-handoff/blob/main/installer/README.md)
- [Hashes and evidence](https://github.com/Roboct424/quest3-eureka-va48-handoff/blob/main/docs/EVIDENCE.md)
- [Cleanroot releases](https://github.com/Roboct424/cleanroot/releases/tag/v0.9.1-cleanroot2-alpha)
