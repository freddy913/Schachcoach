#!/usr/bin/env python3
"""Training und Export des Foto-CNN (CPU).

  foto_training.py --minuten 45          trainieren (Stand: $FOTO/arbeit/foto.pt)
  foto_training.py --export              TFLite mit zwei Ausgaengen (0 Softmax, 1 Merkmale)
Auswahl des Zwischenstands nur auf val; test wird hier nie geladen.
"""
import argparse, mmap, os, tempfile, time
from pathlib import Path
import numpy as np
import torch
from torch import nn
from torch.nn import functional as F

from foto_daten import ARBEIT, B, H, RAND

ZIEL = Path(__file__).parent / 'modell' / 'figuren_foto.tflite'
# (Kanaele, Schrittweite, Pooling)
SCHICHTEN = [(24, 2, False), (32, 1, True), (48, 1, False), (64, 1, True),
             (80, 1, False), (112, 1, True), (128, 1, False)]
KOPF, MERKMALE, KLASSEN = 40, 128, 13


class Netz(nn.Module):
    def __init__(self):
        super().__init__()
        teile, ein = [], 3
        for aus, s, pool in SCHICHTEN:
            teile.append(nn.Sequential(nn.Conv2d(ein, aus, 3, s, 1, bias=False), nn.BatchNorm2d(aus),
                                       nn.ReLU(), nn.MaxPool2d(2) if pool else nn.Identity()))
            ein = aus
        self.rumpf = nn.Sequential(*teile)
        self.eng = nn.Sequential(nn.Conv2d(ein, KOPF, 1, bias=False), nn.BatchNorm2d(KOPF), nn.ReLU())
        self.fc = nn.Linear(KOPF * 6 * 4, MERKMALE)
        self.drop = nn.Dropout(0.25)
        self.aus = nn.Linear(MERKMALE, KLASSEN)

    def merkmale(self, x):  # x: [N,3,96,64] in 0..1
        x = self.eng(self.rumpf(x - 0.5))
        return F.relu(self.fc(x.permute(0, 2, 3, 1).flatten(1)))  # NHWC wie Keras Flatten

    def forward(self, x):
        return self.aus(self.drop(self.merkmale(x)))


def roh(x, idx):
    return torch.from_numpy(x[idx]).permute(0, 3, 1, 2).float().div_(255)


def mitte(t):
    return t[:, :, RAND:RAND + H, RAND:RAND + B]


def augmentiere(t):
    n = len(t)
    u = lambda *s: torch.rand(*s) * 2 - 1
    # Eckenfehler: Versatz +-5 % Feld (64 px), Groesse +-6 %, Drehung +-4 Grad, waagerecht spiegeln
    w = u(n) * np.radians(4)
    sk = 1 + u(n) * 0.06
    sx = torch.where(torch.rand(n) < 0.5, -1.0, 1.0)
    hg, bg = t.shape[2], t.shape[3]
    th = torch.zeros(n, 2, 3)
    th[:, 0, 0] = torch.cos(w) * sk * sx * B / bg
    th[:, 0, 1] = -torch.sin(w) * sk * H / bg
    th[:, 1, 0] = torch.sin(w) * sk * sx * B / hg
    th[:, 1, 1] = torch.cos(w) * sk * H / hg
    th[:, 0, 2] = u(n) * 0.05 * F64 * 2 / bg
    th[:, 1, 2] = u(n) * 0.05 * F64 * 2 / hg
    g = F.affine_grid(th, (n, 3, H, B), align_corners=False)
    x = F.grid_sample(t, g, padding_mode='border', align_corners=False)
    # Unschaerfe bei einem Teil des Stapels
    k = torch.rand(n) < 0.25
    if k.any():
        x[k] = F.avg_pool2d(F.pad(x[k], (1, 1, 1, 1), mode='replicate'), 3, 1)
    # Farbe: Kanalmischung, Verstaerkung, Saettigung, Gamma, Kontrast, Helligkeit, Rauschen
    misch = torch.eye(3) + u(n, 3, 3) * 0.08
    misch = misch * (1 + u(n, 3, 1) * 0.18)
    x = torch.einsum('nij,njhw->nihw', misch, x)
    grau = x.mean(1, keepdim=True)
    x = grau + (x - grau) * (1 + u(n, 1, 1, 1) * 0.4)
    x = x.clamp(0, 1) ** torch.exp(u(n, 1, 1, 1) * 0.3)
    m = x.mean((1, 2, 3), keepdim=True)
    x = m + (x - m) * (1 + u(n, 1, 1, 1) * 0.3) + u(n, 1, 1, 1) * 0.15
    x += torch.randn_like(x) * 0.015
    return x.clamp_(0, 1)


