# As-tested configuration

These files are the saved inputs from the successful `attempt57` setup. They are
Quest 3 `eureka` / stock build `52433670048800520` specific.

| File | Purpose |
|---|---|
| `quest3-eureka-5.10.246-va48-h2o.config` | Final `.config` used for the `Image.hungdiag.el1` build. It includes VA48, GPU VA48, NTSync, KernelSU, Droidspaces prerequisites, permissive CFI, forced module load and hung-task detectors. |
| `modules.load` | The 266 module names found in the final `candidate46` initrd, in load order. Extracted byte-for-byte (then LF-normalized) from the initrd. Includes helpers such as `r73_btf.ko` and `msm-eva.ko`. |
| `modules.options` | Final `/lib/modules/modules.options`; the `msm_drm ... r73_cp_ms=0` line is the display fix that took effect. |
| `plan-android-device-v7.sh` | The as-tested device plan script. It contains this session's addresses, reservations, DT edits and full boot arguments. It is an example and **not a universal plan**. |

The plan sets `androidboot.selinux=permissive enforcing=0`, but SELinux stayed enforcing;
those settings did not work on this target. `cp_ms=0` is a bring-up/debug setting.

See [../docs/EVIDENCE.md](../docs/EVIDENCE.md) for hashes. The initrd and image binaries
themselves are not in this repository.
