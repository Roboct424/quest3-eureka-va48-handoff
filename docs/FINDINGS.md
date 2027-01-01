# Technical findings

This document records what was built and verified for Quest 3 `eureka`, and separates
the observed successful boot from features that are only compiled in.

> **Later update (2027-01-01).** This document is the original `attempt57` /
> `candidate46` baseline and remains the account of the kernel-side bring-up. The
> on-device Gate4 Installer, Cleanroot allowlist/capability work and candidate47–56
> boot-stability changes are in [UPDATE-2027-01-01.md](UPDATE-2027-01-01.md). Where
> this document says "one successful session" or "not yet tested", read those as the
> state at that baseline; the update states what changed.

## 1. Baseline and target

| Item | Value |
|---|---|
| Device | Quest 3, `eureka`, 8 GB RAM |
| Android / Horizon OS | Android 14, build `52433670048800520` |
| Stock kernel | `5.10.246-gd018cc32fc4f`, VA39, 3-level page tables |
| Boot state before the work | slot `_b`, `locked`, verified `green` |
| Root used for staging | Cleanroot `0.8.1-cleanroot-alpha`; working su shim in `/data/local/tmp/su` |
| Stock kexec support | `CONFIG_KEXEC` and `CONFIG_KEXEC_FILE` not set |
| Target kernel | `Linux 5.10.246-va48-H2O #5 SMP PREEMPT Tue Dec 29 16:26:40 MSK 2026` |
| Compiler | Android clang r450784e (14.0.7), LLD 14.0.7 |
| Target layout | 4 KiB pages, 4-level page tables, `CONFIG_ARM64_VA_BITS=48` |

The injected image is a modified Meta/vendor Linux 5.10.246 tree, not a kernel written
from scratch. It identifies itself honestly as `5.10.246-va48-H2O`; it does not pretend
to be the stock version string.

## 2. Source stack

