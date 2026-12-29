#!/usr/bin/env python3
"""Baut aus original.png (Vorlage des Inhabers) alle Logo-Dateien für App, Web-Player, Webseite und Play Store: python3 marke/bauen.py"""
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
H = os.path.dirname(os.path.abspath(__file__)); P = lambda *a: os.path.join(H, *a)
im = Image.open(P('original.png')).convert('RGB'); N = im.size[0]
GRUND = (5, 4, 10)
G = Image.Resampling.LANCZOS

# Weiße Ecken der Vorlage: von den vier Ecken aus fluten, Rand etwas einziehen
a = np.asarray(im.convert('L')).copy(); hell = Image.fromarray(((a > 40) * 255).astype('uint8')).copy()
for p in [(0, 0), (N - 1, 0), (0, N - 1), (N - 1, N - 1)]: ImageDraw.floodfill(hell, p, 128)
maske = Image.fromarray(((np.asarray(hell) != 128) * 255).astype('uint8')).filter(ImageFilter.MinFilter(7)).filter(ImageFilter.GaussianBlur(1.2))
voll = Image.new('RGB', (N, N), GRUND); voll.paste(im, (0, 0), maske)   # randlos, ohne weiße Ecken
frei = im.copy(); frei.putalpha(maske)                                  # abgerundet, durchsichtige Ecken

# Nur das Zeichen (Kopfhörer mit Play), ohne Schrift, für kleine Größen
S, X0, Y0 = 960, 131, -40
q = Image.new('RGB', (S, S), GRUND); q.paste(voll, (-X0, -Y0)); q = np.asarray(q).astype(float)
for x in range(S):
    ende = (762 if 296 < x + X0 < 556 else 723) - Y0   # darunter beginnt die Schrift
    q[ende:, x] = GRUND
    f = np.linspace(1, 0, 12)[:, None]; q[ende - 12:ende, x] = q[ende - 12:ende, x] * f + np.array(GRUND) * (1 - f)
for x in range(S):  # weicher Übergang am linken und rechten Rand
    f = min(1, x / 60, (S - 1 - x) / 60); q[:, x] = q[:, x] * f + np.array(GRUND) * (1 - f)
mitte = Image.fromarray(q.clip(0, 255).astype('uint8'))
zeichen = Image.new('RGB', (S, S), GRUND); zeichen.paste(mitte.crop((0, 100, S, S)), (0, 160 - 40))
def rund(b, r):
    m = Image.new('L', (b.size[0] * 4,) * 2); ImageDraw.Draw(m).rounded_rectangle((0, 0, m.size[0] - 1, m.size[0] - 1), int(m.size[0] * r), fill=255)
    b = b.convert('RGB'); b.putalpha(m.resize(b.size, G)); return b

frei.save(P('logo.png'), optimize=True); frei.resize((512, 512), G).save(P('logo-512.png'), optimize=True)
rund(zeichen.resize((512, 512), G), .22).save(P('zeichen-512.png'), optimize=True)
R = P('..', 'app/src/main/res')
os.makedirs(R + '/drawable-nodpi', exist_ok=True)
zeichen.resize((192, 192), G).save(R + '/drawable-nodpi/zeichen.png', optimize=True)
# App-Symbol: Die sichtbaren 72 von 108 dp zeigen das ganze Logo, auch bei runden Symbolen bleibt die Schrift vollständig
v = Image.new('RGB', (648, 648), GRUND); v.paste(voll.resize((432, 432), G), (108, 108))
os.makedirs(R + '/drawable-nodpi', exist_ok=True); v.save(R + '/drawable-nodpi/ic_logo.png', optimize=True)
voll.resize((512, 512), G).save(P('..', 'store/play/symbol.png'), optimize=True)
