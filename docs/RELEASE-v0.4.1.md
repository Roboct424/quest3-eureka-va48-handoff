# Gate4 Installer 2.4 — automatic sleep precondition before kexec

Release date: 2027-01-02. This fixes a real bug in the 2.3 preview: the app kept
the screen awake and did not enforce the screen-Asleep precondition that the
validated P1 boot flow requires. The fix was exercised in an on-headset test.

This is still an **experimental pre-release**: it carries the earlystorage
initrd from 2.3, not the 10/10-validated 2.2 initrd. The validated baseline
remains Gate4 Installer 2.2 in `v0.3.0`.

## Download

- **Gate4Installer-2.4-release.apk** — 48,292,874 bytes
- SHA-256 `1c3e3f94557a44e29abbc1b9d9f385d257cd495e6a43c2ca65e559038d9dc5ce`
- package `com.gate4.installer`, versionCode **15**, versionName **2.4**
- release-signed v2 + v3 with the same certificate as 2.2/2.3:
  `CN=Gate4 Installer Release, O=Roboct424, C=RU`
- certificate SHA-256: `7e9839cd27bb6fc61f9d30cff666b5c0b54978641ec2c0c7acca7b61d7c93c2b`

The signer is unchanged, so 2.4 installs over 2.3 or 2.2 with
`adb install -r`.

## What changed since 2.3

### The bug

An on-headset 2.3 install with the screen Awake failed: the installer log
recorded root OK, payload 11/11, `insmod rc=0`, `loaded=1`, and
`GATE4_LAUNCHED`, but the target did not come up and the headset stayed on
stock. Code review found:

- `MainActivity.onCreate()` set `FLAG_KEEP_SCREEN_ON`;
- `installBlocking()` did not check `mWakefulness=Asleep` before invoking
  `android-go3.sh`.

The validated manual flow always checked `dumpsys power`, pressed POWER when
needed and waited for `Asleep` before `go3`. So 2.3 could launch kexec with the
screen awake. (The SIGABRT tombstones from trackingservice/mrsystemservice in
that run were expected after ADSP/CDSP were stopped, not the primary cause.)

### The fix

- removed `FLAG_KEEP_SCREEN_ON` from `MainActivity.onCreate()`;
- added `readWakefulness()` and `ensureScreenAsleepForKexec()` to
  `MainActivity.java`;
- after plan/load succeeds (`loaded=1`) and immediately before saving boot_id
  and starting `android-go3.sh`, the app now:
  1. reads `dumpsys power | grep mWakefulness=` as root;
  2. if it is not `Asleep`, sends `/system/bin/input keyevent 26` (POWER);
  3. polls every 500 ms for up to 20 s until `mWakefulness=Asleep`;
  4. aborts install (`Экран не переведён в Asleep`) and **does not start kexec**
     if the screen does not sleep in time;
  5. logs the precondition and result to the installer log.

The full source is in [`installer/`](../installer/), with the relevant code in
`installer/gate4-installer/src/com/gate4/installer/MainActivity.java`.

## Verification

One UI-driven run on 2027-01-02:

- the screen was Awake before the attempt;
- after `loaded=1`, APK 2.4 sent POWER, waited for `Asleep`, and performed the
  handoff;
- the target came up with `/proc/version` reporting `5.10.246-va48-H2O
  (builder@quest3-build)`, `sys.boot_completed=1`;
- after another 120 s the target was still up: uptime 195.12 s,
  `boot_completed=1`.

This is one successful post-fix boot, not a new 10/10 matrix. The 10/10 matrix
and 2/2 cleanup validation were on installer 2.2 (`ee8039...` initrd).
Earlystorage remains experimental.

The full report is
[`evidence/p2/p2-apk-sleep-precondition-fix-2027-01-02.txt`](../evidence/p2/p2-apk-sleep-precondition-fix-2027-01-02.txt).

## Payload identity

APK 2.4 embeds the same payload as 2.3:

| File | Size (bytes) | SHA-256 |
|---|---:|---|
| `Image.el1` | 34,945,536 | `01577c07426ba9273c353810694f8a27066375d40545ec0db667a7f5edb31fa6` |
| `initrd.cpio.gz` (earlystorage) | 30,776,883 | `c8e4d7d367e3303c971d2a1c9353e6fe4e0a0db09a0b2a1faf763b8fbfa14186` |
| `quest_el1_kexec.ko` | 2,674,424 | `4ad40b61b9972b82827326ee5a5198e342d55be9a7d215b1fc88bd40cc25776e` |

`PAYLOAD_TOTAL = 71,372,532` bytes. The full manifest is
[`installer/payload.sha256`](../installer/payload.sha256). The kernel image and the
other payload members are unchanged from 2.3.

## Known state and limits

- The actual device has a test initrd in `/data/local/tmp/q3a` and a bootstrap
  script at `/data/local/tmp/ntsync_test` after the P2 experiments; restore the
  validated `ee8039...` initrd and the NTSync ELF when done.
- Anland window output on target is still unresolved (root/`su` or SELinux
  socket access). SteamVR/FEX/Proton, VRChat, `msm_video`, cameras and an
  immersive VR session remain unvalidated.
- Use 2.2 (`v0.3.0`) for the validated 10/10 boot baseline; use 2.4 when testing
  the screen-precondition fix and the earlystorage payload.