The reusable source base is the public
[`H2Omeow/oculus-linux-kernel`](https://github.com/H2Omeow/oculus-linux-kernel)
branch `va48-quest3s`.

| Layer | Identity | What it adds |
|---|---|---|
| Upstream VA48 snapshot | commit `141034bf3dc1e17d39c6681734d4263488e7f2e2`; tree `38f12c1301588dacfadbde7cbf488bff295a6e6d` | CPU user VA48, GPU VA48, NTSync, KernelSU, Droidspaces prerequisites and the Quest 3 source base |
| Local VA48 handoff base | local commit `4815bee51` (tag `quest3-va48-v2`) on top of that tree | `quest_handoff` early-init deadman/banner; RPMh warm-handoff cleanup; target config work |
| r73 port | local commit `d0981631a` | `handoff/r73` driver diff ported onto the 5.10.246 tree: 72 files, +13,748 / -487 lines |
| Final module fixes | `patches/0003` (working-tree diff) | eureka-specific adoption fixes and UFS diagnostics in four files |
| Loader adaptations | `patches/0004`, `patches/0005` | eureka observer behaviour and modified/additive xnscan helper modules |

`patches/0002` covers, among other subsystems, clocks, regulators, RPMh votes,
interconnect, SMMU, UFS and its inline crypto, USB/DWC3, mailbox, display RSC/DSI, GPU
GMU/KGSL, the secure-world bridge, reboot safety and the observer SELinux rule set.
Most of these options are module parameters named `handoff_*`, `r70_*` or `r73_*`; the
upstream `tools/quest3s/R73_HANDOFF.md` in that patch explains them.

The final config is preserved in
[`configs/quest3-eureka-5.10.246-va48-h2o.config`](../configs/quest3-eureka-5.10.246-va48-h2o.config).
Important enabled options include `CONFIG_ARM64_VA_BITS=48`, `CONFIG_PGTABLE_LEVELS=4`,
`CONFIG_ARM64_4K_PAGES=y`, `CONFIG_QCOM_KGSL_GPU_VA48=y`, `CONFIG_NTSYNC=y`,
`CONFIG_KSU=y`, namespace/cgroup/overlay/binderfs support, and the hung-task and
lockup detectors. `CONFIG_CFI_PERMISSIVE=y` and `CONFIG_MODULE_FORCE_LOAD=y` are also
set. Kernel modules used on target were rebuilt from the same target build and installed
with matching module metadata; old stock modules are not assumed compatible.

## 3. Boot path

1. The stock kernel boots with Cleanroot available. A loader module built against the
   exact stock 5.10.246 ABI is loaded into it.
2. Reversible planning is done first: `report`, runtime DTB dump, `plan`, `load` and a
   `rehearse --steps copy` without execution. The plan covers the image, runtime DTB,
   initrd, memory reservations and the 20 removed interconnect properties used by the
   handoff (see the as-tested plan script).
3. `exec` jumps to the target kernel at EL1. No boot partition is changed. The stock
   hardware state is still present and active.
4. The target initrd's observer runs as `/r49-init`. It loads the rebuilt modules in a
   controlled order, keeps a deadman heartbeat, writes breadcrumbs to the persistent log,
   then execs Android's normal `/init`. `androidboot.init_rc` is deliberately not set,
   so the stock Android init scripts handle the userspace.
5. Android brings up the vendor HALs, SurfaceFlinger, display composers, `vrshell` and
   the rest of Horizon OS. A normal reboot or the deadman returns to the stock kernel.

The tested target side was `android-candidate-46.cpio.gz` with
`plan-android-device-v7.sh`; the preserved plan is in
[`configs/plan-android-device-v7.sh`](../configs/plan-android-device-v7.sh).
It is an **as-tested example**, not a universal device script: paths, the runtime DTB
and the stock files must come from the specific headset.

## 4. What the successful target boot needed

These are the cumulative fixes present in the successful build. They were found by
iterating on observed target logs; the final session is the evidence, not a controlled
ablation of each line.

### 4.1 Device-tree and boot arguments

- The DTB is adjusted for the handoff: `qseecom` and `mem_dump` nodes are disabled in the
  target plan and interconnect properties are removed from the SMMU, USB and UFS nodes.
  A fixed `linux,cma` reservation was added to the Android runtime DTB copy.
- Boot arguments include `regulator_handoff=1`, `clk_ignore_unused`,
  `quest.observer_policy=1`, `arm_smmu.handoff_adopt=1`, `rdinit=/r49-init`,
  `quest_handoff.deadman=60`, `handoff.wait=5`, `qcom_rpmh.handoff_skip_votes=1`,
  `qcom_rpmh.handoff_bypass=1`, `ufshcd.handoff_crypto_one_shot=1`,
  `msm_drm.r73_cp_ms=0` and `reboot=w` (full list is in the plan script).
- The plan script also contains `androidboot.selinux=permissive enforcing=0`. On the
  tested target SELinux remained enforcing: the log still showed `permissive=0`.
  Those arguments did not achieve a permissive policy and must not be treated as a
  security change that worked.

### 4.2 qcom DMA heaps

`qcom_dma_heap_probe` skips the `HEAP_TYPE_SECURE_CARVEOUT` heap after the handoff.
Creating/zeroing that heap caused a stage-2 external abort in this configuration. The
other heaps, including the qseecom heap, are still created. This is the functional
change in `patches/0003`.

### 4.3 UFS and encrypted `/data`

- `ufshcd.handoff_crypto_one_shot=1` adopts the already-configured wrapped-key inline
  crypto state. UFS inline-crypto adoption is required for `/data` under
  dm-default-key.
- The observer's UFS child disables runtime `clkscale_enable`, `clkgate_enable` and
  `auto_hibern8` after the handoff. Reconfiguring the adopted controller later caused a
  UIC power-mode timeout (-110).
- The as-tested `ufshcd.c` additionally skips re-negotiating the power mode when the
  controller was adopted, and logs detailed `R73_UFS_*` breadcrumbs. `patches/0003`
  preserves both the functional skip and those diagnostic prints. The prints are noisy
  development instrumentation, not required feature code.

### 4.4 Display composer crash

The early display path left checkpoint sleeps at their default. The final module
options set `msm_drm r73_cp_ms=0` (and `options msm_drm ... r73_cp_ms=0` reaches the
actual module load; the duplicate boot-argument route alone did not). The observer also
tries to write `0` to `/sys/module/msm_drm/parameters/r73_cp_ms`; in the successful run
that sysfs attempt returned `-ENOENT`, while the module option took effect. With
`cp_ms=0`, the early display-composer SIGSEGV and the crash-uploader storm disappeared.
`cp_ms=0` is a bring-up/debug choice, not a performance recommendation.

### 4.5 Sensorlock, BPF BTF and EVA

- `sensorlock.ko` (rebuilt with the target configuration) is included in the initrd and
  late-loaded by the observer when zygote starts. This removes the
  `Could not open sensorlock device` error.
- `r73_btf.ko` supplies `/sys/kernel/btf/vmlinux` for Meta orchestrator's CO-RE BPF
  program. It is in the final module list and loads in the module loop
  (`R73_BTF rc=0 bytes=30375`). Without it, orchestrator aborted about every five
  seconds with a BPF load failure.
- `msm-eva.ko` is included, so CVP/EVA initialises (`R73_CVP queues rc=0`,
  `boot_firmware rc=0`). Without it `mrsystemservice` aborted about every five seconds
  in Hexagon CVP initialisation. `msm_video.ko` is not loaded; upstream documentation
  reports that its queues do not come up in handoff mode. Loading EVA/CVP is not the
  same as having working video codecs.

### 4.6 Wi-Fi, ADB and the observer adaptations

- `wlan.ko` (built with permissive-CFI target settings) is included as a helper and
  loaded after boot. The upstream observer waited for `R70_ANDROID_BOOT_COMPLETED`, which
  this kernel does not print, so the eureka observer also accepts its own
  `R73_WDOG boot_completed` message. The successful log shows `R73_WLAN load rc=0`.
- The upstream observer's ACM gadget is disabled before Android starts. If ACM stays
  bound to the UDC, Android's `g1` cannot bind and `adbd` waits forever for
  `FUNCTIONFS_BIND`. With ACM released, USB ADB works on target.
- Other eureka observer changes keep the deadman alive during the quiet second-stage
  boot (up to 600 s), scan no-execute pages before placing module text, mount `/proc`
  for VM tuning, lower `min_free_kbytes` and drop caches before module loading, and turn
  off UFS runtime scaling. They are in `patches/0004`.

### 4.7 Auxiliary changes in the final module tree

`patches/0003` also changes the IPClite helper to log and ignore a failed
hypervisor `ipcmem` access-control assignment. After the EL1 handoff the memory is
already shared with the CDSP and the call is refused. The final initrd's `ipclite.ko`
matches this source. This was incidental to the final bring-up, but is part of the
as-tested state and is included so the patch stack is faithful.

### 4.8 xnscan helpers

`patches/0005` contains the local changes to the upstream `r73_xnscan` helper and the
added `r73_xnscan2` variant. After the handoff some pages remain readable/writable but
non-executable at stage 2; module text that lands on one slides through the whole page
without executing it. The helpers find and hold those pages before driver text is
placed. The final initrd's `r73_xnscan.ko` and `r73_xnscan2.ko` match the artifacts
built from these sources. The exact in-kernel algorithm and caveats are documented in
the source headers from upstream.

## 5. What was observed on the original successful target session

The final report records the following on the running target (`attempt57`):

- `/proc/version`: `Linux version 5.10.246-va48-H2O ... #5 SMP PREEMPT Tue Dec 29 16:26:40 MSK 2026`
- `sys.boot_completed=1`; boot ID `d8f67594-a897-4c72-b379-8ac5d42f9d1a`;
  uptime about 110 s at verification and still up afterwards.
- Headset display had a picture; `mCurrentFocus` was
  `com.oculus.vrshell/com.oculus.vrshell.HomeActivity`.
- ADB over USB worked on the target.
- Wi-Fi was connected and an internet ping succeeded (specific network details are
  intentionally omitted from this public repository).
- The crash buffer had **0 entries** after boot.
- `orchestrator`, `mrsystemservice`, both display composer services, SurfaceFlinger
  and `com.oculus.vrshell` were running.
- `cp_ms=0` was active and there was no composer SIGSEGV at boot.
- KGSL reported
  `GPU VA48: SMMU IDR2=0x005511 reports 48-bit/4K support; enabling experimental TTBR0 VA48`
  and `R73_KGSL default pagetable ret=0 va48=1 iopgtable=1`.

`adb screencap` returns a black frame in VR mode on this setup, so the visible-UI
evidence is the on-headset picture confirmed during the session, not a captured
screenshot. Raw kmsg and device-specific dumps are not published.

## 6. Limits and open questions

- **At the original baseline, one successful target session on one headset.** Later
  app-driven candidate49/56 sessions are in the update, but a long-run stability
  study and repeat rate still were not established. Upstream r73 documentation notes
  that not every 3S boot succeeds; do not assume reliability on Quest 3 from these
  sessions.
- **DroidDeck / SteamVR / Proton / VRChat were not part of the final result.** CPU VA48
  and NTSync are built in, and GPU VA48 was enabled in the target log, but a dedicated
  high-user-address test, NTSync exercise, container run and PC VRChat launch remain to
  be done. This image is groundwork for those tests, not proof that they work.
- **SELinux remained enforcing.** The permissive boot arguments did not take effect.
- **`msm_video.ko` is not loaded.** EVA/CVP initialises, but video codec queues do not.
- **Camera passthrough / mixed reality was slow** (about 10 s per frame by user
  observation); not investigated.
- **The source state is not cleaned up for production.** The authenticated source
  contains permissive CFI, forced module loading, KernelSU and loud UFS/observer
  diagnostic prints. Those are deliberate bring-up tools. Review and harden before
  relying on it for anything else.
- **Upstream r73 caveats are inherited unless shown otherwise.** In particular,
  upstream documentation reports a GPU/GMU hang when Mesa rendering runs in a
  Droidspaces container and notes that not every boot succeeds. Containers and Mesa
  rendering were not tested in this Quest 3 result.
- **No partition is changed and no permanent unlock is required by this path.** A normal
  reboot returns to stock. That also means the work does not persist across a reboot.
- **No upstream review or endorsement.** These are local patches against moving
  branches; check upstream history before rebasing.

## 7. Next useful work

1. Run a small VA48 userspace probe on device (high hint, near-2^48 and boundary
   rejection) and NTSync tests; record results instead of inferring from config.
2. Bring up a Droidspaces container, then Mesa/KDE, then SteamVR/Proton/FEX on a
   separate account; verify the GPU-hang limitation and the passthrough cameras.
3. Clean the UFS diagnostics out of a separate patch and compare boot reliability.
4. Run the reversible ladder on a second Quest 3 with the same stock build to test
   whether the image is reproducible across units.
5. Send the eureka port, evidence and remaining failures upstream to the VA48/r73
   authors.
