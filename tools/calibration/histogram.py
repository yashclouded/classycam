"""Build unpaired histogram LUTs, then optionally score the Android renders."""
import argparse
import json
from pathlib import Path
from urllib.parse import unquote, urlsplit

import cv2
import numpy as np

DOCS = Path(__file__).resolve().parents[2] / "docs"
MODELS = {"five": "iPhone 5", "six": "iPhone 6", "amber": "Canon DIGITAL IXUS 70", "silver": "COOLPIX S210"}


def read(path):
    pixels = cv2.imread(str(path))
    if pixels is None:
        raise ValueError(f"Cannot read {path}")
    return pixels[:, :, ::-1]


def cdf(rgb):
    return np.array([np.bincount(c.ravel(), minlength=256).cumsum() / c.size
                     for c in rgb.transpose(2, 0, 1)])


def histogram_lut(source, target):
    # Independent quantile curves, laid out with red fastest like Preset.table.
    levels = np.linspace(0, 255, 33)
    curves = []
    for source_cdf, target_cdf in zip(source, target):
        counts, values = np.unique(target_cdf, return_index=True)
        quantiles = np.interp(levels, np.arange(256), source_cdf)
        curves.append(np.interp(quantiles, counts, values))
    table = np.stack(np.meshgrid(*curves[::-1], indexing="ij")[::-1], axis=-1)
    return np.rint(table).astype(np.uint8)


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("originals", type=Path, help="Files named as in the decoded Commons URLs")
    cli.add_argument("out", type=Path)
    cli.add_argument("--renders", type=Path, help="Directory pulled from the Android benchmark")
    args = cli.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    sources = json.loads((DOCS / "contact-sources.json").read_text())
    targets = json.loads((DOCS / "references.json").read_text())
    targets = [r for r in targets if not r.get("exclude")]
    authors = [r["author"].strip().casefold() for r in sources + targets]
    if len(set(authors)) != len(authors) or len(sources) != 3:
        raise ValueError("Check author splits before changing this small benchmark")

    def distribution(record):
        return cdf(read(args.originals / unquote(Path(urlsplit(record["file"]).path).name)))

    train = distribution(sources[0])
    result = {"F54": dict(zip(["fit", "reserved", "test"], [s["author"] for s in sources]))}
    for name, model in MODELS.items():
        fit, *held_out = [r for r in targets if r["exif"]["Model"] == model]
        table = histogram_lut(train, distribution(fit))
        table.tofile(args.out / (name + ".rgb"))
        result[name] = {"fit": fit["author"], "test": held_out[0]["author"] if held_out else None}
        if args.renders and held_out:
            test = distribution(held_out[0])
            distances = {}
            for variant in ("static", "adaptive", "histogram"):
                rendered = cdf(read(args.renders / f"{name}-{variant}.png"))
                # Average 1D earth mover distance in 8-bit values, with no pixel correspondence.
                distances[variant] = round(float(np.abs(test - rendered).sum(axis=1).mean()), 2)
            result[name]["meanRGBWasserstein"] = distances
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
