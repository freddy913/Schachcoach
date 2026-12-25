"""PyTorch-Gewichte -> gleich aufgebautes Keras-Netz -> TFLite (TensorFlow-Lite-Konverter).

Aufruf: python3 export.py [--gewichte /tmp/ml/bestes.pt]
Die Temperatur der Softmax wird auf den Validierungskacheln (nur Trainingssätze) angepasst.
"""
import argparse
import hashlib
import os
import tempfile
from pathlib import Path

os.environ.setdefault("TF_CPP_MIN_LOG_LEVEL", "2")

import numpy as np
import tensorflow as tf
import torch

from modell_def import KLASSENZAHL, KOPF, SCHICHTEN
from training import TMP, Netz

ZIEL = Path(__file__).parent / "modell" / "figuren_screenshot.tflite"


def keras_netz(gewichte, temperatur):
    L = tf.keras.layers
    ein = tf.keras.Input((64, 64, 3))
    x = L.Rescaling(1.0, offset=-0.5)(ein)

    def conv_bn(x, aus, k, schritt, praefix_c, praefix_b):
        if k == 3:  # explizites Padding wie in PyTorch (SAME wäre bei Schritt 2 asymmetrisch)
            x = L.ZeroPadding2D(1)(x)
        c = L.Conv2D(aus, k, schritt, "valid", use_bias=False)
        b = L.BatchNormalization(epsilon=1e-5)
        x = b(c(x))
        c.set_weights([gewichte[praefix_c + ".weight"].transpose(2, 3, 1, 0)])
        b.set_weights([gewichte[f"{praefix_b}.{n}"] for n in ("weight", "bias", "running_mean", "running_var")])
        return L.ReLU()(x)

    for i, (aus, schritt, pool) in enumerate(SCHICHTEN):
        x = conv_bn(x, aus, 3, schritt, f"rumpf.{i}.0", f"rumpf.{i}.1")
        if pool:
            x = L.MaxPooling2D(2)(x)
    x = conv_bn(x, KOPF, 1, 1, "eng.0", "eng.1")
    x = L.Reshape((16 * KOPF,))(x)
    d = L.Dense(KLASSENZAHL)
    x = d(x)
    d.set_weights([gewichte["aus.weight"].T, gewichte["aus.bias"]])
    x = L.Rescaling(1.0 / temperatur)(x)
    return tf.keras.Model(ein, L.Softmax()(x))


@torch.no_grad()
def logits(netz, x):
    return torch.cat([netz(torch.from_numpy(x[i:i + 500]).permute(0, 3, 1, 2).float() / 255)
                      for i in range(0, len(x), 500)])


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--gewichte", default=str(TMP / "bestes.pt"))
    p.add_argument("--temperatur", type=float, default=None)
    p.add_argument("--ziel", default=str(ZIEL))
    a = p.parse_args()
    torch.set_num_threads(2)
    netz = Netz()
    netz.load_state_dict(torch.load(a.gewichte))
    netz.eval()
    vx, vy = np.load(TMP / "val_x.npy"), torch.from_numpy(np.load(TMP / "val_y.npy").astype(np.int64))
    z = logits(netz, vx)
    temperaturen = np.arange(0.6, 3.01, 0.05)
    nll = [torch.nn.functional.cross_entropy(z / float(t), vy).item() for t in temperaturen]
    T = a.temperatur or float(temperaturen[int(np.argmin(nll))])
    print(f"Temperatur {T:.2f}")
    k = keras_netz({n: v.numpy() for n, v in netz.state_dict().items()}, T)
    probe = vx[:64].astype(np.float32) / 255
    ref = torch.softmax(z[:64] / T, 1).numpy()
    print("max. Abweichung Keras/PyTorch:", float(np.abs(k(probe).numpy() - ref).max()))

    # Umweg über SavedModel: so werden die Gewichte zuverlässig als Konstanten eingebettet
    with tempfile.TemporaryDirectory() as ordner:
        k.export(ordner, verbose=False, input_signature=[tf.TensorSpec([None, 64, 64, 3], tf.float32, name="kacheln")])
        modell = tf.lite.TFLiteConverter.from_saved_model(ordner).convert()
    if len(modell) < 500_000:
        raise SystemExit(f"Modell verdächtig klein ({len(modell)} Byte): Gewichte fehlen")
    Path(a.ziel).parent.mkdir(exist_ok=True)
    Path(a.ziel).write_bytes(modell)

    from ai_edge_litert.interpreter import Interpreter
    it = Interpreter(model_content=modell, num_threads=2)
    ein = it.get_input_details()[0]["index"]
    for n in (1, 64):
        it.resize_tensor_input(ein, [n, 64, 64, 3])
        it.allocate_tensors()
        it.set_tensor(ein, probe[:n])
        it.invoke()
        aus = it.get_tensor(it.get_output_details()[0]["index"])
        assert np.abs(aus - ref[:n]).max() < 1e-3, "TFLite weicht von PyTorch ab"
        print(f"N={n}: Ausgabe {aus.shape}, max. Abweichung TFLite/PyTorch {np.abs(aus - ref[:n]).max():.2e}")
    print(f"Größe {len(modell)} Byte, SHA-256 {hashlib.sha256(modell).hexdigest()}")


if __name__ == "__main__":
    main()
