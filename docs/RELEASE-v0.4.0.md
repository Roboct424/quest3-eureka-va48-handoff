# Gate4 Installer 2.3 — earlystorage preview + P2 research update

> Superseded by [Gate4 Installer 2.4 / v0.4.1](RELEASE-v0.4.1.md), which fixes
> the screen-Awake kexec failure in this 2.3 preview.

Release date: 2027-01-02. This is a **research pre-release**. The validated
installer remains Gate4 Installer 2.2 in `v0.3.0`; 2.3 is attached for testing
the early-storage initrd and for the P2 research bundle.

## Download

- **Gate4Installer-2.3-release.apk** — 48,288,777 bytes
- SHA-256 `f44362900c7d7f29819ac3aa7ef2bc0a64381204dd7c794810e2ba05dde9b8e2`
- package `com.gate4.installer`, versionCode **14**, versionName **2.3**
- release-signed v2 + v3 with the same certificate as 2.2:
  `CN=Gate4 Installer Release, O=Roboct424, C=RU`
- certificate SHA-256: `7e9839cd27bb6fc61f9d30cff666b5c0b54978641ec2c0c7acca7b61d7c93c2b`

Because the signer is the same as 2.2, 2.3 can be installed over 2.2 with
`adb install -r`; the debug-signed 2.1 still requires a one-time uninstall.

## What is new relative to 2.2

The app code change is the version bump (`versionCode 13 -> 14`,
`versionName 2.2 -> 2.3`) and embedding the experimental **earlystorage**
initrd instead of the validated `ee8039f8...` initrd.

| Payload | Installer 2.2 (validated) | Installer 2.3 (pre-release) |
|---|---|---|
| `initrd.cpio.gz` | 30,776,470 B, `ee8039f81612718759b42ad6fffdce1a4580736d3063254fac647ddb534532dd` | 30,776,883 B, `c8e4d7d367e3303c971d2a1c9353e6fe4e0a0db09a0b2a1faf763b8fbfa14186` |
| Kernel image | `01577c07426ba9273c353810694f8a27066375d40545ec0db667a7f5edb31fa6` | same |
| Everything else in the APK payload | see `installer/payload.sha256` | unchanged |

The earlystorage observer adds a second emulated-storage mount helper: it forks
at `init second stage started`, waits 6 s, copies the zygote environment, then
runs the same `sm mount 'emulated;0'` loop until mounted. The original helper at
boot completion remains as a fallback. The early attempt did not eliminate the
single `vrshell EXIT_SELF`; later stock-baseline comparison showed one such
self-exit also occurs on stock, so that event is not a target-kernel
regression. The earlystorage payload is an experiment, not a claimed fix.

## Validation status

- The **10/10 boot matrix and 2/2 post-cleanup validation were run with 2.2's
  `ee8039f8...` initrd**, not with 2.3's earlystorage initrd.
- The earlystorage initrd had boot evidence (both storage-helper children in
  kmsg), but has not been put through the full matrix.
- For a validated installation, use the earlier
  [`v0.3.0` Gate4 Installer 2.2](https://github.com/Roboct424/quest3-eureka-va48-handoff/releases/tag/v0.3.0).
  Use 2.3 only when testing the earlystorage variant.
- The test state before the next experiment still needs cleanup: `/data/local/tmp/q3a`
  currently holds the `f191...` test initrd rather than the release `ee8039...`,
  and `/data/local/tmp/ntsync_test` is a bootstrap script rather than the NTSync ELF.

## P2 research bundled with this release

Details and limits: [`docs/P2-PROGRESS-2027-01-02.md`](P2-PROGRESS-2027-01-02.md).

- **VA48:** smoke test passed — fixed `mmap` at 2^47 works, mapping at 2^48 is
  rejected with ENOMEM, write/read, mprotect and fork/COW pass.
- **NTSync:** real `/dev/ntsync` semaphore create/wait/release test passed,
  including a blocking child wait woken by the parent.
- **Droidspaces:** Alpine container starts; Arch-KDE rootfs reaches `RUNNING`,
  Anland daemon and KWin/Plasma processes start in the container.
- **Anland window is not yet shown:** Anland's root mode could not execute `su`
  on target, and its non-root mode was blocked by SELinux `getattr` denial on
  the Droidspaces/Net socket. A working root provider in target (or a socket
  moved into an accessible SELinux context) is the next decision.
- The actual headset test state is still on the `f191...` test initrd; restore
  `ee8039...` and the NTSync ELF after the experiments. This is device
  housekeeping, not a change to the APK payload.
- SteamVR, FEX, Proton, VRChat, `msm_video`, cameras and a full immersive VR
  session remain unvalidated.

## Links

- [P2 progress](https://github.com/Roboct424/quest3-eureka-va48-handoff/blob/main/docs/P2-PROGRESS-2027-01-02.md)
- [P2 probe sources](https://github.com/Roboct424/quest3-eureka-va48-handoff/tree/main/tools/p2)
- [P2 reports](https://github.com/Roboct424/quest3-eureka-va48-handoff/tree/main/evidence/p2)
- [Installer source](https://github.com/Roboct424/quest3-eureka-va48-handoff/tree/main/installer)
