# Tools

## `build-android-initrd.py`

Reference copy of the local initrd builder with paths configurable through environment
variables. It is not standalone: stock ramdisk inputs, staged target modules, helper
modules, an observer build and `payload_names.h` come from your own working tree and
from the upstream projects. See
[`../docs/REPRODUCING.md`](../docs/REPRODUCING.md#3-initrd-assembly).

It intentionally does **not** set `androidboot.init_rc`: the observer is the first
userspace program, and then Android's normal `/init` scripts run. It creates dummy
`r70-payload` entries because the observer's payload staging gate expects them.

The same builder produced candidate56 after compiling the observer with the candidate47–56
changes (`patches/0006`) into the `OBS` binary; candidate56 has the same module list and
options as candidate46 (the script in this tree still has the candidate46 defaults).

No generated helper modules are distributed here. Build them from the upstream
`quest3s-el1-kexec` sources against the same target kernel; the tested source deltas are
in `patches/0004-eureka-observer.patch` and
`patches/0005-eureka-xnscan-helpers.patch`.
