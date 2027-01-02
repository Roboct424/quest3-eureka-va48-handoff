#!/system/bin/sh
exec > /data/local/tmp/arch-boot.txt 2>&1
echo "ARCH_BOOT_BEGIN $(date)"
D=/data/local/Droidspaces
mkdir -p $D/bin $D/Containers/arch/rootfs
cp /data/local/tmp/droidspaces $D/bin/droidspaces
chmod 755 $D/bin/droidspaces
if [ ! -e $D/Containers/arch/rootfs/etc/os-release ]; then
  echo "EXTRACT_BEGIN $(date)"
  tar -xJf /data/local/tmp/arch-kde.tar.xz -C $D/Containers/arch/rootfs
  echo "TAR_RC=$?"
  echo "EXTRACT_END $(date)"
fi
ls -l $D/Containers/arch/rootfs | head -20
$D/bin/droidspaces check > /data/local/tmp/arch-check.txt 2>&1
echo "CHECK_RC=$?"
timeout 120 $D/bin/droidspaces --name=arch --hostname=arch --rootfs=$D/Containers/arch/rootfs --net=nat --dns=1.1.1.1,8.8.8.8 --gpu --anland --allow-sandboxing start
echo "START_RC=$?"
$D/bin/droidspaces --name=arch show
echo "SHOW_RC=$?"
sleep 10
$D/bin/droidspaces --name=arch run /bin/cat /etc/os-release
echo "OSRC=$?"
$D/bin/droidspaces --name=arch run /bin/uname -a
echo "UNAMERC=$?"
$D/bin/droidspaces --name=arch run /bin/sh -c 'ls -l /usr/bin/kwin_wayland /usr/bin/startplasma-wayland 2>&1; pacman -Q mesa kwin plasma-desktop 2>&1 | head -5'
echo "DESKTOPRC=$?"
$D/bin/droidspaces --name=arch run /bin/sh -c 'ps -A | head -20'
echo "PSRC=$?"
echo "ARCH_BOOT_END $(date)"
