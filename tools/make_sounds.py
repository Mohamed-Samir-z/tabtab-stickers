#!/usr/bin/env python3
"""Synthesizes the original sound pack (no third-party audio). Output: WAV then ffmpeg -> m4a."""
import math, random, struct, wave, subprocess, os, sys
SR = 44100
random.seed(7)
def env(i, n, a=0.005, r=0.1):
    t = i / SR; d = n / SR
    return min(1, t / a) * min(1, max(0, (d - t) / r))
def tone(f0, f1, dur, vol=0.6, shape="sine", decay=3.0):
    n = int(SR * dur); out = []; ph = 0
    for i in range(n):
        f = f0 + (f1 - f0) * i / n
        ph += 2 * math.pi * f / SR
        s = math.sin(ph) if shape == "sine" else (1 if math.sin(ph) > 0 else -1) * 0.5 if shape == "square" else math.sin(ph) + 0.5 * math.sin(2 * ph) + 0.25 * math.sin(3 * ph)
        out.append(s * vol * env(i, n) * math.exp(-decay * i / n))
    return out
def noise(dur, vol=0.5, decay=4.0, lp=0.3):
    n = int(SR * dur); y = 0; out = []
    for i in range(n):
        y += lp * (random.uniform(-1, 1) - y)
        out.append(y * vol * env(i, n) * math.exp(-decay * i / n))
    return out
def mix(*parts):
    n = max(len(p) for p in parts); o = [0.0] * n
    for p in parts:
        for i, v in enumerate(p): o[i] += v
    return o
def cat(*parts):
    o = []
    for p in parts: o += p
    return o
def pad(p, s): return [0.0] * int(SR * s) + p
S = {}
S["pop"] = cat(tone(900, 250, 0.09, 0.8, decay=6), noise(0.03, 0.2))
S["boing"] = tone(180, 520, 0.55, 0.7, "saw", decay=2.2)
bo = [0.0]*int(SR*0.55)
for i in range(len(bo)):
    f = 300 + 140 * math.sin(2 * math.pi * 9 * i / SR) * math.exp(-3 * i / len(bo))
    bo[i] = math.sin(2 * math.pi * f * i / SR) * 0.6 * env(i, len(bo)) * math.exp(-2.5 * i / len(bo))
S["boing"] = bo
S["ding"] = mix(tone(1318, 1318, 0.9, 0.5, decay=4), tone(2637, 2637, 0.9, 0.2, decay=6))
S["whoosh"] = noise(0.7, 0.9, decay=1.2, lp=0.08)
S["whoosh"] = [v * math.sin(math.pi * i / len(S["whoosh"])) for i, v in enumerate(S["whoosh"])]
notes = [523, 659, 784, 1047]
S["tada"] = cat(*[tone(f, f, 0.12, 0.5, "saw", 1.5) for f in notes[:3]], mix(tone(1047, 1047, 0.7, 0.5, "saw", 2.5), tone(784, 784, 0.7, 0.35, "saw", 2.5), tone(523, 523, 0.7, 0.35, "saw", 2.5)))
S["sad"] = cat(tone(392, 392, 0.35, 0.55, "saw", 1), tone(370, 370, 0.35, 0.55, "saw", 1), tone(349, 349, 0.35, 0.55, "saw", 1), tone(330, 262, 0.9, 0.55, "saw", 1.2))
S["coin"] = cat(tone(988, 988, 0.08, 0.5, "square", 1), tone(1319, 1319, 0.5, 0.5, "square", 4))
S["wow"] = tone(250, 700, 0.35, 0.6, "saw", 1)+tone(700, 180, 0.6, 0.6, "saw", 2)
bub = []
for k in range(5):
    f = random.randint(400, 900); bub += pad(tone(f, f * 2, 0.08, 0.5, decay=4), 0.05)
S["bubble"] = bub
S["drum"] = cat(mix(tone(160, 55, 0.25, 0.9, decay=5), noise(0.05, 0.3)), pad(mix(tone(220, 90, 0.2, 0.8, decay=5), noise(0.08, 0.4, lp=0.6)), 0.08), pad(noise(0.35, 0.8, decay=5, lp=0.9), 0.03))
S["alarm"] = cat(*[tone(880 if k % 2 == 0 else 660, 880 if k % 2 == 0 else 660, 0.18, 0.5, "square", 0.3) for k in range(6)])
S["zap"] = tone(2000, 120, 0.3, 0.6, "saw", 2.5)
out = sys.argv[1]; os.makedirs(out, exist_ok=True)
for k, v in S.items():
    pk = max(abs(x) for x in v) or 1; v = [x / pk * 0.85 for x in v]
    w = f"/tmp/{k}.wav"
    with wave.open(w, "wb") as f:
        f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR)
        f.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, x)) * 32767)) for x in v))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", w, "-c:a", "aac", "-b:a", "64k", f"{out}/{k}.m4a"], check=True)
    os.remove(w)
print("ok", len(S))
