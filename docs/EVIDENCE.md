# Evidence and artifact identity

These are identifiers recorded for the final `v0.3.0` / Gate4 Installer 2.2 work and
the historical baseline sessions (`attempt57`, `candidate46`; then `candidate56`,
Installer 2.1). They identify what was tested; they are not a claim that a new build
will produce the same bytes. No raw logs are redistributed.

P2 test results recorded after this release are in
[P2-PROGRESS-2027-01-02.md](P2-PROGRESS-2027-01-02.md). The two P2 probe binaries
and the later installer 2.3 preview are not part of the v0.3.0 verified artifact set.

## 0.2. Final v0.3.0 state (2027-01-02): Gate4 Installer 2.2 / P1

| Artifact | Size (bytes) | SHA-256 |
|---|---:|---|
| `Gate4Installer-2.2-release.apk` | 48,288,778 | `4f9271c54f8457b64ec571baec212d79865fb779e95b3eca9342e5294e8d4264` |
| `Image.el1` (sanitized, banner builder@quest3-build) | 34,945,536 | `01577c07426ba9273c353810694f8a27066375d40545ec0db667a7f5edb31fa6` |
| `initrd.cpio.gz` (recompressed after path sanitization) | 30,776,470 | `ee8039f81612718759b42ad6fffdce1a4580736d3063254fac647ddb534532dd` |
| `quest_el1_kexec.ko` (path-sanitized) | 2,674,424 | `4ad40b61b9972b82827326ee5a5198e342d55be9a7d215b1fc88bd40cc25776e` |
| `r49-init` inside initrd | 931,088 | `4f5be5fab8463c981208dd2684eaed8b000ec932d3e3c68202eeba2c9c9ee8a3` |

Release certificate SHA-256: `7e9839cd27bb6fc61f9d30cff666b5c0b54978641ec2c0c7acca7b61d7c93c2b`; versionCode 13, versionName 2.2;
release-signed v2+v3; signature changed from the debug-signed 2.1 so the old app must be uninstalled.
Anonymization: kernel rebuilt with KBUILD_BUILD_USER=builder, KBUILD_BUILD_HOST=quest3-build,
KBUILD_BUILD_TIMESTAMP Fri Jan 1 15:00:00 UTC 2027; final banner `5.10.246-va48-H2O #10` shows
`builder@quest3-build`. The remaining absolute source-path strings were replaced same-length
(the old build-home prefix -> `/build/anon0`) in Image, initrd cpio and kexec.ko; all 11 payloads
scan clean for the original build username, hostname and home prefix. `-fmacro-prefix-map` alone
did not remove them.
`PAYLOAD_TOTAL` is 71,372,119. `android-go3.sh` changed to bound sync calls with
`timeout 10` and has SHA-256
`1bc5855159f0c5cc56e6ca817c9154a296df82d11c8fd8eb724d336043b48c2d`.
The other seven payload files are unchanged from 2.1; the full list is
`installer/payload.sha256`.

P1 validation (2027-01-02):

- **10/10 boot matrix PASS** with screen-Asleep precondition and finalizer timeout
  **600000**: `boot_completed` in ~75-80 s, emulated storage MOUNTED, uptime
  ~301 s, `fatal_system=0`, `crash_signals=0`, stable vrshell PID; 10 distinct
  boot IDs.
- **Post-cleanup 2/2 PASS** at uptime ~302 s. Run 1 recorded one unidentified
  `crash_signals=1`; run 2 recorded 0. This single signal remains an accepted
  residual; target lacked root access to tombstones.
- **P1 accepted for vrshell:** the single early `EXIT_SELF` is stock baseline.
  On a stock boot at 11:18:41 a new vrshell exit record (`pid=2317 EXIT_SELF`)
  appeared while vrshell resumed as PID 3191 and `system_server` 1503 ran. It is
  not the old multi-restart loop and not a target-kernel regression.
