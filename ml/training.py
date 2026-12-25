"""Training des Kachel-CNN auf der CPU (PyTorch).

Aufruf: python3 training.py [--bilder 2400000] [--minuten 50]
Die Wahl des Zwischenstands geschieht nur auf Validierungskacheln aus den Trainingssätzen.
"""
import argparse
import os
import time
from pathlib import Path

import numpy as np
import torch
from torch import nn
from torch.nn import functional as F

from modell_def import KLASSENZAHL, KOPF, SCHICHTEN

TMP = Path(os.environ.get("ML_TMP", "/tmp/ml"))


class Netz(nn.Module):
    def __init__(self):
        super().__init__()
        teile, ein = [], 3
        for aus, schritt, pool in SCHICHTEN:
            teile.append(nn.Sequential(nn.Conv2d(ein, aus, 3, schritt, 1, bias=False), nn.BatchNorm2d(aus),
                                       nn.ReLU(), nn.MaxPool2d(2) if pool else nn.Identity()))
            ein = aus
        self.rumpf = nn.Sequential(*teile)
        self.eng = nn.Sequential(nn.Conv2d(ein, KOPF, 1, bias=False), nn.BatchNorm2d(KOPF), nn.ReLU())
        self.drop = nn.Dropout(0.15)
        self.aus = nn.Linear(KOPF * 16, KLASSENZAHL)

    def forward(self, x):  # x: [N,3,64,64] in 0..1
        x = self.eng(self.rumpf(x - 0.5))
        # Reihenfolge wie bei Keras Flatten (NHWC), damit die Gewichte 1:1 passen
        return self.aus(self.drop(x.permute(0, 2, 3, 1).flatten(1)))


class Kacheldatei:
    """Liest einzelne Kacheln per pread, ohne die Datei in den Prozess einzublenden."""

    def __init__(self, pfad):
        m = np.load(pfad, mmap_mode="r")
        self.n, self.start, self.form = len(m), m.offset, m.shape[1:]
        self.groesse = int(np.prod(self.form))
        del m
        self.fd = os.open(pfad, os.O_RDONLY)

    def __len__(self):
        return self.n

    def __getitem__(self, idx):
        roh = b"".join(os.pread(self.fd, self.groesse, self.start + int(i) * self.groesse) for i in idx)
        return np.frombuffer(roh, np.uint8).reshape((len(idx),) + self.form)


class Verbund:
    """Mehrere memmap-Dateien wie ein Feld ansprechen (Indizes aufsteigend sortiert)."""

    def __init__(self, teile):
        self.teile = teile
        self.grenzen = np.cumsum([0] + [len(t) for t in teile])

    def __getitem__(self, idx):
        schnitte = np.searchsorted(idx, self.grenzen)
        return np.concatenate([t[idx[a:b] - g] for t, g, a, b in zip(self.teile, self.grenzen, schnitte, schnitte[1:])])


def stapel(x, y, idx, rng, augment):
    bx = torch.from_numpy(np.ascontiguousarray(x[idx])).permute(0, 3, 1, 2).float().div_(255)
    by = torch.from_numpy(y[idx].astype(np.int64))
    if augment:
        # billige Zusatzstreuung je Stapel: Versatz um bis zu 2 Pixel, Helligkeit/Farbkanäle
        dy, dx = rng.integers(-2, 3, 2)
        bx = F.pad(bx, (2, 2, 2, 2), mode="replicate")[:, :, 2 + dy:66 + dy, 2 + dx:66 + dx]
        gain = 1 + (torch.rand(len(bx), 3, 1, 1) - 0.5) * 0.16
        bx = (bx * gain).clamp_(0, 1)
    return bx.contiguous(memory_format=torch.channels_last), by


