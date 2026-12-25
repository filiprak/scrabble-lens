"""Trains the tile letter classifier on synthetic tiles and writes letters.bin.

Usage: python3 train_letters.py <folder with TTF fonts> <output letters.bin>
Needs: torch, numpy, opencv-python, pillow. Fonts used: the @expo-google-fonts npm packages of
Montserrat (closest to the real tiles), Figtree, Outfit, Urbanist, Red Hat Display and others.

A sample is a 40x40 gray crop covering 1.25 board squares around a tile. Classes: the 32 letters
(Letters.ALPHABET order), a blank tile, and a tile that is not upright (used to find out which
way the board is turned). The preprocessing (normalize) must match LetterReader.kt.
"""
import glob
import os
import struct
import sys
from multiprocessing import Pool

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ALPHABET = "AĄBCĆDEĘFGHIJKLŁMNŃOÓPRSŚTUWYZŹŻ"
POINTS = {c: p for p, cs in {1: "AEINORSWZ", 2: "CDKLMPTY", 3: "BGHJŁU", 5: "ĄĘFÓŚŻ", 6: "Ć", 7: "Ń", 9: "Ź"}.items() for c in cs}
BLANK, TURNED = 32, 33
SIZE, SPAN, SS = 40, 1.25, 4  # crop pixels, squares covered, supersampling
CELL = SIZE * SS / SPAN  # one board square in supersampled pixels
FONTS = []


def load_fonts(root):
    for path in sorted(glob.glob(os.path.join(root, "**", "*.ttf"), recursive=True)):
        name = os.path.basename(path)
        if "Italic" in name or not any(w in name for w in ("500", "600", "700", "800")):
            continue
        FONTS.extend([path] * (6 if name.startswith("Montserrat_") else 1))


_cache = {}


def font(path, size):
    key = (path, size)
    if key not in _cache:
        _cache[key] = ImageFont.truetype(path, size)
    return _cache[key]


def draw_tile(rng, letter):
    """Ink mask (0..1) of a tile, side = 0.94 of a square."""
    side = int(CELL * 0.94)
    ink = Image.new("L", (side, side), 0)
    if letter is None:
        return np.zeros((side, side), np.float32)
    d = ImageDraw.Draw(ink)
    path = FONTS[rng.integers(len(FONTS))]
    cap = rng.uniform(0.43, 0.52) * side
    if letter in "ĆŃÓŚŹŻ" and rng.random() < 0.5:
        cap *= rng.uniform(0.82, 1)
    f = font(path, max(8, int(cap / 0.70)))
    l, _, r, _ = d.textbbox((0, 0), letter, font=f, anchor="ls")
    x = side * rng.uniform(0.44, 0.53) - (l + r) / 2
    y = side * rng.uniform(0.62, 0.73)
    d.text((x, y), letter, font=f, fill=255, anchor="ls")
    digit = font(path, max(6, int(rng.uniform(0.15, 0.20) * side / 0.70)))
    d.text((side * rng.uniform(0.79, 0.90), side * rng.uniform(0.88, 0.94)), str(POINTS[letter]), font=digit, fill=255, anchor="ms")
    return np.asarray(ink, np.float32) / 255


def put_tile(rng, canvas, cx, cy, letter, turn, white, ink_level):
    mask = np.rot90(draw_tile(rng, letter), turn)
    side = mask.shape[0]
    face = white * (1 - mask * (1 - ink_level))
    shape = np.zeros((side, side), np.float32)
    rad = int(side * 0.06)
    cv2.rectangle(shape, (rad, 0), (side - rad, side), 1, -1)
    cv2.rectangle(shape, (0, rad), (side, side - rad), 1, -1)
    for px in (rad, side - rad - 1):
        for py in (rad, side - rad - 1):
            cv2.circle(shape, (px, py), rad, 1, -1)
    # Thin darker rim, where tiles touch
    rim = cv2.erode(shape, np.ones((3, 3)))
    face = face * (rim + (1 - rim) * rng.uniform(0.45, 0.9))
    m = np.float32([[1, 0, cx - side / 2], [0, 1, cy - side / 2]])
    a = cv2.warpAffine(shape, m, canvas.shape[::-1], flags=cv2.INTER_LINEAR)
    b = cv2.warpAffine(face, m, canvas.shape[::-1], flags=cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE)
    return canvas * (1 - a) + b * a


