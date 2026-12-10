# CineTV

Player de IPTV (Xtream Codes) para Android TV / Google TV com catálogo organizado de verdade.

- **Filmes e séries** com capa, sinopse, elenco e notas (TMDB + IMDb + Rotten Tomatoes/Metacritic via OMDb)
- **Gêneros e temas** automáticos: alienígenas, viagem no tempo, super-heróis, zumbis, baseado em fatos reais, sagas, nacionais, doramas, anime, novelas…
- **Filtros**: nota mínima, ordenação, áudio (dublado/legendado), qualidade (4K/FHD/HD), década
- **Versões agrupadas**: o mesmo filme em 4K/FHD/dublado/legendado vira um item só
- **TV ao vivo** filtrada pela sua região (esconde afiliadas de outros estados), favoritos, EPG, troca de canal com ▲▼
- **Busca com IA** (Gemini, plano gratuito) e sugestões personalizadas
- **Conteúdo adulto** escondido atrás de PIN
- **Configuração pelo celular** via QR code (sem digitar com o controle)

## Instalar na TV

1. Baixe o `cinetv.apk` da última release.
2. Na TV, instale com o app **Downloader** (ou envie o APK por pendrive / "Send Files to TV").

## Chaves (opcional, embutidas no build)

Em *Settings → Secrets and variables → Actions* do repositório, crie:
`TMDB_API_KEY`, `OMDB_API_KEY`, `GEMINI_API_KEY`. Sem elas, cole as chaves pelo celular na tela **Ajustes** do app.

## Build

O GitHub Actions compila a cada push (`.github/workflows/build.yml`). Localmente: `./gradlew assembleRelease`.
