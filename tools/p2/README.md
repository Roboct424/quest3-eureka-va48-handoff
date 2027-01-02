# P2 probe sources

These are the small sources/scripts used for the 2027-01-02 P2 smoke tests.
They are research aids, not production tooling. The full write-up, results and
limits are in [`../../docs/P2-PROGRESS-2027-01-02.md`](../../docs/P2-PROGRESS-2027-01-02.md).

| File | Purpose |
|---|---|
| `va48_stress.c` | Fixed high-address mmap, boundary rejection, mprotect, fork/COW probe |
| `ntsync_test.c` | `/dev/ntsync` semaphore create/wait/release cross-process probe |
| `droidspaces_boot.sh` | Start the Alpine Droidspaces container from the target root context |
| `arch_kde_boot.sh` | Start the Arch KDE Wayland container with GPU + Anland |
| `set_anland_noroot.sh` | Write Anland's consumer preference `use_root=false` for the non-root attempt |

The scripts expect Droidspaces, rootfs images, the Anland APK and test binaries in
device paths such as `/data/local/tmp` and `/data/local/Droidspaces`. The large
rootfs and third-party APKs are not in git. See the reports under
[`../../evidence/p2/`](../../evidence/p2/).