F64 = 64


@torch.no_grad()
def logits(netz, x, teil=256):
    netz.eval()
    return torch.cat([netz(mitte(roh(x, slice(i, i + teil)).contiguous())) for i in range(0, len(x), teil)])


def trainiere(a):
    torch.manual_seed(2)
    rng = np.random.default_rng(2)
    x = np.load(os.path.join(ARBEIT, 'train_x.npy'), mmap_mode='r')
    y = np.load(os.path.join(ARBEIT, 'train_y.npy'))
    vx = np.load(os.path.join(ARBEIT, 'val_x.npy'), mmap_mode='r')
    vy = torch.from_numpy(np.load(os.path.join(ARBEIT, 'val_y.npy')).astype(np.int64))
    # fuer die laufende Kontrolle: alle Figuren und jedes 8. leere Feld aus val
    vidx = np.sort(np.concatenate([np.flatnonzero(vy.numpy() != 0)[::2], np.flatnonzero(vy.numpy() == 0)[::8]]))
    vxk, vyk = np.ascontiguousarray(vx[vidx]), vy[vidx]
    # Klassenungleichgewicht: Ziehwahrscheinlichkeit je Klasse ~ Wurzel der Haeufigkeit (leer: 2/3 -> ca. 1/5)
    anz = np.bincount(y, minlength=KLASSEN).astype(float)
    p = (anz ** -0.5)[y]
    p /= p.sum()
    netz = Netz().to(memory_format=torch.channels_last)
    print('Parameter', sum(t.numel() for t in netz.parameters()), flush=True)
    opt = torch.optim.AdamW(netz.parameters(), lr=a.lr, weight_decay=0.05)
    zug = np.empty(0, int)
    start = time.time()
    schritt, summe, n, naechste = 0, 0.0, 0, 0.0
    bester = 0.0
    while True:
        f = (time.time() - start) / 60 / a.minuten
        if f >= 1:
            break
        if len(zug) < a.batch:
            zug = rng.choice(len(y), 40000, p=p)
        idx, zug = np.sort(zug[:a.batch]), zug[a.batch:]
        lr = a.lr * (0.1 + 0.9 * f / 0.08) if f < 0.08 else \
            a.lr * (0.01 + 0.99 * 0.5 * (1 + np.cos(np.pi * (f - 0.08) / 0.92)))
        for gr in opt.param_groups:
            gr['lr'] = float(lr)
        netz.train()
        bx = augmentiere(roh(x, idx)).contiguous(memory_format=torch.channels_last)
        x._mmap.madvise(mmap.MADV_DONTNEED)  # RSS klein halten (Seiten bleiben im Cache)
        v = F.cross_entropy(netz(bx), torch.from_numpy(y[idx].astype(np.int64)), label_smoothing=0.03)
        opt.zero_grad(set_to_none=True)
        v.backward()
        opt.step()
        schritt += 1
        summe += v.item()
        n += 1
        if f >= naechste:
            naechste += 0.08
            z = logits(netz, vxk)
            r = z.argmax(1) == vyk
            fig = r[vyk != 0].float().mean().item()
            leer = r[vyk == 0].float().mean().item()
            print(f'{100*f:.0f}% schritt {schritt} verlust {summe/n:.3f} val Figuren {fig:.4f} leer {leer:.4f} '
                  f'{schritt*a.batch/(time.time()-start):.0f} Bilder/s', flush=True)
            summe, n = 0.0, 0
            torch.save(netz.state_dict(), os.path.join(ARBEIT, 'foto.pt'))
    torch.save(netz.state_dict(), os.path.join(ARBEIT, 'foto.pt'))
    print('fertig', schritt)