def normalize(gray):
    """Tile face -> 1, ink -> 0; a tile without ink stays near 1."""
    inner = np.sort(gray[8:32, 8:32].ravel())
    white, dark = inner[int(0.8 * inner.size)], inner[int(0.04 * inner.size)]
    span = max(white - dark, 0.3 * white, 1e-3)
    return np.clip(1 + (gray - white) / span, -0.5, 1.5)


def sample(rng, label):
    n = SIZE * SS
    pad = int(CELL)
    big = n + 2 * pad
    canvas = np.full((big, big), rng.uniform(0.2, 0.6), np.float32)
    mid = big / 2
    first = mid - 1.5 * CELL
    for i in range(3):
        for j in range(3):
            x, y = int(first + i * CELL), int(first + j * CELL)
            level = rng.choice([0.2, 0.5, 0.65, 0.8]) * rng.uniform(0.8, 1.1)
            cv2.rectangle(canvas, (x, y), (int(x + CELL), int(y + CELL)), float(level), -1)
    for i in range(4):
        v = int(first + i * CELL)
        canvas[:, max(0, v - 3):v + 3] = 0.95
        canvas[max(0, v - 3):v + 3, :] = 0.95
    white = rng.uniform(0.92, 1.05)
    ink = rng.uniform(0.15, 0.45)
    turn = 0
    if label == TURNED:
        letter = ALPHABET[rng.integers(32)]
        turn = int(rng.integers(1, 4))
    else:
        letter = None if label == BLANK else ALPHABET[label]
    # Neighbors first, mostly in one direction like words
    sx, sy = rng.normal(0, 0.075, 2).clip(-0.19, 0.19) * CELL
    for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        if rng.random() < 0.4:
            nx, ny = rng.normal(0, 0.03, 2) * CELL
            canvas = put_tile(rng, canvas, mid + sx + nx + dx * CELL * rng.uniform(0.95, 1.02), mid + sy + ny + dy * CELL * rng.uniform(0.95, 1.02),
                              ALPHABET[rng.integers(32)], turn, white * rng.uniform(0.93, 1.05), ink)
    canvas = put_tile(rng, canvas, mid + sx, mid + sy, letter, turn, white, ink)
    # Camera: rotation, scale, slight perspective
    ang, sc = np.deg2rad(rng.normal(0, 3)), rng.normal(1, 0.035)
    m = np.array([[sc * np.cos(ang), -sc * np.sin(ang), 0], [sc * np.sin(ang), sc * np.cos(ang), 0], [0, 0, 1]])
    m[0, 1] += rng.normal(0, 0.03)
    m[2, :2] = rng.normal(0, 0.00025, 2)
    t = np.array([[1, 0, -mid], [0, 1, -mid], [0, 0, 1.0]])
    u = np.array([[1, 0, n / 2], [0, 1, n / 2], [0, 0, 1.0]])
    img = cv2.warpPerspective(canvas, u @ m @ t, (n, n), flags=cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE)
    # Light: gradient, sometimes a soft glare or shadow spot
    yy, xx = np.mgrid[0:n, 0:n].astype(np.float32) / n - 0.5
    img = img * (1 + rng.normal(0, 0.12) * xx + rng.normal(0, 0.12) * yy)
    if rng.random() < 0.25:
        gx, gy = rng.uniform(-0.5, 0.5, 2)
        spot = np.exp(-((xx - gx) ** 2 + (yy - gy) ** 2) / rng.uniform(0.02, 0.2))
        img = img + spot * rng.uniform(-0.25, 0.35)
    blur = rng.uniform(0.5, 7)
    if rng.random() < 0.8:
        img = cv2.GaussianBlur(img, (0, 0), blur / 2 + 0.3)
    if rng.random() < 0.15:
        k = int(rng.integers(5, 13))
        img = cv2.blur(img, (k, 1) if rng.random() < 0.5 else (1, k))
    out = cv2.resize(img, (SIZE, SIZE), interpolation=cv2.INTER_AREA)
    out = out + rng.normal(0, rng.uniform(0, 0.035), out.shape)
    return normalize(np.clip(out, 0, 1.15)).astype(np.float32)


