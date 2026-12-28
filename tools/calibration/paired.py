"""Fit and score a smooth 33³ LUT from a single target camera's real, paired shots."""
import argparse
import json
from pathlib import Path

import cv2
import numpy as np
from scipy.ndimage import gaussian_filter, map_coordinates
from skimage.color import deltaE_ciede2000, rgb2lab

from histogram import read

GRID = 33
IDENTITY = np.moveaxis(np.indices((GRID,) * 3, dtype=np.float32)[::-1], 0, -1) * (255 / (GRID - 1))


def split(rows):
    groups = {}
    paths = set()
    result = {"train": [], "validation": [], "test": []}
    for row in rows:
        group, part = row["group"].strip().casefold(), row["split"]
        if not group or part not in result or groups.setdefault(group, part) != part:
            raise ValueError("Use one split per photographer or session")
        for key in ("source", "target"):
            path = Path(row[key]).resolve()
            if path in paths:
                raise ValueError(f"Reused photo: {path}")
            paths.add(path)
        result[part].append(row)
    if not all(result.values()):
        raise ValueError("Need disjoint training, validation and test groups")
    return result


def patches(source, target, skin=None):
    # Find the common field of view and use only flat patches near confirmed matches.
    def features(rgb):
        gray = cv2.cvtColor(rgb, cv2.COLOR_RGB2GRAY)
        scale = min(1., 1440 / max(gray.shape))
        small = cv2.resize(gray, None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA)
        points, desc = cv2.ORB_create(3000).detectAndCompute(small, None)
        if len(points) < 20:
            raise ValueError("Insufficient features")
        return np.float32([p.pt for p in points]) / scale, desc

    a, da = features(source)
    b, db = features(target)
    matches = cv2.BFMatcher(cv2.NORM_HAMMING).knnMatch(da, db, k=2)
    good = [m for m, n in matches if m.distance < .72 * n.distance]
    if len(good) < 20:
        raise ValueError("Too few matching features")
    xy = a[[m.queryIdx for m in good]]
    uv = b[[m.trainIdx for m in good]]
    transform, mask = cv2.findHomography(xy, uv, cv2.RANSAC, 3.0)
    if transform is None or mask.sum() < max(16, len(good) * .5):
        raise ValueError("Unreliable alignment")
    anchors = xy[mask.ravel() != 0]
    if cv2.contourArea(cv2.convexHull(anchors)) < .06 * source.shape[0] * source.shape[1]:
        raise ValueError("Matches confined to a small region")
    spacing = max(8, min(source.shape[:2]) // 64)
    offsets = np.mgrid[-2:3, -2:3].reshape(2, -1).T * spacing
    points = np.unique((anchors[:, None] + offsets).reshape(-1, 2).round(), axis=0).astype(np.float32)
    projected = cv2.perspectiveTransform(points[None], transform)[0]

    def inside(rgb, pts):
        return ((pts >= 5) & (pts < np.array(rgb.shape[1::-1]) - 5)).all(axis=1)

    valid = inside(source, points) & inside(target, projected)
    x, y = points[valid].round().astype(int).T
    u, v = projected[valid].round().astype(int).T
    if skin is not None and skin.shape != source.shape[:2]:
        raise ValueError("Skin mask must match the upright source dimensions")

    def sample(rgb, x, y):
        dx, dy = np.mgrid[-4:5:2, -4:5:2].reshape(2, -1)
        colors = rgb[y[:, None] + dy, x[:, None] + dx]
        flat = (colors.std(axis=1).max(axis=1) < 4) & (colors.min(axis=(1, 2)) > 3) & (colors.max(axis=(1, 2)) < 252)
        return colors.mean(axis=1), flat

    s, fs = sample(source, x, y)
    t, ft = sample(target, u, v)
    keep = fs & ft
    if keep.sum() < 32:
        raise ValueError("Too few unclipped flat patches")
    marked = np.zeros(len(x), bool) if skin is None else skin[y, x] > 127
    return s[keep], t[keep], marked[keep]


def fit(train, sigma):
    weights = np.zeros(IDENTITY.shape[:-1])
    delta = np.zeros_like(IDENTITY)
    for src, tgt, _ in train:
        index = tuple(np.rint(src[:, ::-1].T * ((GRID - 1) / 255)).astype(int))
        # Give every pair equal total weight regardless of how many patches survived.
        np.add.at(weights, index, 1 / len(src))
        np.add.at(delta, index, (tgt - src) / len(src))
    counts = gaussian_filter(weights, sigma)
    correction = gaussian_filter(delta, (sigma, sigma, sigma, 0))
    table = IDENTITY + correction / (counts[..., None] + 1e-5 * len(train))
    return np.clip(np.rint(table), 0, 255).astype(np.uint8)


def score(pairs, table=None):
    errors, skin = [], []
    for src, tgt, marked in pairs:
        coords = src[:, ::-1].T * ((GRID - 1) / 255)
        rgb = src if table is None else np.stack([
            map_coordinates(plane, coords, order=1, mode="nearest", output=float)
            for plane in table.transpose(3, 0, 1, 2)
        ], axis=1)
        error = deltaE_ciede2000(rgb2lab(rgb / 255.), rgb2lab(tgt / 255.))
        errors.append(error.mean())
        if marked.any():
            skin.append(error[marked].mean())
    return dict(pairs=len(errors), meanDE00=float(np.mean(errors)),
                skinPairs=len(skin), skinDE00=float(np.mean(skin)) if skin else None)


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("manifest", type=Path)
    cli.add_argument("out", type=Path)
    args = cli.parse_args()
    entries = json.loads(args.manifest.read_text())
    for entry in entries:
        for key in ("source", "target", "skin"):
            if entry.get(key):
                entry[key] = args.manifest.parent / entry[key]
    groups = split(entries)
    cv2.setRNGSeed(42)
    rejected = {}
    pairs = {}
    for part, rows in groups.items():
        pairs[part] = []
        for row in rows:
            mask = read(row["skin"])[:, :, 0] if row.get("skin") else None
            source, target = read(row["source"]), read(row["target"])
            try:
                pairs[part].append(patches(source, target, mask))
            except ValueError as error:
                rejected[str(row["source"])] = str(error)
        if not pairs[part]:
            raise ValueError(f"No usable {part} pairs. Rejected: {rejected}")
    candidates = [fit(pairs["train"], sigma) for sigma in (1., 2., 4.)]
    validation = [score(pairs["validation"], lut)["meanDE00"] for lut in candidates]
    best = int(np.argmin(validation))
    report = dict(rejected=rejected, validationDE00=validation, sigma=[1, 2, 4][best],
                  original=score(pairs["test"]), smooth=score(pairs["test"], candidates[best]))
    with args.out.open("xb") as output:
        output.write(candidates[best].tobytes())
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
