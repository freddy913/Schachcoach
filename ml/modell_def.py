"""Netzaufbau. Kanäle zentral, damit Training (PyTorch) und Export (Keras) übereinstimmen."""
# (Kanäle, Schrittweite, danach Max-Pooling)
SCHICHTEN = [(24, 2, False), (40, 1, True), (64, 1, False), (64, 1, True),
             (96, 1, False), (96, 1, True), (128, 1, False)]
KOPF = 40      # 1x1-Faltung vor der letzten Schicht; das 4x4-Raster bleibt erhalten
KLASSENZAHL = 13
