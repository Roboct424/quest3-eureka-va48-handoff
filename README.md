# Quest 3 (eureka): booting Horizon OS on a custom VA48 kernel

Research record of an independent **Linux 5.10.246-va48-H2O** port to Meta Quest 3
(`eureka`), loaded in RAM through the Quest EL1 kexec handoff. The target booted the
stock Android 14 / Horizon OS userspace to the headset UI.

> **Status: research bring-up, not a supported product.**
> The first verified target session was `attempt57` (`candidate46` initrd + plan v7).
> By 2027-01-02 the release-signed **Gate4 Installer 2.2** (release `v0.3.0`) drove
> the handoff from the headset itself, and the P1 boot-stability work was accepted
> (10/10 matrix; the single early vrshell `EXIT_SELF` is stock baseline).
> **P2 is in progress:** the VA48 smoke probe and NTSync test passed; Droidspaces runs
> an Arch KDE/Plasma container and Anland's daemon, but no Anland window is shown yet
> because target root/`su` access is unresolved. SteamVR, FEX, Proton and VRChat
> were still not run. One Quest 3 and one stock build were tested; other units,
> firmware builds and hardware revisions are untested.

Russian overview: [docs/OVERVIEW.ru.md](docs/OVERVIEW.ru.md).

**Download:** [Gate4Installer-2.2-release.apk](https://github.com/Roboct424/quest3-eureka-va48-handoff/releases/download/v0.3.0/Gate4Installer-2.2-release.apk)
— release-signed build, 48,288,778 bytes, SHA-256
`4f9271c54f8457b64ec571baec212d79865fb779e95b3eca9342e5294e8d4264`. Release certificate SHA-256
`7e9839cd27bb6fc61f9d30cff666b5c0b54978641ec2c0c7acca7b61d7c93c2b`. The 2.1 APK was debug-signed: uninstall the old app once before installing 2.2.
Details: [installer/README.md](installer/README.md), [docs/RELEASE-v0.3.0.md](docs/RELEASE-v0.3.0.md) and
[docs/UPDATE-2027-01-01.md](docs/UPDATE-2027-01-01.md).

**Latest experimental preview:** [Gate4Installer-2.4-release.apk](https://github.com/Roboct424/quest3-eureka-va48-handoff/releases/download/v0.4.1/Gate4Installer-2.4-release.apk)
— 48,292,874 bytes, SHA-256
`1c3e3f94557a44e29abbc1b9d9f385d257cd495e6a43c2ca65e559038d9dc5ce`, versionCode 15,
versionName 2.4, same release certificate. It fixes the screen-Awake kexec failure:
the app no longer keeps the screen on and enforces `mWakefulness=Asleep` before
launch. It still embeds the experimental earlystorage initrd (`c8e4d7d3...`) and is
**not** part of the 10/10 P1 validation. See
[docs/RELEASE-v0.4.1.md](docs/RELEASE-v0.4.1.md). The validated installer remains 2.2.

## Result at a glance

| | |
|---|---|
| Headset | Quest 3, codename `eureka`, 8 GB RAM |
| Stock software | Android 14, build `52433670048800520` |
| Stock kernel | `5.10.246-gd018cc32fc4f` (VA39, 3-level tables) |
| Injected kernel | `Linux 5.10.246-va48-H2O #10 SMP PREEMPT Fri Jan 1 15:00:00 UTC 2027` (builder@quest3-build) |
| Kernel layout | 4 KiB pages, 4-level page tables, `CONFIG_ARM64_VA_BITS=48` |
| Injection | Cleanroot -> EL1 kexec-style handoff; target kernel, DTB, initrd and modules stay in RAM |
| Normal reboot | Returns the stock `5.10.246-gd018cc32fc4f` kernel; no partition was written |
| On-device launcher | `Gate4 Installer` APK 2.2 (`com.gate4.installer`): preflight, SHA checks, copy, insmod, plan/load and exec from the headset UI, using root already granted by Cleanroot |
| Latest preview APK | 2.4 (`versionCode 15`) embeds the experimental earlystorage initrd and enforces the screen-Asleep precondition before kexec; not part of the 10/10 validation |
| Verified target state (attempt57) | `sys.boot_completed=1`; `com.oculus.vrshell/.HomeActivity` focused; USB ADB and Wi-Fi with internet working; crash buffer empty; system/display/orchestrator services running |
| Final verified state (2.2 / P1) | 10/10 boots with screen-Asleep precondition and finalizer timeout 600000: `boot_completed` in ~75-80 s, storage MOUNTED, ~301 s uptime, `fatal_system=0`, `crash_signals=0`, stable vrshell PID. Post-cleanup 2/2 PASS (one run had a single unidentified `crash_signals=1`). One early vrshell `EXIT_SELF` also occurs on stock baseline. |
| P2 progress (2027-01-02) | VA48 smoke probe PASS; NTSync semaphore/wake test PASS; Droidspaces Alpine and Arch KDE containers RUNNING; Anland daemon/KWin/Plasma start, but no Anland window yet (target has no usable `su`; non-root blocked by SELinux) |

The UI **looks like stock Horizon OS because the userspace is stock**. The work replaced
the kernel underneath it; it did not replace the launcher, Android framework or Oculus
services. Seeing the normal Horizon UI was the bring-up milestone, not a sign that the
stock kernel was still running. On the target, `/proc/version` reports the custom kernel.

## What changed and why

The stock kernel cannot be switched to VA48 at runtime: user address width is a
compile-time arm64 layout tied to page tables, module ABI and device drivers. Public
prior work had a VA48 kernel and an EL1 handoff on **Quest 3S** (5.10.240). This work
ports it to **Quest 3 `eureka` on 5.10.246** and brings the real Android stack up on it.

The hard part is not the first instruction. After the handoff, clocks, power rails,
interconnect votes, SMMUs, UFS inline encryption, display, GPU and the secure world are
already configured and some are still active. A cold-boot driver resets that state and
the device hangs or crashes. The `handoff/r73` driver changes add an "adopt the running
hardware" mode; the `eureka` patches in this repository add the remaining device-specific
fixes. See [docs/FINDINGS.md](docs/FINDINGS.md) for the full account.

Features compiled into the target kernel include:

- CPU user **VA48**: up to 2^48 (256 TiB) instead of 2^39 (512 GiB), with default
  allocations kept in the legacy low window;
- experimental **KGSL GPU VA48** (the successful boot log shows the SMMU reporting
  48-bit/4K support and KGSL enabling it);
- **NTSync**, namespaces, cgroups, binderfs, overlayfs, networking/NAT and other
  Droidspaces/container prerequisites, plus built-in KernelSU;
- `CONFIG_CFI_PERMISSIVE=y` and forced module loading to run the rebuilt vendor modules.
  This is a bring-up trade-off, not a security recommendation.

These are kernel capabilities. The preliminary P2 probes are in
[docs/P2-PROGRESS-2027-01-02.md](docs/P2-PROGRESS-2027-01-02.md): VA48 and NTSync
passed, and the Arch KDE container starts the desktop processes; the Anland window
is still blocked. SteamVR, FEX, Proton and a PC VRChat launch have **not** been
validated here.

## Update 2027-01-01: from manual ADB to a headset app

The kernel image is unchanged, but the boot path and stability improved:

- **Gate4 Installer** now performs the same flow on device: preflight checks,
  embedded payload verification, copy to `/data/local/tmp/q3a`, `insmod`, plan/load,
  then launch. It reports progress and failures, saves/shares logs, and requires an
  existing root provider — it does not embed an exploit. The validated release APK is
  attached to `v0.3.0`; the source is in [`installer/`](installer/). On the configured headset
  Cleanroot re-establishes root automatically after each boot, so normal use needs no
  manual ADB/timer step.
- **Root authorization** moved into the separate
  [Cleanroot project](https://github.com/Roboct424/cleanroot) (`v0.9.1-cleanroot2-alpha`):
  a root-owned package allowlist and **Root apps** UI. Gate4 Installer, previously
  refused as peer uid 10232, receives uid 0 after being enabled there. Cleanroot also
  reports deterministic full capabilities (20/20 fresh capability checks).
- **candidate47/49** throttled telemetry/uploader threads and raised Android's
  finalizer watchdog timeout (60000 ms initially; **600000 ms in the final P1
  build**) in time for zygote, removing a `system_server` soft-reboot caused by a
  stuck `MediaPlayer.finalize()`.
- **candidate50–56** work around late emulated-storage mount: at boot completion the
  observer starts a shell-context helper with zygote's environment and mounts
  `emulated;0`. In the recorded boot this stopped the ~57-times vrshell restart loop;
  storage was mounted by ~67 s and vrshell stayed stable.

The full account, what was measured, and what remains open are in
[docs/UPDATE-2027-01-01.md](docs/UPDATE-2027-01-01.md). The observer delta from
candidate46 to candidate56 is `patches/0006-eureka-observer-c47-c56.patch`.
The final 2.2/P1 state — release signing, anonymized kernel/path sanitization,
finalizer 600000, screen-Asleep precondition, 10/10 matrix and P1 acceptance — is
in [docs/RELEASE-v0.3.0.md](docs/RELEASE-v0.3.0.md).

## P2 progress, 2027-01-02

- **VA48 smoke probe passes:** fixed `mmap` at 2^47 succeeds, 2^48 is rejected with
  `ENOMEM`, write/read, `mprotect RW->R->RW`, and fork/COW checks pass.
- **NTSync passes:** `/dev/ntsync` semaphore create, wait, cross-process release and
  wake-up are demonstrated by a static target test.
- **Droidspaces works headless:** Alpine minirootfs reaches `RUNNING`; an Arch KDE
  Wayland rootfs starts `kwin_wayland`, `startplasma-wayland` and `plasmashell`
  inside a container with GPU and Anland daemon enabled.
- **Anland output is still blocked:** in root mode Anland cannot run `su` (target
  has no active root provider there and `/data/local/tmp` is not in `PATH`);
  non-root mode is denied by SELinux `getattr` on the Droidspaces/Net socket.
- **Release preview:** Gate4 Installer 2.4 (`versionCode 15`) embeds the experimental
  earlystorage initrd (`c8e4d7d3...`) and fixes the screen-Awake kexec failure from
  2.3 by removing `FLAG_KEEP_SCREEN_ON` and enforcing `mWakefulness=Asleep` before
  launch. In the recorded post-fix run the target reached `boot_completed=1` and was
  still up at uptime 195 s. This is one boot, not a new 10/10 matrix; the 10/10
  validation remains on 2.2's `ee8039...` initrd.
- **Housekeeping pending:** restore validated `ee8039...` initrd into `/data/local/tmp/q3a`
  after tests, and replace the bootstrap script at `/data/local/tmp/ntsync_test` with
  the real NTSync ELF.

Full details and limits: [docs/P2-PROGRESS-2027-01-02.md](docs/P2-PROGRESS-2027-01-02.md).

## Compatibility boundary

This exact image is built for Quest 3 `eureka` with stock build `52433670048800520` and
stock kernel `5.10.246-gd018cc32fc4f`.

- There is no per-serial or per-unit lock. Another Quest 3 with the same stock build is
  a plausible candidate, but only one unit was tested. Re-extract that unit's runtime DT
  and run the reversible `report` / `plan` / `load` / `rehearse` steps before any `exec`.
- A different Horizon OS build, stock kernel or vendor module set needs the loader,
  kernel, modules and initrd rebuilt and the handoff changes revalidated.
- Quest 3S, Quest 2 and other SoCs are not supported by this image. Upstream has a
  separate Quest 3S line based on 5.10.240.
- Kernel modules must come from the same target build as the kernel. Old stock `.ko`
  files are not ABI-compatible with the 4-level VA48 target.

## Repository contents

| Path | Contents |
|---|---|
| [patches/](patches/) | Source change series: base handoff, r73 port, final eureka module fixes, observer and xnscan helper changes |
| [configs/](configs/) | Final kernel config, module load/option lists and the as-tested plan script |
| [docs/FINDINGS.md](docs/FINDINGS.md) | Technical report: source stack, boot path, fixes, evidence and limits |
| [docs/UPDATE-2027-01-01.md](docs/UPDATE-2027-01-01.md) | On-device installer, Cleanroot allowlist/capabilities, candidate47–56 boot-stability fixes |
| [docs/RELEASE-v0.3.0.md](docs/RELEASE-v0.3.0.md) | Release notes and download identifiers for Gate4 Installer 2.2 / v0.3.0 |
| [docs/RELEASE-v0.4.0.md](docs/RELEASE-v0.4.0.md) | Pre-release notes for Gate4 Installer 2.3 / earlystorage and the P2 research bundle |
| [docs/RELEASE-v0.4.1.md](docs/RELEASE-v0.4.1.md) | Pre-release notes for Gate4 Installer 2.4 and the screen-Asleep kexec fix |
| [docs/RELEASE-v0.2.0.md](docs/RELEASE-v0.2.0.md) | Historical release notes for the first installer release (2.1) |
| [docs/P2-PROGRESS-2027-01-02.md](docs/P2-PROGRESS-2027-01-02.md) | VA48, NTSync, Droidspaces, Arch KDE and Anland test results and blockers |
| [docs/REPRODUCING.md](docs/REPRODUCING.md) | How to reconstruct the build and what is intentionally not bundled |
| [docs/EVIDENCE.md](docs/EVIDENCE.md) | Final identifiers, hashes and verification facts |
| [installer/](installer/) | Gate4 Installer source, public build script, payload scripts/hashes and its README |
| [tools/p2/](tools/p2/) | Sources and launch scripts for the P2 probe tests |
| [evidence/p2/](evidence/p2/) | Small P2 reports (large logs/screens are not included) |
| [tools/](tools/) | Reference initrd builder and helper notes |

The release-signed APKs are attached to GitHub Releases; no vendor firmware, stock
ramdisk contents, raw kernel logs or device dumps are published.
The kernel image and initrd are identified by SHA-256 in
[docs/EVIDENCE.md](docs/EVIDENCE.md); patches, configs and installer source are the
reusable part.

## Quick reproduction outline

1. Check out `H2Omeow/oculus-linux-kernel` branch `va48-quest3s` at
   `141034bf3dc1e17d39c6681734d4263488e7f2e2`, then apply `patches/0001` to `0003`.
   The as-tested base tree has hash `38f12c1301588dacfadbde7cbf488bff295a6e6d`.
2. Build with the exact config in `configs/` using the Android clang r450784e toolchain,
   export `Image.el1` with the upstream loader's `scripts/prepare-image.py`, and build
   all target modules. Use the exact module list/options from `configs/`.
3. For the loader/observer used by candidate56, start from `H2Omeow/quest3s-el1-kexec` at
   `66ad5b6d2e8f8de964a4e17195fe476baa603aff`, apply `patches/0004`, `0005` and `0006`,
   and build the loader module against the **exact stock kernel** (config, generated
   headers, `Module.symvers`, vermagic). The `quest-el1` user tool and loader `.ko` are
   not rebuilt or bundled here; follow the upstream loader documentation.
4. Build helper modules, assemble the initrd and prepare the runtime DTB/plan as described
   in [docs/REPRODUCING.md](docs/REPRODUCING.md). These are device-specific steps.
5. To rebuild the on-device launcher, see [`installer/README.md`](installer/README.md).

Do not write `boot`, `vendor_boot`, `dtbo` or `vbmeta`, and do not flash the image.
The documented path is RAM-only and returns to stock on reboot.

## Credits and license

The VA48 kernel work, loader, r73 handoff branch and observer are by
[H2Omeow](https://github.com/H2Omeow) and contributors to
`oculus-linux-kernel` and `quest3s-el1-kexec`. This repository is an independent
Quest 3 `eureka` port and field report built on that work; it is not an upstream release
and is not endorsed by the upstream authors. See [NOTICE.md](NOTICE.md).

Original material here is provided under GPL-2.0-only, consistent with the upstream
kernel/loader sources it modifies. Upstream components remain under their own licenses.
