#!/system/bin/sh
# Stop ADSP and CDSP cleanly through stock remoteproc so the target can cold-start them.
echo "DSP_STOP_BEGIN"
for want in cdsp adsp; do
    for r in /sys/class/remoteproc/remoteproc*; do
        [ -d "$r" ] || continue
        name=$(cat "$r/name" 2>/dev/null)
        case "$name" in
            *remoteproc-$want)
                echo "found $want $r state=$(cat "$r/state" 2>/dev/null)"
                if [ "$(cat "$r/state" 2>/dev/null)" = running ]; then
                    echo stop > "$r/state"
                    echo "stop_rc=$?"
                fi
                i=0
                while [ $i -lt 100 ]; do
                    [ "$(cat "$r/state" 2>/dev/null)" = offline ] && break
                    sleep 0.1
                    i=$((i + 1))
                done
                echo "after $want state=$(cat "$r/state" 2>/dev/null)"
                ;;
        esac
    done
done
for r in /sys/class/remoteproc/remoteproc*; do
    [ -d "$r" ] || continue
    echo "final $(cat "$r/name" 2>/dev/null)=$(cat "$r/state" 2>/dev/null)"
done
echo "DSP_STOP_END"
