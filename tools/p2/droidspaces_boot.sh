#!/system/bin/sh
echo "DS_SCRIPT_BEGIN $(date)"
D=/data/local/Droidspaces
mkdir -p $D/bin $D/Containers/alpine
cp /data/local/tmp/droidspaces $D/bin/droidspaces
chmod 755 $D/bin/droidspaces
mkdir -p $D/Containers/alpine/rootfs
if [ ! -e $D/Containers/alpine/rootfs/etc/os-release ]; then
  tar -xzf /data/local/tmp/alpine.tar.gz -C $D/Containers/alpine/rootfs
  echo TAR_RC=$?
fi
$D/bin/droidspaces check >/data/local/tmp/droidspaces-check.txt 2>&1
echo CHECK_RC=$?
timeout 60 $D/bin/droidspaces --name=alpine --rootfs=$D/Containers/alpine/rootfs --hostname=alpine --net=none start
echo START_RC=$?
$D/bin/droidspaces --name=alpine show
echo SHOW_RC=$?
$D/bin/droidspaces --name=alpine run /bin/cat /etc/os-release
echo RUN_RC=$?
$D/bin/droidspaces --name=alpine run /bin/uname -a
echo UNAME_RC=$?
echo DS_SCRIPT_END