- Earlier residuals kept for the record: the first 2.2 control boot had two
  zygote_secondary `app_process32` SIGSEGV tombstones during libhwui constructors;
  the first app-driven candidate46 run had two `toolbox modprobe` SIGABRT
  tombstones. The 10/10 matrix had no `crash_signals`.

The first P1 matrix attempt had a kgsl/GMU fault and returned to stock
(`crash_unknown`); it was not retried until the screen-Asleep precondition and
finalizer-timeout change were applied. That failure remains in the research record
and is the reason the final validation procedure specifies the precondition.

## 0. 2027-01-01: on-device Gate4 Installer 2.1 / candidate56

| Artifact | Size (bytes) | SHA-256 |
|---|---:|---|
| `Gate4Installer-2.1-debug.apk` (release asset) | 48,288,978 | `bd81f3051ce3963c6343dcf5be44b023d2a08d382cd89aacab89f5bd0ec2ce2d` |
| `android-candidate-56.cpio.gz` | 30,775,995 | `856f4bbdc7242a45c579ace259cb0c361998a138c2926ebc43367ceceaa16bd0` |
| observer source for candidate56, `r49-init` | 335,755 / 931,088 | source `d68cc4c52c2cb8e1bf958bf7ce633faeda0fe563e9e9ba15c080e3cd3083e8b3`; binary `00aa85b59548ac4f9cc3fdd6e1410ae2b6dae11b86f91512a8c9d3ce990dfc13` |
| incremental observer patch `0006` | 11,467 | `8d320a840e6681a3f7fa0233b8a81ed5c6d164249dba7de0af7ec2b1239d0556` |

The APK is package `com.gate4.installer`, versionCode 12, versionName 2.1,
minSdk 29 / targetSdk 34, debug-signed (v3). It embeds 11 payload files whose
hashes are in `installer/payload.sha256`; the embedded `Image.el1` is still
the original kernel image `895c00af…`. The candidate56 initrd is 30,775,995 bytes;
its module list, module options and all listed helper module hashes are the same as
candidate46. Only `r49-init` changed.

Selected verification from the 2027-01-01 runs (full logs not published):

| Check | Candidate49 (APK 1.4) | Candidate56 (APK 2.1) |
|---|---|---|
| boot ID at check | `a3d8f7ad-71ea-4389-8d58-f4009df4dec3` | `a321d84f-1108-4482-bedf-5538c12ec1f2` |
| `system_server` | PID 1495 at uptime ~354 s | PID 1492 at uptime ~108 s |
| fatal system-process crash records | 0 for system_server | 0 |
| `dalvik.vm.finalizer-timeout-ms` | 60000 | 60000 |
| load average at check | 2.28 | 2.67 |
| emulated storage | not recorded as fixed here | MOUNTED by ~65–67 s |
| vrshell | not yet fixed | PID 3081 stable after mount |

The first app-driven candidate46 E2E run had boot ID
`0d6b564e-b834-4c02-a66e-b8cd61529f41`, uptime ~73 s at check, and 2 SIGABRT
tombstones from `/vendor/bin/toolbox` modprobe (not from the installer or the
UI processes); this was a residual boot-time issue to watch, not a clean zero-crash
boot. Candidate49/56 checks above are the later stability evidence.

The candidate49 APK 1.4 SHA-256 was
`4a97e5c57c664c82e85a0c0542df9cc29f6917d70ebb6cbd2fb80c496835f790` (not attached here).
The 2.1 APK also reports an embedded candidate56 initrd; two visible UI strings still
say `candidate46` (cosmetic only).

## 1. Original baseline booted software (attempt57, candidate46)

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
| Loader-side observer/helper changes | `patches/0004`, `patches/0005`; observer update to candidate56 in `patches/0006` |
| Upstream source tarball observed | SHA-256 `6df37f62e3cdf94e6c52eaae51d9e4279e0e41807b5b24c54dce2bcd048ad2d2`; extracted tree hash equals `38f12c…` |

Patch SHA-256 values:

| Patch | SHA-256 |
|---|---|
| `0001-va48-base-quest-handoff-and-rpmh.patch` | `63de9e67a6fd9ee93e20759a22cbb10b2254d4b4d13c7d509a776f98d9f0e266` |
| `0002-r73-driver-handoff-port.patch` | `c3bb5eec8978da79f980ee90e9f0212ff4432fa27cb8223419418fc643eb98cc` |
| `0003-eureka-final-module-fixes.patch` | `05cb3e9a294bde25985bae828b767e2fb3de0fd28a674caad1e3d7d1d0fb61b7` |
| `0004-eureka-observer.patch` | `12df7816ce3394fb83b3d0a8e502435cd461535c0b4b96f18d370ae88af0dd4d` |
| `0005-eureka-xnscan-helpers.patch` | `82dd4d93aff2c729341b4852d12c578225e3c54678eccd036f8e63fe940e73d9` |
| `0006-eureka-observer-c47-c56.patch` | `8d320a840e6681a3f7fa0233b8a81ed5c6d164249dba7de0af7ec2b1239d0556` |

The observer source hash from the candidate46 baseline is
`b5e054cbc0329a18eee496e8b40413b02471ca6b1a71ed9698149bf98fe33af7`; the compiled
`r49-init` entry in candidate46 is 930,336 bytes, SHA-256
`345bcbe3d6c5083bcaf60ae179757e10200506ac82c069a564e54a1b4d800c18`.
The candidate56 observer source is `d68cc4c5…` and its `r49-init` is `00aa85b5…`
(sizes and full hashes in section 0); `0006` applies after `0004` to reach it.

The public patch series was checked against a fresh copy of the base tree: all kernel
patches apply in order and the resulting files equal the local as-tested files for the
touched paths. Loader patches apply to the loader base; `0004` then `0006` produce the
candidate56 observer equal to the as-tested source. `0005` was verified separately
against the same loader base and is unchanged by the candidate56 update.

See `evidence/SHA256SUMS` for checksums of the files distributed in this repository.


## 2027-01-02: finalizer 600000 + screen-Asleep precondition; P1 matrix 10/10

After a screen-Asleep precondition before kexec and observer `dalvik.vm.finalizer-timeout-ms=600000` (was 60000), a 10-boot matrix passed 10/10: each reached boot_completed (~75-80 s), storage MOUNTED, uptime ~301 s, fatal_system=0, crash_signals=0, vrshell PID stable, prekexec=Asleep. APK 4f9271c54f8457b64ec571baec212d79865fb779e95b3eca9342e5294e8d4264; initrd ee8039f81612718759b42ad6fffdce1a4580736d3063254fac647ddb534532dd (30,776,470 B); r49-init 4f5be5fa...; msm_kgsl unchanged from candidate56. Each boot still records one vrshell EXIT_SELF (not a loop).


## 2027-01-02 cleanup P1.7 + timeout sync

UFS R73_UFS pr_emerg -> pr_debug; ufs_qcom.ko rebuilt. android-go3.sh bounded all sync calls with timeout 10. After cleanup, 2/2 validation boots PASS at uptime ~302 (fatal0; run1 had 1 crash_signals, run2 0). APK 65b5a936...; initrd ee8039f8... (30,776,470 B); PAYLOAD_TOTAL 71,372,119.


## P1 closure: vrshell single EXIT_SELF is stock baseline

Comparison 2027-01-02 11:18 MSK: on target boot after 8.3h (uptime 29916 s) latest vrshell exit was 03:00:20 pid2273 EXIT_SELF. After adb reboot to stock a new vrshell exit appeared at 11:18:41 pid2317 EXIT_SELF while vrshell resumed (PID3191) and system_server1503 ran. Therefore one early vrshell EXIT_SELF per boot is stock behavior, not a target-kernel regression. P1 is accepted with that baseline. Final cleanup build APK 4f9271c5...; initrd ee8039f8... (same validated content as before; APK rebuild hash differs because of build nondeterminism).
