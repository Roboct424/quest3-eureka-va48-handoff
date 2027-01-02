# Gate4 Installer APK

Root-powered kexec launcher for the Quest 3 (eureka) r73 target. The first
working app (1.0) drove the attempt57-style handoff; 2.2 is the validated
release embedding candidate56, and 2.4 is the latest experimental earlystorage preview.

## Artifact

- Release asset: [`Gate4Installer-2.2-release.apk`](https://github.com/Roboct424/quest3-eureka-va48-handoff/releases/download/v0.3.0/Gate4Installer-2.2-release.apk)
- SHA-256: `4f9271c54f8457b64ec571baec212d79865fb779e95b3eca9342e5294e8d4264`
- package `com.gate4.installer`, versionCode 13, versionName 2.2
- minSdk 29 / targetSdk 34, release-signed with APK Signature Scheme v2 + v3.
  Release certificate SHA-256: `7e9839cd27bb6fc61f9d30cff666b5c0b54978641ec2c0c7acca7b61d7c93c2b`

**Latest experimental preview — 2.4:** [`Gate4Installer-2.4-release.apk`](https://github.com/Roboct424/quest3-eureka-va48-handoff/releases/download/v0.4.1/Gate4Installer-2.4-release.apk)
— 48,292,874 bytes, SHA-256
`1c3e3f94557a44e29abbc1b9d9f385d257cd495e6a43c2ca65e559038d9dc5ce`, versionCode 15,
same signer. It embeds the earlystorage initrd (`c8e4d7d3...`, 30,776,883 bytes)
instead of the validated `ee8039...` initrd; the rest of the payload is unchanged.
Version 2.4 fixes the previous preview's screen-Awake kexec failure: it no longer
sets `FLAG_KEEP_SCREEN_ON` and now waits for `mWakefulness=Asleep` (sending POWER
if needed) before launching kexec. One post-fix UI-driven boot reached
`boot_completed=1` and remained up at uptime 195 s. It has still not gone through
the 10/10 matrix. Use 2.2 for the validated installation; see
[../docs/RELEASE-v0.4.1.md](../docs/RELEASE-v0.4.1.md) and the superseded
[2.3 notes](../docs/RELEASE-v0.4.0.md).

2.1 was debug-signed, so its signature does not match this release. Uninstall the old app once
(`adb uninstall com.gate4.installer`) before installing 2.2; local app logs/settings are lost.
This remains an experimental research app with an experimental kernel payload; use a recovery path
(a normal reboot returns to stock).

The final P1 state is 2.2 with `finalizer-timeout-ms=600000`, a screen-Asleep
precondition before kexec, the P1.7 cleanup, and a 10/10 short boot matrix
(plus 2/2 after cleanup). The one early vrshell `EXIT_SELF` per boot is stock
baseline and is not a target regression. See
[../docs/RELEASE-v0.3.0.md](../docs/RELEASE-v0.3.0.md) for the full final
change list, residuals and payload hashes.

## What the app does

On launch it shows the current kernel (`5.10.246-gd018cc32fc4f` stock or
`5.10.246-va48-H2O` target) and performs a preflight:

- device is `eureka`
- Android 14 / `oculus/eureka/eureka:14` fingerprint
- kernel is the supported stock build (or already target)
- 11 embedded payload files pass SHA-256 and size checks
- enough free space on /data (payload + 32 MB)
- battery >= 20% or charging
- root: tries `su`, `/data/local/tmp/su`, `/system/bin/su`,
  `/system/xbin/su`, `/debug_ramdisk/su` and requires `uid=0`

"Проверить всё" runs all checks including root.

"Установить target" asks for confirmation, then on a background thread:

1. copies the 11 payload files from the APK's own zip (`assets/payload/…`,
   with a backslash fallback because aapt2 on Windows stored `\` separators)
   to a private temp file, then runs `su -c cp` into `/data/local/tmp/q3a`
   (Cleanroot's su does not forward stdin, so a streaming `cat` yields an
   empty file); scripts and binaries get 0755;
2. runs `sha256sum` on every destination file and compares with the embedded
   hashes;
3. runs `insmod /data/local/tmp/q3a/quest_el1_kexec.ko allow_tee=1
   stop_remoteprocs=pas trace_path=… skip_storage_shutdown=1 sdam_node=… offset=0x6d`;
4. runs plan v7 `plan` and `load`, then checks `quest-el1 status` has
   `loaded=1`;
5. saves the current boot_id, then runs
   `setsid nohup sh /data/local/tmp/q3a/android-go3.sh … &` — the device then
   kexecs into target Android (1-3 min);
6. on any failure the app stops and explains the failing stage. A failure
   after insmod is resolved by rebooting to stock (ordinary reboot).

### Logs, diagnostics, export

- Timestamped log in the app's files (`gate4-installer.log`) and on screen.
  The log includes root probe output, payload checks and every command's
  result (tail of stdout/stderr).
- "Сохранить отчёт" builds a text report: build properties, kernel, boot_id,
  uptime, check results, root probe, dmesg tail and `/data/local/tmp/q3a`
  listing (if root available), and the whole log. It is written through
  MediaStore to `Downloads/Gate4Installer/gate4-report-YYYYMMDD-HHmmss.txt`.
- "Поделиться" opens the Android share sheet with the report text.
- After a kexec the next app start compares boot_id and kernel with the last
  launch and logs whether target is active.

### Safety

- Install is enabled only for eureka + Android 14 + stock
  `5.10.246-gd018cc32fc4f` + payload SHA OK + root + space + battery.
- It never writes partitions. Reboot returns stock.
- The app deliberately does not include a root exploit.

## Build

No Gradle/AndroidX is needed: JDK 17, platform-34 `android.jar` and Android
build-tools with `aapt2`, `d8`, `zipalign` and `apksigner`.

```powershell
$env:ANDROID_BUILD_TOOLS = 'C:\path\to\build-tools\34.0.0'
$env:ANDROID_JAR = 'C:\path\to\platforms\android-34\android.jar'
$env:JAVA_HOME = 'C:\path\to\jdk-17'
powershell -ExecutionPolicy Bypass -File installer\build-apk.ps1 -Clean
```

The build script also accepts `ANDROID_DEBUG_KEYSTORE` (defaults to
`%USERPROFILE%\.android\debug.keystore`, alias/key passwords `android`).
The original release build used the same debug keystore. The script produces
`dist/Gate4Installer-2.1-debug.apk` relative to the repository root.

The seven large/compiled payload members (`Image.el1`, `initrd.cpio.gz`,
`runtime-android.dtb`, `quest-el1`, `quest_el1_kexec.ko`, `property_set_ctx`,
`write_uh8`) are **not committed to git**. They are in the release APK; the
small scripts and their hashes are in this tree so the source can be audited
and a build can be reproduced after supplying the payload from the release.
The full 11-file manifest is [`payload.sha256`](payload.sha256).

Sources: `installer/gate4-installer/src/com/gate4/installer/`
(`MainActivity.java`, `RootShell.java`), manifest in
`installer/gate4-installer/AndroidManifest.xml`, payload in
`installer/gate4-installer/assets/payload/`.

## Root access (Cleanroot)

Cleanroot's rootd originally allowed only peer UIDs `0`, `2000` and its own
app. Gate4 Installer got `[deny] peer uid=10232` and `/data/local/tmp/su`
replied `cleanroot: bad response from rootd`. Cleanroot was then extended with
a package allowlist and a **Root apps** UI (released in the separate
[Cleanroot repository](https://github.com/Roboct424/cleanroot)). After adding
Gate4 Installer there, the in-app probe reports:

`Root: OK /data/local/tmp/su`

The app uses `/data/local/tmp/su` for the whole sequence (uid 0 via rootd).
On the configured Quest 3, Cleanroot's root-on-boot setup brings the provider up
again after each boot, and no manual ADB/timer step is needed during normal use.
Gate4 Installer itself contains no root implementation and still requires that
provider to be active.
Note: Cleanroot su delivers the command but does not forward stdin; that is
why payload copies go through a temp file + `su -c cp` instead of `cat` with
piped stdin (streaming produced an empty file and the SHA check caught it).

## Tested (E2E, 2026-12-31)

- `adb install -r Gate4Installer-1.0-debug.apk` -> Success.
- App auto-preflight on stock: `payload detail: 11/11 ok`, model/build/stock/
  payload/space/battery = true. After tapping "Проверить всё":
  `Root: OK /data/local/tmp/su`.
- Tapped "Установить target" and confirmed the dialog (via adb input while the
  app was foreground). The app log showed:
  - the 11 files copied; `SHA256 OK` for each;
  - `sync rc=0`;
  - `insmod rc=0`; `report.txt rc=0`;
  - `plan rc=0`, `load rc=0` - Image 0x98000000, DTB 0x96000000,
    initrd 0x93000000, 3 segments;
  - `quest-el1 status`: `loaded=1 EL=1 stock-va-bits=39 page-shift=12
    entry=0x98000000 dtb=0x96000000 segments=3`;
  - `go3 rc=0 out=GATE4_LAUNCHED`.
- After kexec, ADB returned and:
  - `/proc/version` = `5.10.246-va48-H2O ... #5 SMP PREEMPT Tue Dec 29 16:26:40 MSK 2026`
  - new boot_id `0d6b564e-b834-4c02-a66e-b8cd61529f41`, `boot_completed=1`,
    uptime ~73s at check;
  - top activity `com.oculus.vrshell/.HomeActivity`;
  - alive: orchestrator, mrsystemservice, both composer services, wificond,
    wpa_supplicant, vrshell;
  - Wi-Fi connected and internet reachable; loadavg 3.42.
- Crash buffer after this boot had 2 SIGABRT tombstones, both from
  `/vendor/bin/toolbox` `modprobe -a ...` (`Modprobe::ParseCfg` / `free`,
  pointer tag) - not Gate4 Installer, vrshell, composer or orchestrator.
  The app process did not crash. Functional services and UI were alive.
  (attempt57 boot had an empty crash buffer; treat this as residual boot-time
  modprobe noise to watch.)

The original app log was captured via `run-as` in the local working notes;
selected facts are recorded in [../docs/EVIDENCE.md](../docs/EVIDENCE.md).

Note: after target boot, `am start` of the app requests the activity but the
2D process does not start from adb without headset focus (spatial window
manager); the package is present (`pm path`). Not needed for the install.

## Post-boot telemetry lag (observed after the E2E target boot, 2026-12-31 22:56-23:01)

After target came up, `telemetry` and `ovr_crashuploader64` consumed 80-100% CPU each:
loadavg rose 5.6 -> 8.4 -> 11.9 by uptime ~250 s. At 22:57:12 `system_server`
died with `FATAL EXCEPTION IN SYSTEM PROCESS: FinalizerWatchdogDaemon -
android.media.MediaPlayer.finalize() timed out after 10 seconds`; it
restarted (new PID), causing the UI freeze the user reported. This is not
Gate4 Installer: its CPU time was ~1-2 s for the payload check.

Telemetry logs showed retrying uploads: `Curl error: [60] SSL peer certificate
... subject name 'ISKRATEL' does not match`, then with Wi-Fi disabled
`Could not resolve host: graph.facebook.com`. Turning Wi-Fi off reduced
loadavg from 11.9 to ~4.7-5.9 but telemetry still held ~100% (retry loop);
turning it back on brought `ovr_crashuploader64` back to ~82-100%.
In the earlier candidate47 run there was no Cleanroot root on target (`rootd not
running`); the app/shell could not stop the native `telemetry` init service:
`setprop ctl.stop telemetry` was denied from adb shell.

Next idea: a candidate47 initrd hook that, after `sys.boot_completed=1`,
SIGSTOPs `telemetry` / `ovr_crashuploader64` (or clears the telemetry queue
on stock before kexec) so the target does not stutter.


## 2027-01-01 update: candidate49 — fix for boot soft reboots and startup load

`Gate4Installer-1.4-debug.apk` embeds candidate49. After the E2E target boot the
system still hit a `FinalizerWatchdogDaemon - MediaPlayer.finalize() timed out
after 10 seconds` fatal in system_server at uptime ~156s (soft reboot, kernel
boot_id unchanged), even after telemetry was throttled (candidate47). A log
showed the MediaPlayer object was stuck in `native_finalize` for >10s and a
repeated missing `android.hardware.media.c2@1.0::IComponentStore/default`.

Mitigations in candidate49:
- candidate47: after boot_completed, `telemetry` and `ovr_crashuploader64`
  threads get nice 19 and CPU affinity 0 via the r49-init observer (no kill).
  R73_TELEM logs the result (e.g. 23/23 and 9/9 threads).
- candidate49: at `init: init second stage started` the observer forks a child
  that (after 2s, enters SELinux ksu domain, joins PID1 mount namespace) runs
  `property_set_ctx dalvik.vm.finalizer-timeout-ms 60000`. zygote starts ~53s
  and reads this via AndroidRuntime -> -XX:FinalizerTimeoutMs=60000.
  R73_FINTO rc=0 val=60000 logged at 51s. This avoids FinalizerWatchdog
  killing system_server for one stuck MediaPlayer finalizer.

Verified after APK-driven kexec (boot_id a3d8f7ad-71ea-4389-8d58-f4009df4dec3):
uptime 354s, system_server still PID 1495, crash buffer fatal count 0,
loadavg 2.28 (idle 441/600), dalvik.vm.finalizer-timeout-ms=60000.
Earlier bad boot: crash at ~156s; loadavg ~9-11.
Selected facts are recorded in [../docs/EVIDENCE.md](../docs/EVIDENCE.md).

Note: the property is set early on every target boot by the initrd observer
(not persisted on stock); the finalizer timeout applies system-wide on target.


## 2027-01-01 late: candidate56 / APK 2.1 - emulated storage fix removes vrshell boot loop

After candidate49 stopped system_server soft reboots, the UI still stuttered ~3 minutes.
Root cause found in ApplicationExitInfo / logcat: emulated storage stayed UNMOUNTED
(`StorageManagerService: Reporting emulated;0 unmounted due to system locked`,
`System unlocked users: []`). `com.oculus.vrshell` then did:
`E/ClayContext: Critical FileSystemError detected, calling System.exit ... at ClayContext.getExternalFilesDir`
-> ApplicationExitInfo reason=1 EXIT_SELF. vrshell restarted ~57 times until storage mounted at ~260 s.

Fix in candidate50..56: r49-init forks a child at `sys.boot_completed=1`; it calls
r73_sh_enter_ksu(), setns(/proc/1/ns/mnt), setgid(2000), setuid(2000), setcon
u:r:shell:s0, then execs /system/bin/sh with the zygote64 environ copied. The shell
runs `input keyevent 224` and loops `sm mount 'emulated;0'` up to 80 s until
`sm list-volumes` shows mounted. Critical details:
- volume id has a semicolon: must quote `'emulated;0'`;
- /system/bin/sm is a shell script doing `export CLASSPATH=/system/framework/sm.jar;
  exec app_process ... com.android.commands.sm.Sm`; app_process needs the zygote
  environment (BOOTCLASSPATH etc.), not just PATH/ANDROID_ROOT/ANDROID_DATA;
- child must be uid2000 + u:r:shell:s0 (like adb shell); ksu/root uid0 context failed;
- added SELinux rules kernel->shell and ksu->shell dyntransition.
Note: ordering was ksu -> setns -> drop uid/gid -> setcon shell -> exec sh.
- guidebook disabled via pm disable-user did NOT stop the loop (loop continued).

Verified after candidate56 via kexec:
- at uptime ~67 s volume became MOUNTED automatically, `/storage/emulated/0` appeared;
- vrshell PID 3081 stable, no more EXIT_SELF (latest 20:50:37, before mount);
- at uptime 108 s: loadavg 2.67, system_server PID1492, FATAL0,
  dalvik.vm.finalizer-timeout-ms=60000.
Selected facts are recorded in [../docs/EVIDENCE.md](../docs/EVIDENCE.md).

Known cosmetic issue in the 2.1 build: the app's subtitle and the confirmation
dialog still say `candidate46`, although its embedded initrd really is
candidate56 (the embedded initrd SHA-256 above and the device `r49-init` hash
confirm it). This does not affect the install path.
