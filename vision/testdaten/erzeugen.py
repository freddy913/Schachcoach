#!/usr/bin/env python3
"""Erzeugt Testbilder fuer das Modul vision.

Aufruf: erzeugen.py [--seed N] [--out DIR] [--shots N] [--fotos N]
Figurensaetze (lichess-org/lila, public/piece) werden bei Bedarf nach --pieces geladen.
Ausgabe: JPEG/PNG + wahrheit.csv (datei;typ;fen;gedreht;x0;y0;x1;y1;x2;y2;x3;y3)
Ecken = Brettfeld-Aussenecken im Bild: oben-links, oben-rechts, unten-rechts, unten-links.
"""
import argparse, io, math, os, random, urllib.request
import numpy as np, cv2
from PIL import Image, ImageDraw, ImageFont
import cairosvg

SAETZE = ["cburnett", "merida", "chessnut", "fantasy", "rhosgfx"]
URL = "https://raw.githubusercontent.com/lichess-org/lila/master/public/piece/%s/%s.svg"
THEMEN = [((240,217,181),(181,136,99)), ((222,227,230),(140,162,173)), ((238,238,210),(118,150,86)),
          ((232,235,239),(125,135,150)), ((225,215,240),(135,110,175)), ((240,240,240),(150,150,150)),
          ((255,206,158),(209,139,71)), ((200,210,215),(75,100,125)), ((245,230,200),(160,90,70))]
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans%s.ttf"

def font(g, fett=True): return ImageFont.truetype(FONT % ("-Bold" if fett else ""), max(7, int(g)))

class Figuren:
    def __init__(self, ordner): self.ordner, self.cache = ordner, {}
    def get(self, satz, f, groesse):
        name = ("w" if f.isupper() else "b") + f.upper()
        p = os.path.join(self.ordner, satz, name + ".svg")
        if not os.path.exists(p):
            os.makedirs(os.path.dirname(p), exist_ok=True)
            urllib.request.urlretrieve(URL % (satz, name), p)
        k = (p, groesse)
        if k not in self.cache:
            png = cairosvg.svg2png(url=p, output_width=groesse, output_height=groesse)
            self.cache[k] = Image.open(io.BytesIO(png)).convert("RGBA")
        return self.cache[k]

def stellung(r):
    """Liste 64 (a8..h1), Leerzeichen = leer."""
    start = list("rnbqkbnr" "pppppppp" + " " * 32 + "PPPPPPPP" "RNBQKBNR")
    art = r.random()
    if art < 0.2: return start
    if art < 0.65:  # Mittelspiel: aus Grundstellung ziehen und schlagen
        b = start[:]
        for _ in range(r.randint(6, 40)):
            i = r.choice([i for i in range(64) if b[i] != " "]); f = b[i]
            if f in "kK" and r.random() < 0.6: continue
            y, x = divmod(i, 8)
            if f == "p": ny, nx = y + r.choice([1,1,2]), x
            elif f == "P": ny, nx = y - r.choice([1,1,2]), x
            else: ny, nx = y + r.randint(-2,2), x + r.randint(-2,2)
            if not (0 <= ny < 8 and 0 <= nx < 8) or b[ny*8+nx] in "kK": continue
            if f in "pP" and ny in (0,7): continue
            b[ny*8+nx], b[i] = f, " "
        return b
    b = [" "] * 64  # Endspiel / duenn besetzt
    def setze(f, zeilen):
        while True:
            y, x = r.choice(zeilen), r.randrange(8)
            if b[y*8+x] == " ": b[y*8+x] = f; return
    setze("K", [7,7,6,5,4]); setze("k", [0,0,1,2,3])
    for _ in range(r.randint(1,6)): setze("P", [6,6,5,4,3])
    for _ in range(r.randint(1,6)): setze("p", [1,1,2,3,4])
    for f in r.sample("QRRBNqrrbn", r.randint(0,4)): setze(f, list(range(8)))
    return b

def fen(b):
    z = []
    for y in range(8):
        s, n = "", 0
        for f in b[y*8:y*8+8]:
            if f == " ": n += 1
            else: s += (str(n) if n else "") + f; n = 0
        z.append(s + (str(n) if n else ""))
    return "/".join(z)

