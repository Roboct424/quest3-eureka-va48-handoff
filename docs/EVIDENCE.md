# Evidence and artifact identity

These are the identifiers recorded for the successful target session (`attempt57`)
from the local working notes. They identify what was tested; they are not a claim that a
new build will produce the same bytes. No raw logs are redistributed.

## 1. Booted software

| Artifact | Size (bytes) | SHA-256 |
|---|---:|---|
| Target image, `Image.hungdiag.el1` | 34,945,536 | `895c00af1f52c56b825d2c0e59f72026e0693e480dab44193d4397a9164521d4` |
| Initrd, `android-candidate-46.cpio.gz` | 30,774,034 | `24bd31f8014724650b50c63b16fc8a183f8d70624e4a3afc2b20264acd2cf257` |
| Device plan, `plan-android-device-v7.sh` | 4,197 | `06fbca6eb641fa8df240845cf3ea53b9aef0d5414e1b45cab5be08654e5852ae` |
| Kernel config, `config.hungdiag.txt` | 198,660 | `3ec1877a37ab19abafd46551ba5a0fc217e00a60fd55a05b40c233458336fddc` |
| Final initrd module list, `lib/modules/modules.load` | 4,277 | `4f75d14ed8e58a52dd1b0cb119f8ffe490c0196aa637f9d029439b3ca32a2bde` |
| Final initrd module options, `lib/modules/modules.options` | 451 | `38d73caf2c59d65d1cb21b23abf46c4b73e5ed318691d90754c742844c3b5fba` |

The plan and config are included in `configs/`. The module list and options above were
extracted from candidate46; the included `configs/modules.load` is the LF-normalized
equivalent (its line content matches, CRLF differs) and `configs/modules.options` is the
same bytes. The two large binary artifacts and the booted initrd are not included.

Embedded image banner:

```text
Linux version 5.10.246-va48-H2O (...) (Android (8508608, based on r450784e) clang version 14.0.7 ...)
#5 SMP PREEMPT Tue Dec 29 16:26:40 MSK 2026
```

`/proc/version` on target reported the same `5.10.246-va48-H2O ... #5 SMP PREEMPT
Tue Dec 29 16:26:40 MSK 2026`. The image export may append module build time details
elsewhere; the kernel string above is the identifying one.

Key helper/module hashes from candidate46 (read back from the final initrd):

| Module | SHA-256 |
|---|---|
| `r73_btf.ko` | `e01989174b7cbfee6b609b819ac50dce510d1b8ebae9586b0b7b7f8153508352` |
| `wlan.ko` | `e286d2ade58c40075cc6c17e2a698e0efb4152b05f401fe1f0636501ac4fdb02` |
| `sensorlock.ko` | `a0699f81d834d655f1cbe5c63384644e6045bb6e4ff1f0edd0f385e27d65afd0` |
| `qcom_dma_heaps.ko` | `a94744c30abef0e93e9cf0f9953447e6076d8559896671c9eda5f047d858f5f6` |
| `ipclite.ko` | `30640728f70dd8942474b2bcc0f0c68096219e1e9eaca6069f92ecc3b4b8abbf` |
| `ufs_qcom.ko` | `538e95d72d3224334cbeb35b4a714771c76e23b94ee619b5c890a7721de2b111` |
| `msm_drm.ko` | `48b12a31d22dd94c94a3f6ff418c08eb3469d9cefe1eeba7dc9f61351063996d` |
| `msm-eva.ko` | `dfce7da8fff1935a58e425c1da08eed93119a4af832716820ccda91ef3d2f9e1` |
| `r73_xnscan.ko` | `c42aa80444a83d986112f4454581dbfbbfc10b3c10a79432a1c9b760c0f6e423` |
| `r73_xnscan2.ko` | `d8e2523886795f6809e65b683a138ca1362bd95d7cb6ed509846cac0faea7c89` |

The `r73_btf.ko` load message was `R73_BTF rc=0 bytes=30375`. The helper later reports its
file size (39,960 bytes) and `rc=-17` because it was already loaded. The source patch for
BakaSU/KernelSU etc. is in the upstream kernel layer, not published here as binaries.

