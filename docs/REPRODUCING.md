# Reconstructing the result

This is a research recipe, not a one-click installer. The repository contains the
source deltas, configs and builder logic; it does **not** contain the stock images,
vendor modules, firmware, device-specific DTB, compiled helpers or toolchain.

Use only on your own headset. No step below is needed to restore stock: the documented
method is RAM-only and a normal reboot returns to the stock kernel.

## 1. Kernel source and patches

Requirements and general build notes are in the upstream
[`H2Omeow/oculus-linux-kernel`](https://github.com/H2Omeow/oculus-linux-kernel)
`va48-quest3s` tree. The exact base used here is:

```sh
git clone --branch va48-quest3s https://github.com/H2Omeow/oculus-linux-kernel.git
cd oculus-linux-kernel
git checkout 141034bf3dc1e17d39c6681734d4263488e7f2e2
git rev-parse 'HEAD^{tree}'   # expected 38f12c1301588dacfadbde7cbf488bff295a6e6d
```

Apply the source patches from this repository, in order:

```sh
git apply --check /path/to/quest3-eureka-va48-handoff/patches/0001-*.patch
git apply /path/to/quest3-eureka-va48-handoff/patches/0001-*.patch
git apply /path/to/quest3-eureka-va48-handoff/patches/0002-*.patch
git apply /path/to/quest3-eureka-va48-handoff/patches/0003-*.patch
```

The patches were verified to apply in that order to the tree above; the resulting eight
checked files match the as-tested source for those files. There is no promise that they
apply to a later upstream head. `0002` is the large r73 driver port; `0003` is the final
`eureka` module-fix state, including verbose UFS diagnostics. Do not silently drop parts
of `0003` if you want to compare against this evidence.

The build used Android clang **r450784e / 14.0.7** and LLD 14.0.7, not a newer host
clang. It was built on Linux (Ubuntu in WSL2) with an out-of-tree output directory.
Put the toolchain on `PATH`; a typical command is:

```sh
export PATH=/path/to/android-clang-r450784e/bin:$PATH
mkdir -p ../out-quest3-eureka
cp /path/to/quest3-eureka-va48-handoff/configs/quest3-eureka-5.10.246-va48-h2o.config \
   ../out-quest3-eureka/.config
make O=../out-quest3-eureka ARCH=arm64 LLVM=1 LLVM_IAS=1 REAL_CC=clang \
  CROSS_COMPILE=aarch64-linux-gnu- LOCALVERSION= olddefconfig
make O=../out-quest3-eureka -j8 ARCH=arm64 LLVM=1 LLVM_IAS=1 REAL_CC=clang \
  CROSS_COMPILE=aarch64-linux-gnu- LOCALVERSION= \
  LD="$PWD/tools/quest3s/ld.lld-limited" Image modules
```

The upstream README suggests a different LLVM for its generic build; for this record use
the toolchain above, as the preserved `.config` and the successful image came from it.
An exact reproduced build can differ in hashes because of timestamps, paths and toolchain
packaging; compare kernel behaviour/configuration and `modules` metadata, not only a
binary hash.

Export the EL1 image with the upstream loader's helper:

```sh
python3 /path/to/quest3s-el1-kexec/scripts/prepare-image.py \
  ../out-quest3-eureka/vmlinux ../out-quest3-eureka/Image.el1
```

The final image from this work is named `Image.hungdiag.el1` in the local working notes;
its hash is listed in [EVIDENCE.md](EVIDENCE.md). The name only reflects that hung-task
and lockup detectors are enabled in the config.

## 2. Loader and helper sources

The loader, `quest-el1` and `quest_el1_kexec.ko` are separate from the target kernel.
The local loader base was
[`H2Omeow/quest3s-el1-kexec`](https://github.com/H2Omeow/quest3s-el1-kexec) at
`66ad5b6d2e8f8de964a4e17195fe476baa603aff`. Apply the loader-side patches:

```sh
cd /path/to/quest3s-el1-kexec
git apply --check /path/to/quest3-eureka-va48-handoff/patches/0004-eureka-observer.patch
git apply /path/to/quest3-eureka-va48-handoff/patches/0004-eureka-observer.patch
git apply /path/to/quest3-eureka-va48-handoff/patches/0005-eureka-xnscan-helpers.patch
git apply /path/to/quest3-eureka-va48-handoff/patches/0006-eureka-observer-c47-c56.patch
```

`0004` brings the observer from the upstream baseline to the candidate46 state;
`0006` is the incremental candidate47–56 stability work (telemetry throttling,
finalizer-timeout property, emulated-storage mount helper). `0005` contains the local
`r73_xnscan` changes and adds the `r73_xnscan2` helper source; it is unchanged for
candidate56. Build the loader module against the
**exact stock kernel** you intend to run on: its config, generated headers, toolchain and
recovered `Module.symvers`, with the matching vermagic. The local build used the stock
5.10.246 kernel's data and `scripts/build-module.sh`; follow the upstream loader
documentation for that part. A normal check is the upstream
`scripts/check-module-abi.py`.

The target-side helper modules and their build inputs are not all in this repository.
They come from the upstream loader's `lab/r73/kmod/` and from the target kernel's own
module tree. Rebuild them against the **new target kernel**; do not use the prebuilt
Quest 3S helpers from an unrelated release. In the final initrd the relevant helpers
included `r73_xnscan.ko`, `r73_xnscan2.ko`, `r73_nosuspend.ko`, `r73_compat_config.ko`,
`r73_btf.ko`, the target-built `sensorlock.ko`, and a target/permissive-CFI `wlan.ko`.
Their artifact hashes are listed in [EVIDENCE.md](EVIDENCE.md).

## 3. Initrd assembly

[`tools/build-android-initrd.py`](../tools/build-android-initrd.py) is the as-used
builder with local paths replaced by environment variables. It is reference code: its
inputs are deliberately absent from the repository.

The builder starts from a stock **boot + vendor ramdisk merge with the stock bootconfig
tail**, then:

- removes the stock flat module directory;
- installs the target-built modules named in `configs/modules.load` (266 names) and
  compatible `modules.dep`/alias metadata generated with `depmod`;
- writes `configs/modules.options` as `/lib/modules/modules.options`;
- adds the helper modules and the compiled observer as `/r49-init`;
- creates staging placeholders under `/r70-payload` but **does not** set
  `androidboot.init_rc`, so stock Android init runs normally;
- appends the original bootconfig tail back after the gzip stream.

Environment variables used by the public copy:

| Variable | Meaning |
|---|---|
| `Q3_WORKSPACE` | Local working tree containing `state/gate4` and `upstream/` |
| `Q3_STATE_DIR` | Directory with `base-stock-ramdisk-combined.cpio.gz`, the module lists and `helpers/` |
| `Q3_STAGE_MODULES_DIR` | `lib/modules` staging root with the versioned target module directory and `modules.*` metadata |
| `OBS` | Built observer binary |
| `Q3_PAYLOAD_HEADER` | Upstream `payload_names.h` used only to enumerate dummy staging entries |
| `OUT` | Output cpio.gz path |

The stock ramdisk is extracted from the headset's own `boot_b.img` and
`vendor_boot_b.img`; build that input first, using the upstream loader/initrd
documentation. Do not redistribute vendor firmware or images.

## 4. Device-side preparation

These steps depend on the actual unit. Before doing anything, extract the stock
`/proc/config.gz`, `/proc/bootconfig`, runtime DTB, `/proc/iomem` and the stock modules
from **that** device. Do not blindly reuse another unit's DTB or `/proc/iomem`.

The as-tested plan is preserved in
[`configs/plan-android-device-v7.sh`](../configs/plan-android-device-v7.sh). It expects a
working directory such as `/data/local/tmp/q3a` containing `quest-el1`, `Image.el1`,
`runtime-android.dtb`, `initrd.cpio.gz`, `report.txt`; paths are internal to the headset.
It shows the validated addresses, reservations, disabled nodes and full boot arguments
for this session. The `--delprop` and `--disable` arguments are not cosmetic: bypassing
them changes what the target kernel inherits.

Use the loader in this order:

1. load `quest_el1_kexec.ko` with its device-state options (the local run also set the
   SDAM breadcrumb node, root/stop options, trace path and `allow_tee=1`; see upstream
   `docs/BRINGUP.md` and the original `plan` invocation for the matching loader usage);
2. `report`, `dump-dt`, `plan`, `load`, then `rehearse --steps copy`;
3. only after those pass, `exec --yes` with the deadman configured.

`exec` is the risky step. Always keep a way to power-cycle the headset. Start with the
smallest reversible checks and do not run a mismatched loader or module set. A normal
reboot (or the observer deadman) returns the stock kernel; no partition is written by
this procedure.

## 5. Verify the target

On the target after Android comes up, the useful checks are:

```sh
adb shell cat /proc/version
adb shell getprop sys.boot_completed
adb shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'
adb shell 'logcat -b crash -d | wc -l'
```

The original attempt57 success had the custom kernel in `/proc/version`, `boot_completed=1`,
`com.oculus.vrshell/com.oculus.vrshell.HomeActivity` focused, the display picture visible
in the headset, USB ADB, Wi-Fi internet, an empty crash buffer and the expected Oculus
services running. The later candidate56 check additionally saw emulated storage
`MOUNTED` by ~67 s, vrshell stable and 0 fatal system-process crash records. These are the checks
recorded for those sessions; they are not a guarantee for a fresh attempt.

## 6. What is intentionally absent

- No `Image.el1` or `initrd.cpio.gz` in git and no vendor firmware or stock images.
  The large payload members are only inside the release-signed APK 2.2 attached to the release, with
  hashes in [`../installer/payload.sha256`](../installer/payload.sha256).
- No raw `/proc/kmsg` or dmesg logs; they contain device and network details.
- No generated helper binaries, toolchain or build host.
- The Gate4 Installer app is not a one-click/universal installer: it still needs an
  existing Cleanroot root provider and does not guarantee another unit or firmware.

The source patches and the exact as-tested configs/lists are the reproducible part. See
[EVIDENCE.md](EVIDENCE.md) for hashes of the artifacts that were actually booted.


## Anonymized 2.2 rebuild

For Gate4 Installer 2.2 the kernel was rebuilt with:
`KBUILD_BUILD_USER=builder KBUILD_BUILD_HOST=quest3-build KBUILD_BUILD_TIMESTAMP='Fri Jan  1 15:00:00 UTC 2027'`.
This changes the linux_banner; the resulting Image was then sanitized by replacing
the old build-home prefix with the same-length `/build/anon0` in Image.el1, the decompressed initrd cpio
(recompressed with its original bootconfig tail appended) and quest_el1_kexec.ko. The
`-fmacro-prefix-map`/`-fdebug-prefix-map` flags alone did not remove the remaining BTF/WARN
path strings. See EVIDENCE.md section 0.2 for hashes.