def holz(r, w, h, farbe, staerke=14):
    n = np.random.RandomState(r.randrange(1 << 30))
    streifen = cv2.resize(n.rand(max(2,h//2), max(2,w//60)).astype(np.float32), (w, h), interpolation=cv2.INTER_CUBIC)
    fein = cv2.resize(n.rand(max(2,h//1), max(2,w//25)).astype(np.float32), (w, h))
    t = (streifen - 0.5) * staerke * 2 + (fein - 0.5) * staerke
    return Image.fromarray(np.clip(np.array(farbe, np.float32) + t[..., None], 0, 255).astype(np.uint8))

def brettbild(r, figs, b, s, satz, hell, dunkel, gedreht, koord, textur, deko=True, figuren=True):
    """Brett 8s x 8s; koord: 'innen', 'innen_rechts' oder None."""
    img = Image.new("RGB", (8*s, 8*s))
    if textur: hb, db = holz(r, 8*s, 8*s, hell), holz(r, 8*s, 8*s, dunkel)
    d = ImageDraw.Draw(img)
    for y in range(8):
        for x in range(8):
            box = (x*s, y*s, (x+1)*s, (y+1)*s)
            if textur: img.paste((db if (x+y) % 2 else hb).crop(box), box)
            else: d.rectangle((x*s, y*s, (x+1)*s-1, (y+1)*s-1), fill=dunkel if (x+y) % 2 else hell)
    anz = b[::-1] if gedreht else b
    if deko and r.random() < 0.5:  # letzter Zug hervorgehoben
        farbe = r.choice([(255,255,0,110), (155,199,0,105), (80,160,255,100)])
        ov = Image.new("RGBA", img.size, (0,0,0,0)); od = ImageDraw.Draw(ov)
        for i in r.sample(range(64), 2):
            y, x = divmod(i, 8); od.rectangle((x*s, y*s, (x+1)*s-1, (y+1)*s-1), fill=farbe)
        img.paste(ov, (0,0), ov)
    d = ImageDraw.Draw(img)
    if koord in ("innen", "innen_rechts"):
        f = font(s*0.19)
        for i in range(8):
            zahl = str(i+1 if gedreht else 8-i)
            bu = "abcdefgh"[7-i if gedreht else i]
            zx = 0 if koord == "innen" else 7
            d.text((zx*s + (s*0.06 if koord == "innen" else s*0.82), i*s + s*0.04), zahl, font=f,
                   fill=dunkel if (zx+i) % 2 == 0 else hell)
            d.text((i*s + s*0.80, 7*s + s*0.76), bu, font=f, fill=dunkel if (i+7) % 2 == 0 else hell)
    if figuren:
        for i, fg in enumerate(anz):
            if fg == " ": continue
            y, x = divmod(i, 8); p = figs.get(satz, fg, int(s*0.98))
            img.paste(p, (x*s + (s-p.width)//2, y*s + (s-p.height)//2), p)
    if deko and r.random() < 0.3:  # Pfeile
        ov = Image.new("RGBA", img.size, (0,0,0,0)); od = ImageDraw.Draw(ov)
        for _ in range(r.randint(1,2)):
            a = np.array([r.randrange(8), r.randrange(8)]); z = np.array([r.randrange(8), r.randrange(8)])
            if (a == z).all(): continue
            a, z = (a+0.5)*s, (z+0.5)*s; u = (z-a)/np.linalg.norm(z-a); n = np.array([-u[1], u[0]])
            farbe = r.choice([(20,150,60,170), (230,140,0,180), (40,90,200,170)])
            e = z - u*s*0.4
            od.line([tuple(a), tuple(e)], fill=farbe, width=int(s*0.16))
            od.polygon([tuple(z), tuple(e+n*s*0.24), tuple(e-n*s*0.24)], fill=farbe)
        img.paste(ov, (0,0), ov)
    return img

NAMEN = ["Spieler_A (1520)", "Gegner 1487", "Du", "Computer Stufe 4", "Lena K.", "weissdame", "bauer42"]

def ui_text(d, r, x0, y0, x1, y1, col, s):
    """Zuglisten, Namen, Knoepfe in einem freien Bereich."""
    y = y0
    zuege = ["e4","e5","Nf3","Nc6","Bb5","a6","O-O","Qxd5","Rfe1","b4","Kg2","c5"]
    while y + s*2 < y1:
        t = r.random()
        if t < 0.3: d.text((x0+s, y), r.choice(NAMEN), font=font(s), fill=col); d.text((x1-s*5, y), "%d:%02d" % (r.randrange(10), r.randrange(60)), font=font(s*1.2), fill=col)
        elif t < 0.75:
            d.text((x0+s, y), "%d.  %s   %s" % (r.randrange(1,50), r.choice(zuege), r.choice(zuege)), font=font(s, False), fill=col)
        elif t < 0.85: d.line((x0, y+s//2, x1, y+s//2), fill=col, width=1)
        else:
            w = (x1-x0)//4
            for i in range(4): d.rounded_rectangle((x0+i*w+4, y, x0+(i+1)*w-4, y+s*2), 6, outline=col, width=2)
            y += s
        y += int(s*r.uniform(1.6, 2.8))

def screenshot(r, figs):
    dunkelmodus = r.random() < 0.5
    bg = r.choice([(22,21,18),(38,36,33),(18,18,20),(0,0,0),(48,46,43)] if dunkelmodus else [(255,255,255),(244,243,240),(230,232,235),(250,248,244)])
    fg = (200,200,200) if dunkelmodus else (60,60,60)
    quer = r.random() < 0.2
    W = r.choice([540, 640, 720]); H = int(W * r.uniform(1.8, 2.2))
    if quer: W, H = H, W
    kurz = min(W, H)
    koord = r.choice(["innen", "innen", "innen_rechts", "aussen", None])
    randlos = not quer and koord != "aussen" and r.random() < 0.45
    if randlos: s = W // 8
    else: s = int(kurz * r.uniform(0.6, 0.93)) // 8
    seite = 8*s
    if randlos: s = W/8; s = int(s); seite = 8*s; W = seite
    rand = int(s*0.45) if koord == "aussen" else 0
    img = Image.new("RGB", (W, H), bg); d = ImageDraw.Draw(img)
    st = max(14, int(kurz*0.045))  # Statusleiste
    d.text((st, st*0.3), "%d:%02d" % (r.randrange(24), r.randrange(60)), font=font(st*0.7), fill=fg)
    d.rectangle((W-st*3, st*0.4, W-st*2, st*0.9), outline=fg); d.ellipse((W-st*1.6, st*0.4, W-st, st*1.0), fill=fg)
    if quer:
        bx = r.randint(rand+4, max(rand+5, W//6)); by = st*1 + (H - st - seite - rand)//2 + 4
        by = max(st+4, min(by, H - seite - rand - 2))
        ui_text(d, r, bx+seite+rand+10, st*2, W, H, fg, int(kurz*0.035))
    else:
        bx = 0 if randlos else (W-seite)//2
        if koord == "aussen": bx = max(bx, rand+2)
        by = r.randint(st*3, H - seite - rand - st*4)
        ui_text(d, r, 0, st*1.6, W, by-8, fg, int(kurz*0.035))
        ui_text(d, r, 0, by+seite+rand+10, W, H, fg, int(kurz*0.035))
    hell, dunkel = r.choice(THEMEN)
    textur = r.random() < 0.2
    if textur: hell, dunkel = (222,184,135), (150,102,62)
    b = stellung(r); gedreht = r.random() < 0.35
    if koord == "aussen":
        if r.random() < 0.5:  # farbiger Rahmen
            rahmen = r.choice([(90,60,40),(40,40,40),(70,80,90)])
            d.rectangle((bx-rand, by-rand, bx+seite+rand, by+seite+rand), fill=rahmen); kf = (230,230,220)
        else: kf = fg
        for i in range(8):
            d.text((bx-rand*0.75, by+i*s+s*0.35), str(i+1 if gedreht else 8-i), font=font(s*0.25), fill=kf)
            d.text((bx+i*s+s*0.4, by+seite+rand*0.1), "abcdefgh"[7-i if gedreht else i], font=font(s*0.25), fill=kf)
    satz = r.choice(SAETZE)
    img.paste(brettbild(r, figs, b, int(s), satz, hell, dunkel, gedreht, koord, textur), (bx, by))
    ecken = [(bx,by),(bx+seite,by),(bx+seite,by+seite),(bx,by+seite)]
    return img, fen(b), gedreht, ecken, koord or "keine"

def foto(r, figs):
    n = np.random.RandomState(r.randrange(1 << 30))
    s = 80; b = stellung(r); gedreht = r.random() < 0.35
    hell, dunkel = r.choice([THEMEN[0], THEMEN[2], THEMEN[6], THEMEN[5], ((225,190,140),(120,75,45))])
    textur = r.random() < 0.5
    brett = brettbild(r, figs, b, s, "cburnett", hell, dunkel, gedreht, None, textur, deko=False, figuren=False)
    rand = int(s*r.uniform(0.3, 0.7))
    rahmen = r.choice([(100,65,40),(45,35,30),(200,170,130),(30,30,30)])
    top = holz(r, 8*s+2*rand, 8*s+2*rand, rahmen, 8); d = ImageDraw.Draw(top)
    kf = (235,230,215) if sum(rahmen) < 350 else (40,30,20)
    for i in range(8):
        d.text((rand*0.25, rand+i*s+s*0.35), str(i+1 if gedreht else 8-i), font=font(rand*0.55), fill=kf)
        d.text((rand+i*s+s*0.4, rand+8*s+rand*0.15), "abcdefgh"[7-i if gedreht else i], font=font(rand*0.55), fill=kf)
    top.paste(brett, (rand, rand))
    W, H = (1000, 750) if r.random() < 0.6 else (750, 1000)
    elev = math.radians(r.uniform(38, 82)); azi = math.radians(r.uniform(-22, 22))
    N = top.width
    f = max(W, H) * 1.1
    dist = N * f / (min(W, H) * r.uniform(0.82, 1.02))
    ca, sa = math.cos(azi), math.sin(azi)
    def proj(u, v):  # Brettebene (Pixel im top-Bild) -> Foto
        X, Y = u - N/2, v - N/2
        X, Y = ca*X - sa*Y, sa*X + ca*Y
        z = dist - Y*math.cos(elev)
        return (W/2 + f*X/z, H/2 + f*Y*math.sin(elev)/z)
    quad = [proj(0,0), proj(N,0), proj(N,N), proj(0,N)]
    # Bild passend skalieren
    q = np.array(quad); mn, mx = q.min(0), q.max(0)
    k = min(1.0, (W*0.94)/(mx[0]-mn[0]), (H*0.86)/(mx[1]-mn[1]))
    off = np.array([W/2, H/2+H*0.03]) - (mn+mx)/2*k
    T = lambda p: tuple(np.array(p)*k + off)
    Hm = cv2.getPerspectiveTransform(np.float32([(0,0),(N,0),(N,N),(0,N)]), np.float32([T(p) for p in quad]))
    tisch = np.array(holz(r, W, H, r.choice([(120,110,100),(170,140,110),(80,80,90),(200,200,195),(60,45,35)]), 12))
    a = np.array(top)
    w = cv2.warpPerspective(a, Hm, (W, H), flags=cv2.INTER_LINEAR)
    m = cv2.warpPerspective(np.full(a.shape[:2], 255, np.uint8), Hm, (W, H))
    img = Image.fromarray(np.where(m[..., None] > 127, w, tisch).astype(np.uint8)).convert("RGBA")
    def P(u, v): return cv2.perspectiveTransform(np.float32([[[u, v]]]), Hm)[0,0]
    anz = b[::-1] if gedreht else b
    satz = r.choice(SAETZE)
    for i, fg in enumerate(anz):  # aufrechte Figuren, hinten zuerst (verdecken Linien)
        if fg == " ": continue
        y, x = divmod(i, 8)
        fuss = P(rand+(x+0.5)*s, rand+(y+0.68)*s)
        bw = np.linalg.norm(P(rand+(x+1)*s, rand+(y+0.5)*s) - P(rand+x*s, rand+(y+0.5)*s))
        hoch = {"p":0.95,"n":1.1,"b":1.2,"r":1.05,"q":1.35,"k":1.45}[fg.lower()]
        hoch *= 0.55 + 0.6*math.cos(elev)
        p = figs.get(satz, fg, 160); p = p.crop(p.getbbox())
        ph = max(4, int(bw*hoch)); pw = max(3, int(min(bw*0.82, p.width*ph/p.height)))
        sch = Image.new("RGBA", img.size, (0,0,0,0))
        ImageDraw.Draw(sch).ellipse((fuss[0]-pw*0.55, fuss[1]-bw*0.14, fuss[0]+pw*0.75, fuss[1]+bw*0.14), fill=(0,0,0,90))
        img.alpha_composite(sch)
        p = p.resize((pw, ph))
        img.paste(p, (int(fuss[0]-pw/2), int(fuss[1]-ph)), p)
    a = np.array(img.convert("RGB")).astype(np.float32)
    gx, gy = np.meshgrid(np.linspace(-1,1,W), np.linspace(-1,1,H))
    wi = r.uniform(0, 6.28)
    licht = 1 + r.uniform(0.05, 0.3) * (gx*math.cos(wi) + gy*math.sin(wi))
    a *= licht[..., None] * r.uniform(0.8, 1.1)
    a = cv2.GaussianBlur(a, (0,0), r.uniform(0.4, 1.1)) + n.randn(H, W, 1)*r.uniform(1, 5)
    innen = [tuple(P(rand,rand)), tuple(P(rand+8*s,rand)), tuple(P(rand+8*s,rand+8*s)), tuple(P(rand,rand+8*s))]
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)), fen(b), gedreht, innen, "rahmen"

def negative(r, i):
    W, H = 540, 1080
    if i == 0:  # Textseite
        img = Image.new("RGB", (W,H), (250,250,250)); d = ImageDraw.Draw(img)
        for y in range(20, H-20, 24):
            d.text((20,y), " ".join("".join(r.choice("abcdefghiklmnoprstu") for _ in range(r.randint(2,9))) for _ in range(9)), font=font(15, False), fill=(30,30,30))
    elif i == 1:  # Fliesenboden: gleichfarbige Kacheln mit Fugen, perspektivisch
        top = np.full((1600,1600,3), 90, np.uint8)
        for y in range(16):
            for x in range(16):
                c = 180 + r.randint(-12,12)
                top[y*100+4:y*100+96, x*100+4:x*100+96] = (c, c-8, c-20)
        M = cv2.getPerspectiveTransform(np.float32([(0,0),(1600,0),(1600,1600),(0,1600)]), np.float32([(60,200),(700,150),(1100,1100),(-200,1000)]))
        img = Image.fromarray(cv2.warpPerspective(top, M, (W,H), borderValue=(120,110,100)))
    elif i == 2:  # einfarbig
        img = Image.new("RGB", (W,H), (80,120,160))
    elif i == 3:  # Schachmuster-Boden ueber das ganze Bild (kein 8x8-Brett)
        img = Image.new("RGB", (W,H)); d = ImageDraw.Draw(img)
        for y in range(H//45+1):
            for x in range(W//45+1): d.rectangle((x*45,y*45,x*45+44,y*45+44), fill=(235,235,230) if (x+y)%2 else (40,40,45))
    elif i == 4:  # App-Oberflaeche ohne Brett
        img = Image.new("RGB", (W,H), (30,30,34)); d = ImageDraw.Draw(img); ui_text(d, r, 0, 30, W, H, (210,210,210), 24)
    else:  # Tabelle / Kalender mit Raster
        img = Image.new("RGB", (W,H), (255,255,255)); d = ImageDraw.Draw(img)
        for y in range(8):
            for x in range(8):
                d.rectangle((14+x*64, 200+y*64, 14+x*64+64, 200+y*64+64), outline=(120,120,120), width=2)
                d.text((24+x*64, 212+y*64), str(y*8+x), font=font(16), fill=(20,20,20))
    return img

def main():
    ap = argparse.ArgumentParser()
    hier = os.path.dirname(os.path.abspath(__file__))
    ap.add_argument("--seed", type=int, default=1234)
    ap.add_argument("--out", default=os.path.join(hier, "..", "src", "test", "resources", "vision"))
    ap.add_argument("--pieces", default="/tmp/pieces")
    ap.add_argument("--shots", type=int, default=44)
    ap.add_argument("--fotos", type=int, default=22)
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    r = random.Random(a.seed); figs = Figuren(a.pieces); zeilen = []
    for typ, n, fn in (("shot", a.shots, screenshot), ("foto", a.fotos, foto)):
        for i in range(n):
            img, f, g, e, k = fn(r, figs)
            name = "%s%02d.jpg" % (typ, i)
            img.save(os.path.join(a.out, name), quality=r.randint(45, 90) if typ == "shot" else r.randint(65, 85))
            zeilen.append(";".join([name, typ, f, str(int(g)), k] + ["%.1f;%.1f" % (x, y) for x, y in e]))
    for i in range(6):
        name = "neg%02d.jpg" % i
        negative(r, i).save(os.path.join(a.out, name), quality=70)
        zeilen.append(";".join([name, "neg", "", "0", ""] + ["0;0"]*4))
    open(os.path.join(a.out, "wahrheit.csv"), "w").write("\n".join(zeilen) + "\n")

if __name__ == "__main__": main()