## 2. Successful target observations

From the final session report:

- boot ID `d8f67594-a897-4c72-b379-8ac5d42f9d1a`;
- `sys.boot_completed=1`, about 110 s uptime at verification, still up afterwards;
- focused component `com.oculus.vrshell/com.oculus.vrshell.HomeActivity`;
- picture present on the headset; USB ADB working; Wi-Fi connected and internet reachable;
- crash buffer: **0 entries**;
- `orchestrator`, `mrsystemservice`, both display composer services, SurfaceFlinger and
  `com.oculus.vrshell` running;
- `cp_ms=0`; no display-composer SIGSEGV at boot.

Target log lines selected as corroboration:

```text
kgsl-3d 3d00000.qcom,kgsl-3d0: GPU VA48: SMMU IDR2=0x005511 reports 48-bit/4K support; enabling experimental TTBR0 VA48
kgsl-3d 3d00000.qcom,kgsl-3d0: R73_KGSL default pagetable ret=0 va48=1 iopgtable=1
R73_BTF rc=0 bytes=30375
R73_WDOG boot_completed deadman=600 rc=0 kicks=9
R73_WLAN load rc=0 ms=1036
```

`adb screencap` returned a black frame in VR mode, so the visible-UI evidence is the
picture confirmed on the headset during the session; the black framebuffer capture is
not evidence of a missing UI.

Network identifiers, serials, the complete kmsg and device dumps are intentionally not
published.

## 3. Source identity

| Source | Identity |
|---|---|
| `H2Omeow/oculus-linux-kernel` base | branch `va48-quest3s`, commit `141034bf3dc1e17d39c6681734d4263488e7f2e2`, tree `38f12c1301588dacfadbde7cbf488bff295a6e6d` |
| Local VA48 handoff base | `4815bee51` (`quest3-va48-v2`) on the base tree |
| Local r73 port | `d0981631a` |
| Final `eureka` module fixes | working-tree diff captured as `patches/0003` |
| Loader base | `H2Omeow/quest3s-el1-kexec` commit `66ad5b6d2e8f8de964a4e17195fe476baa603aff` |
| Loader-side observer/helper changes | `patches/0004`, `patches/0005` |
| Upstream source tarball observed | SHA-256 `6df37f62e3cdf94e6c52eaae51d9e4279e0e41807b5b24c54dce2bcd048ad2d2`; extracted tree hash equals `38f12c…` |

Patch SHA-256 values:

| Patch | SHA-256 |
|---|---|
| `0001-va48-base-quest-handoff-and-rpmh.patch` | `63de9e67a6fd9ee93e20759a22cbb10b2254d4b4d13c7d509a776f98d9f0e266` |
| `0002-r73-driver-handoff-port.patch` | `c3bb5eec8978da79f980ee90e9f0212ff4432fa27cb8223419418fc643eb98cc` |
| `0003-eureka-final-module-fixes.patch` | `05cb3e9a294bde25985bae828b767e2fb3de0fd28a674caad1e3d7d1d0fb61b7` |
| `0004-eureka-observer.patch` | `12df7816ce3394fb83b3d0a8e502435cd461535c0b4b96f18d370ae88af0dd4d` |
| `0005-eureka-xnscan-helpers.patch` | `82dd4d93aff2c729341b4852d12c578225e3c54678eccd036f8e63fe940e73d9` |

The observer source hash from the final working copy is
`b5e054cbc0329a18eee496e8b40413b02471ca6b1a71ed9698149bf98fe33af7`; the compiled
`r49-init` entry in candidate46 is 930,336 bytes, SHA-256
`345bcbe3d6c5083bcaf60ae179757e10200506ac82c069a564e54a1b4d800c18`.

The public patch series was checked against a fresh copy of the base tree: all kernel
patches apply in order and the resulting files equal the local as-tested files for the
touched paths. Loader patches apply to the loader base; the resulting observer equals
the as-tested source.

See `evidence/SHA256SUMS` for checksums of the files distributed in this repository.