def keras_netz(g, temperatur):
    import tensorflow as tf
    L = tf.keras.layers
    ein = tf.keras.Input((H, B, 3))
    x = L.Rescaling(1.0, offset=-0.5)(ein)

    def conv_bn(x, aus, k, s, pc, pb):
        if k == 3:
            x = L.ZeroPadding2D(1)(x)
        c, bn = L.Conv2D(aus, k, s, 'valid', use_bias=False), L.BatchNormalization(epsilon=1e-5)
        x = bn(c(x))
        c.set_weights([g[pc + '.weight'].transpose(2, 3, 1, 0)])
        bn.set_weights([g[f'{pb}.{m}'] for m in ('weight', 'bias', 'running_mean', 'running_var')])
        return L.ReLU()(x)

    for i, (aus, s, pool) in enumerate(SCHICHTEN):
        x = conv_bn(x, aus, 3, s, f'rumpf.{i}.0', f'rumpf.{i}.1')
        if pool:
            x = L.MaxPooling2D(2)(x)
    x = conv_bn(x, KOPF, 1, 1, 'eng.0', 'eng.1')
    x = L.Reshape((KOPF * 24,))(x)
    fc = L.Dense(MERKMALE, activation='relu')
    m = fc(x)
    fc.set_weights([g['fc.weight'].T, g['fc.bias']])
    d = L.Dense(KLASSEN)
    z = d(m)
    d.set_weights([g['aus.weight'].T, g['aus.bias']])
    s = L.Softmax(name='a_softmax')(L.Rescaling(1.0 / temperatur)(z))
    return tf.keras.Model(ein, [m, s])  # Konverter dreht die Reihenfolge: TFLite 0 = Softmax, 1 = Merkmale


def exportiere(a):
    os.environ.setdefault('TF_CPP_MIN_LOG_LEVEL', '2')
    import tensorflow as tf
    from ai_edge_litert.interpreter import Interpreter
    netz = Netz()
    netz.load_state_dict(torch.load(os.path.join(ARBEIT, 'foto.pt')))
    netz.eval()
    vx = np.load(os.path.join(ARBEIT, 'val_x.npy'), mmap_mode='r')
    vy = torch.from_numpy(np.load(os.path.join(ARBEIT, 'val_y.npy')).astype(np.int64))
    z = logits(netz, vx)
    temps = np.arange(0.3, 3.01, 0.05)
    T = float(temps[int(np.argmin([F.cross_entropy(z / float(t), vy).item() for t in temps]))])
    print('Temperatur', round(T, 2))
    k = keras_netz({n: v.numpy() for n, v in netz.state_dict().items()}, T)
    probe = mitte(roh(vx, slice(0, 64)))
    with torch.no_grad():
        ref_s = torch.softmax(netz(probe) / T, 1).numpy()
        ref_m = netz.merkmale(probe).numpy()
    probe = probe.permute(0, 2, 3, 1).numpy()
    with tempfile.TemporaryDirectory() as o:
        k.export(o, verbose=False, input_signature=[tf.TensorSpec([None, H, B, 3], tf.float32, name='felder')])
        modell = tf.lite.TFLiteConverter.from_saved_model(o).convert()
    ZIEL.write_bytes(modell)
    it = Interpreter(model_content=modell, num_threads=2)
    e = it.get_input_details()[0]['index']
    for n in (1, 64):
        it.resize_tensor_input(e, [n, H, B, 3])
        it.allocate_tensors()
        it.set_tensor(e, probe[:n])
        it.invoke()
        aus = [it.get_tensor(d['index']) for d in it.get_output_details()]
        assert aus[0].shape == (n, 13) and aus[1].shape == (n, MERKMALE), [x.shape for x in aus]
        print(f'N={n}: Abweichung {np.abs(aus[0]-ref_s[:n]).max():.1e} / {np.abs(aus[1]-ref_m[:n]).max():.1e}')
    print('Groesse', len(modell))


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('--minuten', type=float, default=45)
    ap.add_argument('--batch', type=int, default=128)
    ap.add_argument('--lr', type=float, default=3e-3)
    ap.add_argument('--export', action='store_true')
    a = ap.parse_args()
    torch.set_num_threads(int(os.environ.get('THREADS', '1')))
    exportiere(a) if a.export else trainiere(a)
