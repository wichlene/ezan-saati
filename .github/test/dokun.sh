#!/bin/sh
# Ekranda verilen yazıyı bulup ortasına dokunur. Kullanım: sh dokun.sh "Ayarlar"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
B=$(adb shell cat /sdcard/ui.xml | tr '>' '\n' | grep "text=\"$1\"" | tail -1 | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
if [ -z "$B" ]; then echo "BULUNAMADI: $1"; exit 1; fi
set -- $B
adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
echo "DOKUNULDU: $B"
