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

# ---- 0.3.1 extra sounds ----
def voice(f0, dur, F1=800, F2=1300, vol=0.6, f1=None, decay=2.0, vib=0.0):
    import numpy as np
    n = int(SR * dur); f1 = f0 if f1 is None else f1
    i = np.arange(n)
    f = (f0 + (f1 - f0) * i / n) * (1 + vib * np.sin(2 * np.pi * 6 * i / SR))
    ph = np.cumsum(2 * np.pi * f / SR)
    v = np.zeros(n)
    for k in range(1, 22):
        fk = f * k
        a = np.exp(-((fk - F1) / 280) ** 2) + 0.6 * np.exp(-((fk - F2) / 380) ** 2) + 0.05 / k
        a = np.where(fk > 5000, 0, a)
        v += a * np.sin(k * ph)
    t = i / SR; d = n / SR
    e = np.minimum(1, t / 0.01) * np.minimum(1, np.maximum(0, (d - t) / 0.05))
    return list(v * vol * 0.35 * e * np.exp(-decay * i / n))
def hahaha(f, count, gap, F1=800, F2=1300, drop=0.97):
    o = []
    for k in range(count):
        o += pad(voice(f * drop ** k, 0.13, F1, F2, 0.8, decay=3), gap)
    return o
def clap(vol=0.8):
    return cat(noise(0.012, vol, 2, 0.9), noise(0.1, vol * 0.6, 7, 0.55))
def sirenwave(lo, hi, dur, rate):
    n = int(SR * dur); return [math.sin(2 * math.pi * (lo + (hi - lo) * (0.5 + 0.5 * math.sin(2 * math.pi * rate * i / SR))) * i / SR) * 0.5 * env(i, n) for i in range(n)]
def arp(freqs, d, shape="square", vol=0.45, decay=2.0):
    return cat(*[tone(f, f, d, vol, shape, decay) for f in freqs])
def stretch(p, f): return p[:int(len(p) * f)]
# laughs
S["haha"] = hahaha(210, 4, 0.06)
S["hehe"] = hahaha(300, 3, 0.1, 700, 2000)
S["giggle"] = hahaha(420, 6, 0.04, 600, 2400, 0.985)
S["evil"] = cat(voice(130, 0.35, 600, 1000, 0.9, 150, 1.0, 0.03), pad(hahaha(150, 4, 0.05, 500, 900, 0.96), 0.1))
S["chuckle"] = hahaha(180, 3, 0.09, 900, 1500, 0.95)
S["lol"] = hahaha(250, 8, 0.03, 850, 1500, 0.985)
S["snort"] = cat(noise(0.12, 0.7, 3, 0.2), pad(tone(300, 120, 0.2, 0.6, "saw", 3), 0.02))
# claps
S["clap"] = clap()
S["claps"] = cat(*[pad(clap(0.7), 0.1) for _ in range(4)])
ap = [0.0] * int(SR * 2.0)
for _ in range(110):
    st = int(random.uniform(0, 1.7) * SR); c = clap(random.uniform(0.15, 0.4))
    for i, v in enumerate(c):
        if st + i < len(ap): ap[st + i] += v
