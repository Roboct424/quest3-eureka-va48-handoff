#!/system/bin/sh
echo "WLAN_STOP_BEGIN"
if grep -q '^wlan ' /proc/modules; then
    rmmod wlan
    echo "rmmod_wlan=$?"
else
    echo "wlan_not_loaded"
fi
sleep 1
if grep -q '^wlan ' /proc/modules; then
    echo "wlan_still_loaded=1"
else
    echo "wlan_loaded=0"
fi
echo "mhi_devices=$(ls /sys/bus/mhi/devices 2>/dev/null | tr '\n' ' ')"
echo "WLAN_STOP_END"
