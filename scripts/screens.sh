#!/usr/bin/env bash
# Abre o app em modo demonstração no emulador e tira prints de cada tela.
set -x
PKG=com.fadiga.cinetv
adb install -r app/build/outputs/apk/release/app-release.apk
mkdir -p shots
key() { adb shell input keyevent "$1"; sleep 0.6; }
shot() { sleep "${2:-2}"; adb exec-out screencap -p > "shots/$1.png"; }
launch() {
  adb shell am force-stop $PKG
  adb shell am start -W -n $PKG/.ui.MainActivity --ez demo true "$@"
}

launch --es tab HOME; sleep 25           # primeira abertura: monta o catálogo (e busca TMDB se houver chave)
key 20; key 20; shot 01-inicio 4
key 20; key 22; key 22; shot 02-inicio-rolando 3

launch --es tab MOVIES; sleep 6; shot 03-filmes-tudo 2
launch --es tab MOVIES --es section "Lançamentos"; sleep 6; shot 03b-filmes-lancamentos 2
launch --es tab MOVIES --es section "Alienígenas"; sleep 6; shot 04-filmes-alienigenas 2
launch --es tab MOVIES --es section "'Viagem no tempo'"; sleep 6; shot 05-filmes-viagem-no-tempo 2
launch --es tab MOVIES --es section "'Mais bem avaliados'"; sleep 6; shot 06-filmes-mais-bem-avaliados 2
launch --es tab SERIES --es section "Novela"; sleep 6; shot 07-series-novelas 2
launch --es tab SERIES; sleep 6; shot 08-series 2

launch --es tab HOME --es open "'Duna: Parte Dois'"; sleep 8; shot 09-detalhes-duna 3
key 20; key 20; key 20; shot 09b-detalhes-duna-parecidos 2
launch --es tab HOME --es open "Interestelar"; sleep 8; shot 10-detalhes-interestelar 3

launch --es tab LIVE; sleep 6; shot 11-tv-ao-vivo-abertos 2
key 20; key 20; key 20; key 20; shot 11b-tv-ao-vivo-categorias 2
launch --es tab SEARCH --es query "alien"; sleep 6; shot 12-busca 2
launch --es tab MOVIES --es section "Adultos"; sleep 6; shot 13-pin-adultos 2
launch --es tab SETTINGS; sleep 6; shot 14-ajustes 2
ls -la shots
