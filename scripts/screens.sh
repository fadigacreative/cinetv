#!/usr/bin/env bash
# Abre o app em modo demonstração no emulador (1920x1080), navega com o D-pad e tira prints.
set -x
PKG=com.fadiga.cinetv
adb install -r app/build/outputs/apk/release/app-release.apk
mkdir -p shots
key() { adb shell input keyevent "$1"; sleep 0.7; }
shot() { sleep "${2:-2}"; adb exec-out screencap -p > "shots/$1.png"; }
launch() {
  adb shell am force-stop $PKG
  adb shell am start -W -n $PKG/.ui.MainActivity --ez demo true "$@"
}
UP=19; DOWN=20; LEFT=21; RIGHT=22; OK=23; BACK=4
adb logcat -c

launch --es tab HOME; sleep 25           # primeira abertura monta o catálogo
shot 01-inicio 3
key $DOWN; shot 02-inicio-continuar 2
key $DOWN; key $RIGHT; key $RIGHT; shot 03-inicio-ia-foco 3
key $OK; sleep 4; shot 04-detalhes-pela-home 2
key $BACK; shot 05-voltou-foco-restaurado 3
key $LEFT; key $LEFT; key $LEFT; key $LEFT; shot 06-menu-lateral 2
key $RIGHT; key $BACK; shot 06b-voltar-vai-pro-topo 2
key $RIGHT; key $RIGHT; key $RIGHT; shot 06c-barra-superior 1
key $OK; sleep 4; shot 06d-aba-tv-ao-vivo 3

launch --es tab MOVIES; sleep 6; shot 07-filmes 2
key $DOWN; shot 08-filmes-fileiras 2
key $DOWN; key $DOWN; key $RIGHT; shot 08b-filmes-fileiras-desce 2
launch --es tab SERIES; sleep 6; shot 08c-series 2
launch --es tab MOVIES --es section "Tudo"; sleep 6; key $LEFT; shot 08d-grade-secoes 2
launch --es tab MOVIES --es section "Lançamentos"; sleep 6; shot 09-filmes-lancamentos 2
launch --es tab MOVIES --es section "'Viagem no tempo'"; sleep 6; shot 10-filmes-viagem-no-tempo 2
key $UP; shot 10b-filtros-foco 1
key $OK; shot 11-filtro-ordenar 2
key $DOWN; key $OK; shot 11b-filtro-aplicado 2
launch --es tab SERIES --es section "Novela"; sleep 6; shot 12-series-novelas 2

launch --es tab HOME --es open "'Duna: Parte Dois'"; sleep 8; shot 13-detalhes-filme 3
key $DOWN; key $DOWN; key $DOWN; shot 13b-detalhes-parecidos 2
launch --es tab HOME --es open "Dark"; sleep 8; shot 14-detalhes-serie 3
key $DOWN; key $DOWN; key $DOWN; shot 14b-episodios 2

launch --es tab MYLIST; sleep 6; shot 15-minha-lista 2
launch --es tab LIVE; sleep 8; shot 16-tv-ao-vivo-guia 3
key $RIGHT; key $DOWN; key $DOWN; shot 16b-tv-ao-vivo-foco 3
key $LEFT; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do key $DOWN; done; shot 16c-tv-ao-vivo-secoes 2
launch --es tab SEARCH --es query "alien"; sleep 6; shot 17-busca 2
launch --es tab MOVIES --es section "Adultos"; sleep 6; shot 18-pin-adultos 2
launch --es tab SETTINGS; sleep 6; shot 19-ajustes 2

adb logcat -d | grep -A30 "FATAL EXCEPTION" > shots/crashes.txt || true
adb logcat -d -s AndroidRuntime:E > shots/runtime-errors.txt || true
ls -la shots
