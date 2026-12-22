"""Servidor Xtream de mentira para o teste automático: lista grande, capas geradas e vídeos de teste."""
import base64, json, random, struct, subprocess, time, zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

random.seed(7)
A = "Noite Cidade Vento Rio Estrada Segredo Último Grande Fuga Sombra Mar Fogo Destino Lua Coração Reino Máquina Tempo Jardim Silêncio".split()
B = "Perdida Azul do Norte de Vidro sem Fim em Chamas Distante Proibido Eterna do Amanhã Selvagem Invisível de Ferro".split()
CATS = ["Lançamentos 2026", "Ação", "Comédia", "Drama", "Terror", "Ficção científica", "Animação", "Suspense", "Romance", "Documentários", "Nacionais", "Filmes 4K", "Legendados", "Infantil", "Guerra", "Faroeste", "Vazia", "Adultos +18"]
SC = ["Netflix", "Prime Video", "HBO Max", "Novelas", "Doramas", "Animes", "Desenhos", "Séries Nacionais"]
LC = ["Canais Abertos", "Filmes e Séries", "Esportes", "Notícias", "Infantil", "Documentários", "24 Horas", "Canais Portugal", "Adultos +18"]
IMG = "http://10.0.2.2:8080/img/%d.png"

def name(i): return f"{A[i % 20]} {B[(i // 20) % len(B)]} {A[(i * 7) % 20]} {i // 260 + 1}"
vod = []
for i in range(40000):
    base = i if i % 5 else max(i - 1, 0)  # a cada 5, uma segunda versão do título anterior
    q = " 4K" if i % 11 == 0 else " [L]" if i % 5 == 0 else ""
    c = i % 18
    if c == 16: c = 0
    vod.append(dict(num=i, name=f"{name(base)} ({1980 + base % 46}){q}", stream_id=100000 + i, stream_icon=IMG % i if i % 9 else "", rating="7.1",
                    added=str(1700000000 + i * 60), category_id=str(c + 1), container_extension="mp4", stream_type="movie", custom_sid=None, direct_source=""))
series = [dict(num=i, name=f"{name(i * 3)} ({2000 + i % 26})", series_id=500000 + i, cover=IMG % (i + 7), plot="Resumo da série.", category_id=str(i % 8 + 1),
               last_modified=str(1700000000 + i * 60), releaseDate="2020-01-01", backdrop_path=["x"], genre="Drama") for i in range(8000)]
NET = ["Globo SP", "Globo RJ", "EPTV Campinas", "SBT", "Record", "Band SP", "RedeTV", "TV Cultura", "HBO", "HBO 2", "Telecine Action", "SporTV", "ESPN", "Discovery", "Cartoon Network", "CNN Brasil", "GloboNews", "Multishow"]
live = []
for i, n in enumerate(NET):
    for q in ["FHD", "HD", "SD", "4K"]:
        live.append((f"{n} {q}", 1 if i < 8 else 2 + i % 4))
live += [(f"Canal {k} HD", 2 + k % 8) for k in range(3500)]
live = [dict(num=i + 1, name=n, stream_id=900000 + i, stream_icon=IMG % i, category_id=str(c), epg_channel_id="", added="1700000000") for i, (n, c) in enumerate(live)]
cats = lambda l: [dict(category_id=str(i + 1), category_name=n, parent_id=0) for i, n in enumerate(l)]

subprocess.run("ffmpeg -y -loglevel error -f lavfi -i testsrc2=s=1280x720:r=25 -f lavfi -i sine=440 -t 60 -c:v libx264 -preset veryfast -g 25 -c:a aac -movflags +faststart /tmp/v.mp4 && ffmpeg -y -loglevel error -i /tmp/v.mp4 -c copy /tmp/v.ts", shell=True, check=True)
MP4, TS = open("/tmp/v.mp4", "rb").read(), open("/tmp/v.ts", "rb").read()

def png(i):
    r = random.Random(i); a = [r.randrange(30, 230) for _ in range(3)]; w, h = 200, 300
    raw = b"".join(b"\0" + bytes(int(c * (1 - y / h * .7)) for c in a) * w for y in range(h))
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    return b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + ch(b"IDAT", zlib.compress(raw)) + ch(b"IEND", b"")

b64 = lambda s: base64.b64encode(s.encode()).decode()
PLOT = "Depois de anos longe de casa, uma engenheira volta à cidade onde cresceu e descobre que nada ali aconteceu como lhe contaram. Para salvar o irmão, ela precisa refazer o caminho de uma viagem que todos juraram esquecer."

def api(q):
    a = q.get("action", [None])[0]; c = q.get("category_id", [None])[0]
    f = lambda l: [x for x in l if x["category_id"] == c] if c else l
    now = int(time.time())
    if a is None: return dict(user_info=dict(auth=1, status="Active", username="teste"), server_info={})
    if a == "get_vod_categories": return cats(CATS)
    if a == "get_series_categories": return cats(SC)
    if a == "get_live_categories": return cats(LC)
    if a == "get_vod_streams": return f(vod)
    if a == "get_series": return f(series)
    if a == "get_live_streams": return f(live)
    if a == "get_vod_info": return dict(info=dict(plot=PLOT, genre="Drama, Suspense", duration_secs=6900, releasedate="2021-05-01"), movie_data={})
    if a == "get_series_info":
        return dict(info=dict(plot=PLOT, genre="Drama"), episodes={str(s): [dict(id=str(s * 1000 + e), episode_num=e, title=f"Série - S0{s}E{e:02} - Capítulo {e}", container_extension="mp4", season=s, info=dict(duration_secs=2700)) for e in range(1, 13)] for s in (1, 2, 3)})
    if a == "get_short_epg":
        st = now - now % 1800 - 1800
        return dict(epg_listings=[dict(title=b64(t), description=b64("Programa de teste da grade."), start_timestamp=str(st + i * 2700), stop_timestamp=str(st + (i + 1) * 2700)) for i, t in enumerate(["Jornal da Manhã", "Sessão de Filmes", "Esporte Agora", "Novela das Seis", "Telejornal"])])
    return []

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def do_GET(self):
        u = urlparse(self.path); code, extra = 200, {}
        if u.path == "/player_api.php": body, t = json.dumps(api(parse_qs(u.query)), ensure_ascii=False).encode(), "application/json"
        elif u.path.startswith("/img/"): body, t = png(int(u.path[5:-4])), "image/png"
        elif u.path.startswith("/live/"): body, t = TS, "video/mp2t"
        elif u.path.startswith(("/movie/", "/series/")):
            body, t = MP4, "video/mp4"; r = self.headers.get("Range")
            if r:
                s = int(r[6:].split("-")[0]); code = 206; extra["Content-Range"] = f"bytes {s}-{len(MP4) - 1}/{len(MP4)}"; body = MP4[s:]
        else: code, body, t = 404, b"", "text/plain"
        self.send_response(code)
        for k, v in {"Content-Type": t, "Content-Length": str(len(body)), "Accept-Ranges": "bytes", **extra}.items(): self.send_header(k, v)
        self.end_headers()
        try: self.wfile.write(body)
        except OSError: pass

ThreadingHTTPServer(("0.0.0.0", 8080), H).serve_forever()
