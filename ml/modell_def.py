"""Netzaufbau. Kanäle zentral, damit Training (PyTorch) und Export (Keras) übereinstimmen."""
# (Kanäle, Schrittweite, danach Max-Pooling)
SCHICHTEN = [(16, 2, False), (24, 1, True), (48, 1, False), (56, 1, True),
             (80, 1, False), (96, 1, True), (128, 1, False)]
KOPF = 40      # 1x1-Faltung vor der letzten Schicht; das 4x4-Raster bleibt erhalten
KLASSENZAHL = 13