S["applause"] = ap
S["rimshot"] = cat(mix(tone(200, 120, 0.1, 0.9, decay=6), noise(0.08, 0.5, 6, 0.6)), pad(mix(tone(260, 170, 0.1, 0.9, decay=6), noise(0.08, 0.5, 6, 0.6)), 0.06), pad(noise(0.7, 0.8, 3, 0.95), 0.12))
S["cheer"] = mix(voice(330, 0.9, 700, 1200, 0.8, 520, 1.5, 0.02), pad(voice(440, 0.7, 800, 1500, 0.6, 620, 1.5, 0.02), 0.1), noise(0.5, 0.2, 2, 0.8))
S["snap"] = cat(noise(0.004, 1.0, 1, 0.95), noise(0.05, 0.4, 8, 0.7))
# alerts
S["notify"] = cat(tone(1047, 1047, 0.12, 0.5, "sine", 2), tone(1568, 1568, 0.35, 0.5, "sine", 4))
S["message"] = cat(tone(880, 880, 0.08, 0.5, "sine", 2), pad(tone(1175, 1175, 0.2, 0.5, "sine", 3), 0.03))
S["doorbell"] = cat(mix(tone(659, 659, 0.6, 0.5, decay=3), tone(1318, 1318, 0.6, 0.15, decay=5)), mix(tone(523, 523, 0.9, 0.5, decay=3), tone(1046, 1046, 0.9, 0.15, decay=5)))
S["ring"] = cat(*[mix(tone(1000, 1000, 0.07, 0.4, "square", 0.5), tone(1300, 1300, 0.07, 0.4, "square", 0.5)) if k % 2 == 0 else [0.0] * int(SR * 0.05) for k in range(8)] + [[0.0] * int(SR * 0.1)] + [mix(tone(1000, 1000, 0.07, 0.4, "square", 0.5), tone(1300, 1300, 0.07, 0.4, "square", 0.5)) if k % 2 == 0 else [0.0] * int(SR * 0.05) for k in range(8)])
S["beep"] = tone(1000, 1000, 0.25, 0.5, "sine", 0.1)
S["siren"] = sirenwave(600, 1200, 1.6, 1.2)
S["buzzer"] = tone(130, 130, 0.6, 0.6, "square", 0.2)
S["warning"] = cat(*[tone(500, 500, 0.12, 0.5, "square", 0.3) if k % 2 == 0 else [0.0] * int(SR * 0.08) for k in range(7)])
S["chime"] = mix(tone(1568, 1568, 1.2, 0.35, decay=4), pad(tone(1976, 1976, 1.0, 0.3, decay=4), 0.12), pad(tone(2349, 2349, 0.8, 0.25, decay=4), 0.24))
S["tick"] = cat(*[pad(tone(1800, 1800, 0.02, 0.6, decay=3), 0.23) for _ in range(4)])
# surprise
S["gasp"] = cat(noise(0.25, 0.7, 1.0, 0.25))
S["gasp"] = [v * (i / len(S["gasp"])) for i, v in enumerate(S["gasp"])]
S["boom"] = mix(tone(90, 30, 0.9, 1.0, decay=3), noise(0.5, 0.6, 4, 0.1))
S["sting"] = cat(mix(tone(220, 220, 0.5, 0.5, "saw", 1.5), tone(233, 233, 0.5, 0.5, "saw", 1.5), tone(330, 330, 0.5, 0.4, "saw", 1.5)))
S["scratch"] = [math.sin(2 * math.pi * (400 + 1500 * ((i / SR * 9) % 1)) * i / SR) * 0.4 * (1 - i / (SR * 0.4)) + random.uniform(-0.15, 0.15) for i in range(int(SR * 0.4))]
S["suspense"] = cat(tone(110, 110, 0.4, 0.6, "saw", 0.5), tone(116, 116, 0.4, 0.6, "saw", 0.5), tone(123, 123, 0.7, 0.7, "saw", 0.8))
S["spring"] = tone(150, 900, 0.5, 0.6, "sine", 1.5)
S["magic"] = cat(*[tone(f, f, 0.1, 0.4, "sine", 2) for f in [1047, 1319, 1568, 2093, 2637, 3136]]) + tone(3136, 3136, 0.6, 0.3, "sine", 4)
# sad
S["trombone"] = cat(*[voice(f, d, 500, 900, 0.9, f * 0.97, 0.8, 0.02) for f, d in [(233, 0.4), (220, 0.4), (208, 0.4)]], voice(196, 1.0, 500, 900, 0.9, 150, 1.0, 0.06))
S["fail"] = cat(tone(400, 300, 0.2, 0.55, "saw", 1), tone(300, 200, 0.2, 0.55, "saw", 1), tone(200, 100, 0.5, 0.55, "saw", 1.5))
_sg = noise(0.9, 0.5, 0, 0.12)
S["sigh"] = [v * math.sin(math.pi * i / len(_sg)) for i, v in enumerate(_sg)]
S["cry"] = cat(*[voice(400, 0.25, 700, 1100, 0.7, 330, 1.5, 0.03) for _ in range(3)])
S["down"] = tone(900, 120, 0.8, 0.6, "sine", 1)
S["sadviolin"] = cat(*[tone(f, f, 0.45, 0.5, "saw", 0.8) for f in [440, 415, 392, 370]])
# short music
S["win"] = arp([523, 659, 784, 1047, 784, 1047], 0.1)
S["levelup"] = arp([392, 523, 659, 784, 1047, 1319], 0.08, "square")
S["gameover"] = arp([523, 494, 466, 440, 392, 330, 262], 0.12, "square", 0.45, 0.8)
S["funk"] = cat(*[tone(f, f, 0.14, 0.7, "saw", 4) if f else [0.0] * int(SR * 0.14) for f in [110, 0, 110, 165, 0, 147, 110, 0]])
S["jingle"] = arp([659, 659, 784, 659, 880, 784], 0.14, "sine", 0.5, 2.5)
S["fanfare"] = cat(arp([523, 523, 523], 0.1, "saw", 0.5), mix(tone(698, 698, 0.4, 0.5, "saw", 1.5), tone(523, 523, 0.4, 0.3, "saw", 1.5)), mix(tone(784, 784, 0.8, 0.5, "saw", 1.5), tone(587, 587, 0.8, 0.3, "saw", 1.5)))
S["lullaby"] = arp([392, 392, 494, 392, 494, 587], 0.25, "sine", 0.5, 1.5)
S["disco"] = cat(*[mix(tone(60, 40, 0.12, 0.9, decay=4), noise(0.02, 0.2)) if k % 2 == 0 else pad(noise(0.05, 0.4, 6, 0.9), 0.07) for k in range(8)])
S["oriental"] = arp([392, 415, 523, 494, 415, 392], 0.16, "saw", 0.45, 1.5)
S["harp"] = cat(*[pad(tone(f, f, 0.5, 0.4, "sine", 3), 0.0) for f in [262, 330, 392, 523, 659, 784]]) 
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
