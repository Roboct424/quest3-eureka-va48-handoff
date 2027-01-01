# Gate4 Installer 2.1 — first on-device release

This release adds the first on-device launcher and the candidate56 boot-stability work.
The kernel image is unchanged from the original bring-up (`5.10.246-va48-H2O #5`,
SHA-256 `895c00af…`); the changes are in the Android app, observer/initrd and the
separate Cleanroot project.

## Download

- **Gate4Installer-2.1-debug.apk** — 48,288,978 bytes
- SHA-256: `bd81f3051ce3963c6343dcf5be44b023d2a08d382cd89aacab89f5bd0ec2ce2d`
- package `com.gate4.installer`, versionCode 12, versionName 2.1
- minSdk 29 / targetSdk 34; **debug-signed** research build

Install with `adb install -r Gate4Installer-2.1-debug.apk`. Read
[installer/README.md](https://github.com/Roboct424/quest3-eureka-va48-handoff/blob/main/installer/README.md) before using it.

## What the app does

- checks device/build/kernel, root, battery, space and all 11 embedded payload
  SHA-256/size pairs before enabling install;
- copies the payload to `/data/local/tmp/q3a`, verifies the destination hashes,
  runs `insmod quest_el1_kexec.ko`, `quest-el1 plan`, `load`, then starts
  `android-go3.sh` to perform the EL1 handoff;
- shows a timestamped log, saves/shares a report, and reports the new `boot_id` and
  kernel after the target boots;
- does **not** include an exploit or write a partition. It uses an existing root
  provider. Root is per-boot and a normal reboot returns stock.

## Root and stability highlights

- Cleanroot (separate repo, `v0.9.1-cleanroot2-alpha`) now has a root-owned package
  allowlist and **Root apps** UI. Gate4 Installer must be enabled there; it is then
  granted uid 0 like a normal Superuser list entry.
- Cleanroot's clean-room `capfix_488` makes `CAP_SYS_MODULE`/`CAP_SYS_BOOT`
  deterministic; the project reports 20/20 fresh capability checks.
- candidate47/49 throttle telemetry/uploader threads and set Android's finalizer
  timeout to 60000 ms before zygote, preventing the observed `system_server`
  soft-reboot.
- candidate50–56 mount `emulated;0` through a shell-context helper at boot so
  vrshell stops restarting; the recorded candidate56 boot had storage mounted by
  ~67 s, vrshell PID 3081 stable and 0 fatal system-process crash records at uptime 108 s.

## Important limits

- Tested on one Quest 3 (`eureka`) with stock Android 14 build `52433670048800520` and
  kernel `5.10.246-gd018cc32fc4f`. No guarantee for other units or firmware.
- Gate4 Installer depends on Cleanroot as the root provider. On the configured
  headset Cleanroot re-establishes root automatically after each boot and serves
  uid 0 to allowlisted apps; no manual ADB/timer step is needed in normal use.
  Gate4 Installer does not replace Cleanroot and is not a standalone root solution
  for an unconfigured device. Enable Gate4 Installer in Cleanroot's Root apps list.
- Debug-signed APK. Not for production use. DroidDeck, SteamVR, Proton/FEX and VRChat
  were not part of this release. No `msm_video`, SELinux remains enforcing, cameras
  passthrough is slow.
- Two UI strings in 2.1 still say `candidate46`; the embedded initrd is candidate56
  (SHA-256 `856f4bbd…`).

## Source and details

- [Update write-up](https://github.com/Roboct424/quest3-eureka-va48-handoff/blob/main/docs/UPDATE-2027-01-01.md)
- [Installer source and build](https://github.com/Roboct424/quest3-eureka-va48-handoff/blob/main/installer/README.md)
- [Hashes and evidence](https://github.com/Roboct424/quest3-eureka-va48-handoff/blob/main/docs/EVIDENCE.md)
- [Cleanroot releases](https://github.com/Roboct424/cleanroot/releases/tag/v0.9.1-cleanroot2-alpha)
