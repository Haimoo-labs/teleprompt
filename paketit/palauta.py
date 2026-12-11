"""Reassemble an original prototype package from its parts and the shared model."""

import argparse
import hashlib
from pathlib import Path
import shutil
import tempfile
import urllib.request
import zlib

MODEL_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin"
MODEL_HASH = "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb"
PACKAGES = {
    "android": (
        "Kameraprompti-Android-0.6.apk",
        "1050f5a7dbf3d95f65adb37cc5bf2a4a4fc09172b82b5dd51753ee945b34c7b8",
    ),
    "windows": (
        "Kameraprompti-Windows-x64.zip",
        "ace85032b132fd470e991e0aa9ea41ec025f3085bf7a78bfa1a724002d479e3d",
    ),
}
PARTS = Path(__file__).resolve().parent / "osat"


def checksum(path):
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def restore(platform, model, output):
    filename, expected = PACKAGES[platform]
    with tempfile.TemporaryDirectory(dir=output) as temp:
        target = Path(temp) / filename
        with target.open("wb") as stream:
            with (PARTS / f"{platform}-alku.dat").open("rb") as prefix:
                shutil.copyfileobj(prefix, stream)
            with model.open("rb") as source:
                if platform == "windows":
                    compressor = zlib.compressobj(2, zlib.DEFLATED, -15)
                    for chunk in iter(lambda: source.read(1024 * 1024), b""):
                        stream.write(compressor.compress(chunk))
                    stream.write(compressor.flush())
                else:
                    shutil.copyfileobj(source, stream)
            with (PARTS / f"{platform}-loppu.dat").open("rb") as suffix:
                shutil.copyfileobj(suffix, stream)
        if checksum(target) != expected:
            raise SystemExit(f"Tarkistussumma ei täsmää: {filename}.")
        target.replace(output / filename)
        print(output / filename)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("platform", choices=[*PACKAGES, "all"])
    parser.add_argument("--model", type=Path, help="Paikallinen ggml-small-q5_1.bin")
    parser.add_argument("--output", type=Path, default=Path.cwd())
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    platforms = PACKAGES if args.platform == "all" else [args.platform]
    with tempfile.TemporaryDirectory() as temp:
        model = args.model
        if model is None:
            model = Path(temp) / "ggml-small-q5_1.bin"
            with urllib.request.urlopen(MODEL_URL, timeout=60) as response:
                with model.open("wb") as target:
                    shutil.copyfileobj(response, target)
        if checksum(model) != MODEL_HASH:
            raise SystemExit("Puhemallin tarkistussumma ei täsmää.")
        for platform in platforms:
            restore(platform, model, args.output)


if __name__ == "__main__":
    main()
