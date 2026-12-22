#!/usr/bin/env bash
# Abre o app numa TV simulada HD, com uma lista grande de mentira, navega pelo controle e tira prints.
set -x
PKG=com.fadiga.cinetv.lite
ACT=$PKG/com.fadiga.cinetv.ui.MainActivity
OUT=out; mkdir -p $OUT
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.6; done; }
shot() { sleep "${2:-2}"; adb exec-out screencap -p > "$OUT/$1.png"; }
mem() { echo "== $1"; adb shell dumpsys -t 30 meminfo $PKG | grep -E "TOTAL|Java Heap|Native Heap|Graphics" | head -6; }
UP=19; DOWN=20; LEFT=21; RIGHT=22; OK=23; BACK=4
adb install -r /tmp/teste.apk || exit 1
adb shell wm size; adb shell wm density
adb logcat -c
{
date
adb shell am start -W -n $ACT --es server http://10.0.2.2:8080 --es tab MOVIES | grep -E "TotalTime|Status"
sleep 5; key $DOWN $DOWN $OK; shot 01-categoria-antes-da-lista 3
sleep 60; mem "filmes, lista completa"
key $DOWN; shot 02-categoria-acao 2
key $OK; shot 03-filme 4
key $OK; sleep 32; mem "tocando filme"
key $BACK $BACK; shot 04-filme-continuar 2
key $BACK; shot 05-voltou-na-capa 2
key $LEFT $DOWN $OK; shot 06-outra-categoria 3
key $BACK; shot 06b-lobby-de-filmes 1
adb shell am force-stop $PKG
adb shell am start -W -n $ACT --es tab SERIES | grep TotalTime; sleep 5
key $DOWN $OK; sleep 3; key $RIGHT $OK; shot 07-serie 4
key $DOWN $DOWN $OK; sleep 28; key $BACK $BACK; shot 08-serie-depois-do-episodio 2
key $UP $UP $UP $RIGHT $OK; shot 08b-temporada-2 2
adb shell am force-stop $PKG
adb shell am start -W -n $ACT --es tab MOVIES | grep TotalTime; shot 09-reabriu-filmes 3
for i in $(seq 1 20); do adb shell input keyevent $DOWN; done; shot 10-fim-das-categorias 2; key $OK; shot 11-sem-secao-adulta 2
adb shell am force-stop $PKG
adb shell am start -W -n $ACT --es tab LIVE | grep TotalTime
shot 14-canais 5; mem "canais"
key $DOWN; shot 15-canais-foco 1
key $OK; shot 16-tocando-canal 6; key $DOWN; shot 17-trocou-canal 4
key $BACK; shot 18-voltou-canais 2
adb shell input keyevent --longpress $OK; shot 18b-opcoes-do-canal 2
key $DOWN $DOWN $DOWN $DOWN $DOWN $DOWN $DOWN $OK; shot 18c-canal-ocultado 2
F=/sdcard/Android/media/$PKG
adb pull $F/canais.txt $OUT/canais.txt; head -5 $OUT/canais.txt
sed -n '1p;4p' $OUT/canais.txt | cut -f2 > /tmp/ocultos.txt; echo 'cat:infantil' >> /tmp/ocultos.txt; grep -c Infantil $OUT/canais.txt; cat /tmp/ocultos.txt
adb shell am force-stop $PKG; adb push /tmp/ocultos.txt $F/ocultos.txt
adb shell am start -W -n $ACT --es tab LIVE | grep TotalTime; shot 18d-ocultos-pelo-pc 5
adb shell am force-stop $PKG
adb shell am start -W -n $ACT --es tab SEARCH --es query "'cidade azul'" | grep TotalTime
shot 19-busca 5
adb shell am force-stop $PKG
adb shell am start -W -n $ACT --es tab SETTINGS | grep TotalTime
shot 20-ajustes 4
adb shell am force-stop $PKG
adb shell am start -W -n $ACT | grep TotalTime; shot 22-lobby 3
key $RIGHT $OK; sleep 3; key $RIGHT $RIGHT; shot 23-lobby-abre-filmes 1
key $BACK; shot 24-voltar-vai-pro-lobby 1
key $LEFT $OK; shot 25-lobby-abre-tv 3; key $OK; sleep 5; key $BACK $BACK; shot 26-canal-e-voltar 1
key $BACK; shot 27-confirma-saida 1
adb shell am force-stop $PKG
adb shell pm clear $PKG
adb shell am start -W -n $ACT | grep TotalTime
shot 21-primeiro-uso 4
} 2>&1 | tee $OUT/teste.txt
adb logcat -d | grep -A40 "FATAL EXCEPTION" > $OUT/erros.txt || true
adb logcat -d | grep -iE "lowmemory|ANR in|Skipped [0-9]+ frames|OutOfMemory" | tail -40 > $OUT/avisos.txt || true
true
