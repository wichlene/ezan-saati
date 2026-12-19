#!/bin/sh
# Ekrandaki yazıları listeler. Kullanım: sh yazilar.sh "Başlık"
echo "===== $1 ====="
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
adb shell cat /sdcard/ui.xml | tr '>' '\n' | grep -o 'text="[^"]\+"' | sed 's/text="//; s/"$//' | head -60
