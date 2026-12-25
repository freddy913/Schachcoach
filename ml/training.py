"""Training des Kachel-CNN auf der CPU (PyTorch).

Aufruf: python3 training.py [--epochen 14] [--minuten 60]
Die Epochenwahl geschieht nur auf Validierungskacheln aus den Trainingssätzen.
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
    p.add_argument("--epochen", type=int, default=14)
    p.add_argument("--minuten", type=float, default=75)
    p.add_argument("--batch", type=int, default=192)
    p.add_argument("--lr", type=float, default=4e-3)
    p.add_argument("--weiter", action="store_true", help="von /tmp/ml/bestes.pt weitertrainieren")
    a = p.parse_args()
    torch.set_num_threads(2)
    torch.manual_seed(1)
    rng = np.random.default_rng(1)
    x = np.load(TMP / "train_x.npy", mmap_mode="r")
    y = np.load(TMP / "train_y.npy")
    vx, vy = np.load(TMP / "val_x.npy"), np.load(TMP / "val_y.npy")
    netz = Netz().to(memory_format=torch.channels_last)
    if a.weiter:
        netz.load_state_dict(torch.load(TMP / "bestes.pt"))
    print("Parameter:", sum(t.numel() for t in netz.parameters()), flush=True)
    schritte = len(y) // a.batch
    opt = torch.optim.AdamW(netz.parameters(), lr=a.lr, weight_decay=0.05)
    plan = torch.optim.lr_scheduler.OneCycleLR(opt, a.lr, total_steps=schritte * a.epochen, pct_start=0.08)
    bester, start = 0.0, time.time()
    for ep in range(a.epochen):
        netz.train()
        perm = rng.permutation(len(y))
        summe = 0.0
        t0 = time.time()
        for s in range(schritte):
            # sortierte Indizes schonen den Plattenzugriff beim memmap
            bx, by = stapel(x, y, np.sort(perm[s * a.batch:(s + 1) * a.batch]), rng, True)
            verlust = F.cross_entropy(netz(bx), by, label_smoothing=0.02)
            opt.zero_grad(set_to_none=True)
            verlust.backward()
            opt.step()
            plan.step()
            summe += verlust.item()
            if s % 200 == 0:
                print(f"ep {ep} schritt {s}/{schritte} verlust {verlust.item():.4f} "
                      f"{(s + 1) * a.batch / (time.time() - t0):.0f} Bilder/s", flush=True)
        acc, vl = bewerte(netz, vx, vy)
        print(f"== Epoche {ep}: train {summe / schritte:.4f} val_acc {acc:.5f} val_loss {vl:.4f} "
              f"Zeit {(time.time() - start) / 60:.1f} min", flush=True)
        torch.save(netz.state_dict(), TMP / "letztes.pt")
        if acc >= bester:
            bester = acc
            torch.save(netz.state_dict(), TMP / "bestes.pt")
        if (time.time() - start) / 60 > a.minuten:
            break
    print("fertig, beste val_acc", bester)


if __name__ == "__main__":
    main()