@torch.no_grad()
def bewerte(netz, x, y):
    netz.eval()
    richtig, verlust = 0, 0.0
    for i in range(0, len(y), 500):
        bx, by = stapel(x, y, np.arange(i, min(i + 500, len(y))), None, False)
        z = netz(bx)
        richtig += (z.argmax(1) == by).sum().item()
        verlust += F.cross_entropy(z, by, reduction="sum").item()
    return richtig / len(y), verlust / len(y)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--bilder", type=int, default=2_400_000, help="höchstens so viele Trainingsbilder")
    p.add_argument("--minuten", type=float, default=50, help="Zeitbudget")
    p.add_argument("--batch", type=int, default=192)
    p.add_argument("--lr", type=float, default=4e-3)
    p.add_argument("--daten", nargs="+", default=["train"], help="Namen der Kacheldateien unter /tmp/ml")
    p.add_argument("--weiter", action="store_true", help="von --start weitertrainieren")
    p.add_argument("--start", default=str(TMP / "bestes.pt"))
    p.add_argument("--name", default="bestes", help="Dateiname der Gewichte unter /tmp/ml")
    p.add_argument("--threads", type=int, default=1, help="1 ist auf ausgelasteten Rechnern am schnellsten")
    a = p.parse_args()
    torch.set_num_threads(a.threads)
    torch.manual_seed(1)
    rng = np.random.default_rng(1)
    xs = [Kacheldatei(TMP / f"{n}_x.npy") for n in a.daten]
    y = np.concatenate([np.load(TMP / f"{n}_y.npy") for n in a.daten])
    x = Verbund(xs)
    vx, vy = np.load(TMP / "val_x.npy"), np.load(TMP / "val_y.npy")
    netz = Netz().to(memory_format=torch.channels_last)
    if a.weiter:
        netz.load_state_dict(torch.load(a.start))
    print("Parameter:", sum(t.numel() for t in netz.parameters()), flush=True)
    opt = torch.optim.AdamW(netz.parameters(), lr=a.lr, weight_decay=0.05)
    gesamt = a.bilder // a.batch
    bester, start, schritt, fortschritt = 0.0, time.time(), 0, 0.0
    perm, pos = rng.permutation(len(y)), 0
    summe, anzahl = 0.0, 0
    netz.train()
    while fortschritt < 1.0:
        if pos + a.batch > len(y):
            perm, pos = rng.permutation(len(y)), 0
        # sortierte Indizes schonen den Plattenzugriff beim memmap
        bx, by = stapel(x, y, np.sort(perm[pos:pos + a.batch]), rng, True)
        pos += a.batch
        # Ein-Zyklus-Plan nach dem weiter fortgeschrittenen Maß: Bildmenge oder Zeitbudget.
        # So endet die Lernrate auch auf einem stark ausgelasteten Rechner bei fast null.
        fortschritt = max((schritt + 1) / gesamt, (time.time() - start) / 60 / a.minuten)
        f = min(fortschritt, 1.0)
        lr = a.lr * (0.1 + 0.9 * f / 0.08) if f < 0.08 else a.lr * (0.005 + 0.995 * 0.5 * (1 + np.cos(np.pi * (f - 0.08) / 0.92)))
        for g in opt.param_groups:
            g["lr"] = float(lr)
        verlust = F.cross_entropy(netz(bx), by, label_smoothing=0.02)
        opt.zero_grad(set_to_none=True)
        verlust.backward()
        opt.step()
        summe += verlust.item()
        anzahl += 1
        schritt += 1
        if schritt % 500 == 0 or fortschritt >= 1.0:
            acc, vl = bewerte(netz, vx, vy)
            netz.train()
            print(f"schritt {schritt} ({100 * f:.0f} %) train {summe / anzahl:.4f} val_acc {acc:.5f} val_loss {vl:.4f} "
                  f"lr {lr:.2e} {schritt * a.batch / (time.time() - start):.0f} Bilder/s", flush=True)
            summe, anzahl = 0.0, 0
            torch.save(netz.state_dict(), TMP / f"{a.name}_letztes.pt")
            if acc >= bester:
                bester = acc
                torch.save(netz.state_dict(), TMP / f"{a.name}.pt")
    print("fertig, beste val_acc", bester)


if __name__ == "__main__":
    main()
