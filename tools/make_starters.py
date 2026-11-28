#!/usr/bin/env python3
"""Original starter stickers (drawn with Pillow, no third-party art). Pack needs >=3 stickers."""
import math, sys, os
from PIL import Image, ImageDraw
S = 512; out = sys.argv[1]; os.makedirs(out, exist_ok=True)
BG = (26, 28, 35)
def face(t):
    im = Image.new("RGB", (S, S), BG); d = ImageDraw.Draw(im)
    b = abs(math.sin(t * math.pi)); cy = 300 - 110 * b; sq = 1 + 0.08 * (1 - b)
    r = 150
    d.ellipse([S/2 - r*sq, cy - r/sq, S/2 + r*sq, cy + r/sq], fill=(255, 184, 77))
    for ex in (-55, 55): d.ellipse([S/2 + ex - 16, cy - 40, S/2 + ex + 16, cy - 8], fill=BG)
    d.arc([S/2 - 70, cy - 20, S/2 + 70, cy + 80], 20, 160, fill=BG, width=14)
    d.ellipse([S/2 - 90*b - 20, 440, S/2 + 90*b + 20, 470], fill=(14, 15, 19))
    return im
def heart(t):
    im = Image.new("RGB", (S, S), BG); d = ImageDraw.Draw(im)
    k = 1 + 0.18 * math.sin(t * 2 * math.pi); pts = []
    for i in range(120):
        a = i / 120 * 2 * math.pi
        x = 16 * math.sin(a) ** 3; y = 13 * math.cos(a) - 5 * math.cos(2*a) - 2 * math.cos(3*a) - math.cos(4*a)
        pts.append((S/2 + x * 12 * k, S/2 - y * 12 * k + 10))
    d.polygon(pts, fill=(255, 92, 120)); return im
def star(t):
    im = Image.new("RGB", (S, S), BG); d = ImageDraw.Draw(im); pts = []
    rot = t * 2 * math.pi / 5
    for i in range(10):
        a = rot + i * math.pi / 5 - math.pi / 2; r = 190 if i % 2 == 0 else 80
        pts.append((S/2 + r * math.cos(a), S/2 + r * math.sin(a)))
    d.polygon(pts, fill=(92, 225, 185)); return im
for name, fn in (("starter1", face), ("starter2", heart), ("starter3", star)):
    fr = [fn(i / 14) for i in range(14)]
    fr[0].save(f"{out}/{name}.webp", save_all=True, append_images=fr[1:], duration=80, loop=0, quality=55, method=4)
    fr[0].resize((96, 96), Image.LANCZOS).save(f"{out}/{name}.png")
print("ok")
