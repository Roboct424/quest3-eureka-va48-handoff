#!/system/bin/sh
# Attempt 3: same as go2 plus the UFS pre-handoff quiesce from the r73 recipe:
# disable UFS clock gating and auto-hibernation, keep the controller awake.
LOG=/data/local/tmp/q3a/android-go3.log
exec >>"$LOG" 2>&1
date
echo "GO3_BEGIN"
cd /data/local/tmp/q3a || { echo "CD_FAILED"; reboot; exit 1; }

echo "STATUS_BEFORE"
./quest-el1 status

echo "UFS_QUIESCE_BEGIN"
UFSD=/sys/devices/platform/soc/1d84000.ufshc
[ -d "$UFSD" ] || UFSD=/sys/bus/platform/devices/1d84000.ufshc
echo "UFS_DEV=$UFSD"
for f in clkgate_enable clkscale_enable; do
    if [ -e "$UFSD/$f" ]; then
        echo "UFS_BEFORE $f=$(cat "$UFSD/$f" 2>/dev/null)"
        echo 0 > "$UFSD/$f"
        echo "UFS_SET $f rc=$? after=$(cat "$UFSD/$f" 2>/dev/null)"
    else
        echo "UFS_MISSING $f"
    fi
done
if [ -e "$UFSD/auto_hibern8" ]; then
    echo "UFS_BEFORE auto_hibern8=$(cat "$UFSD/auto_hibern8" 2>/dev/null)"
    if [ -x ./write_uh8 ]; then
        ./write_uh8
        echo "UFS_AUTO_HIBERN8_HELPER rc=$?"
    else
        echo "UFS_AUTO_HIBERN8_HELPER missing"
    fi
    echo "UFS_AFTER auto_hibern8=$(cat "$UFSD/auto_hibern8" 2>/dev/null)"
else
    echo "UFS_MISSING auto_hibern8"
fi
if [ -e "$UFSD/power/control" ]; then
    echo "UFS_BEFORE_POWER_CONTROL=$(cat "$UFSD/power/control" 2>/dev/null)"
    echo on > "$UFSD/power/control"
    echo "UFS_SET_POWER_CONTROL rc=$? after=$(cat "$UFSD/power/control" 2>/dev/null)"
else
    echo "UFS_MISSING power/control"
fi
echo "UFS_QUIESCE_END"
sleep 0.2
timeout 10 sync || true
echo "UFS_SYNC_RC=$?"

echo "DSP_FIRST_BEGIN"
sh ./pre-dsp.sh
echo "DSP_SCRIPT_RC=$?"

echo "WLAN_FIRST_BEGIN"
sh ./pre-wlan.sh
echo "WLAN_SCRIPT_RC=$?"

./property_set_ctx \
    ctl.stop vendor.oculus.hardware.attestation-service \
    ctl.stop vendor.oculus.devicecert-hal-1-0 \
    ctl.stop vendor.oculus.hardware.sensorlock-service \
    ctl.stop gatekeeper-1-0 \
    ctl.stop vendor.keymint-qti \
    ctl.stop qseecom-service
rc=$?
echo "STOP_CLIENTS_RC=$rc"
if [ "$rc" -ne 0 ]; then
    echo "ABORT_CLIENTS_RC"
    reboot
    exit 1
fi
sleep 0.5
for s in vendor.qseecomd vendor.keymint-qti gatekeeper-1-0 \
         vendor.oculus.hardware.attestation-service \
         vendor.oculus.devicecert-hal-1-0 \
         vendor.oculus.hardware.sensorlock-service qseecom-service; do
    echo "STATE_BEFORE_QSEECOMD $s=$(getprop init.svc.$s)"
done

./property_set_ctx ctl.stop vendor.qseecomd
rc=$?
echo "STOP_QSEECOMD_RC=$rc"
if [ "$rc" -ne 0 ]; then
    echo "ABORT_QSEECOMD_RC"
    reboot
    exit 1
fi

# Let init process the stop property; do not wait for slower housekeeping.
sleep 0.3
echo "QSEECOMD_STATE=$(getprop init.svc.vendor.qseecomd)"

timeout 10 sync || true
echo "PRESYNC_RC=$?"

echo "FREEZE_INIT"
kill -STOP 1
echo "INIT_FROZEN"

# No userspace init handles sys.powerctl/reboot now.
echo "UNBIND_BEGIN $(date)"
echo a600000.ssusb > /sys/bus/platform/drivers/msm-dwc3/unbind
echo "UNBIND_RC=$?"
sleep 1
echo "EXEC_BEGIN $(date)"
./quest-el1 exec --yes
rc=$?
echo "EXEC_RETURNED rc=$rc $(date)"
kill -CONT 1
echo a600000.ssusb > /sys/bus/platform/drivers/msm-dwc3/bind 2>/dev/null
timeout 10 sync || true
sleep 2
reboot
