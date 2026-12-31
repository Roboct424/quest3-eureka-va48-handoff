# Provenance and credits

This repository is an independent Quest 3 (`eureka`) port and field report. It builds on
public work by H2Omeow and contributors:

- [`H2Omeow/oculus-linux-kernel`](https://github.com/H2Omeow/oculus-linux-kernel) —
  branch `va48-quest3s`, the base for CPU/GPU VA48, NTSync, KernelSU, Droidspaces
  prerequisites and the Quest 3 source tree. The `handoff/r73` driver branch is by the
  same project and its contributors.
- [`H2Omeow/quest3s-el1-kexec`](https://github.com/H2Omeow/quest3s-el1-kexec) — the EL1
  handoff loader, observer, r73 helpers and bring-up documentation.
- The loader's provenance notes credit `fabianishere/kexec-mod` and previous Quest work;
  see the upstream `PROVENANCE.md` for the full chain.
- The underlying Linux kernel and vendor source carry their own copyright and license
  notices, which are not reproduced here. The patches are against those sources.

Our patches modify those upstream trees. We do not claim authorship of the upstream
design or code and this is not an upstream release. All trademarks belong to their
owners.

Material added in this repository (research notes, configs and deltas) is licensed under
GPL-2.0-only, matching the GPLv2 kernel/loader sources from which the patches are
derived. See `LICENSE`. The upstream projects remain under their own licenses and
copyright.

No proprietary firmware, vendor modules, stock ramdisk content, device logs or binaries
are distributed in this repository.