def make(args):
    seed, count = args
    rng = np.random.default_rng(seed)
    labels = rng.integers(0, 32, count)
    r = rng.random(count)
    labels[r < 0.05] = BLANK
    labels[r > 0.80] = TURNED
    x = np.stack([sample(rng, int(l)) for l in labels])
    return (x * 100).astype(np.int16), labels.astype(np.int64)


def main():
    import torch
    from torch import nn

    fonts, out = sys.argv[1:3]
    load_fonts(fonts)
    total, chunk = int(os.environ.get("SAMPLES", 160000)), 1000
    with Pool() as pool:
        parts = pool.map(make, [(s, chunk) for s in range(total // chunk)], chunksize=1)
    x = torch.from_numpy(np.concatenate([p[0] for p in parts])).float()[:, None] / 100
    y = torch.from_numpy(np.concatenate([p[1] for p in parts]))
    hold = 6000
    net = nn.Sequential(
        nn.Conv2d(1, 16, 3, padding=1), nn.ReLU(), nn.MaxPool2d(2),
        nn.Conv2d(16, 32, 3, padding=1), nn.ReLU(), nn.MaxPool2d(2),
        nn.Conv2d(32, 48, 3, padding=1), nn.ReLU(), nn.MaxPool2d(2),
        nn.Flatten(), nn.Dropout(0.25), nn.Linear(48 * 25, 96), nn.ReLU(), nn.Dropout(0.15), nn.Linear(96, 34),
    )
    epochs, batch = 14, 128
    opt = torch.optim.AdamW(net.parameters(), 2e-3, weight_decay=1e-3)
    steps = (len(x) - hold) // batch
    sched = torch.optim.lr_scheduler.OneCycleLR(opt, 4e-3, epochs * steps)
    loss_fn = nn.CrossEntropyLoss(label_smoothing=0.02)
    for epoch in range(epochs):
        net.train()
        order = torch.randperm(len(x) - hold) + hold
        for i in range(steps):
            idx = order[i * batch:(i + 1) * batch]
            opt.zero_grad()
            loss = loss_fn(net(x[idx]), y[idx])
            loss.backward()
            opt.step()
            sched.step()
        net.eval()
        with torch.no_grad():
            pred = net(x[:hold]).argmax(1)
        print(epoch, round(loss.item(), 3), "held-out accuracy", (pred == y[:hold]).float().mean().item(), flush=True)
    names = list(ALPHABET) + ["blank", "turned"]
    wrong = {}
    for t, p in zip(y[:hold].tolist(), pred.tolist()):
        if t != p:
            wrong[names[t] + ">" + names[p]] = wrong.get(names[t] + ">" + names[p], 0) + 1
    print(sorted(wrong.items(), key=lambda e: -e[1])[:15])
    # Per tensor: value count, scale, then 16-bit integers (big-endian)
    with open(out, "wb") as f:
        for p in net.parameters():
            v = p.detach().numpy().ravel()
            scale = float(np.abs(v).max()) / 32767
            f.write(struct.pack(">if", v.size, scale))
            f.write(np.round(v / scale).astype(">i2").tobytes())


if __name__ == "__main__":
    main()
