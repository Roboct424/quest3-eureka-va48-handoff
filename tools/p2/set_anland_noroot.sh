#!/system/bin/sh
P=/data/data/com.anland.consumer/shared_prefs/anland_settings.xml
cat > $P <<'EOF'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="use_root" value="false" />
</map>
EOF
chown 10232:10232 $P
chmod 660 $P
chcon u:object_r:app_data_file:s0:c232,c256,c512,c768 $P 2>&1
ls -lZ $P
cat $P
