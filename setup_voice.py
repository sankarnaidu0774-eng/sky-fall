"""Download the small official Vosk English model for local/offline speech input."""

from __future__ import annotations

import sys
import urllib.request
import zipfile
from pathlib import Path, PurePosixPath

ROOT = Path(__file__).resolve().parent
MODELS = ROOT / "models"
MODEL_NAME = "vosk-model-small-en-us-0.15"
MODEL_DIR = MODELS / MODEL_NAME
MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
ARCHIVE = MODELS / (MODEL_NAME + ".zip")


def main() -> int:
    MODELS.mkdir(parents=True, exist_ok=True)
    if (MODEL_DIR / "am").is_dir() and (MODEL_DIR / "conf").is_dir():
        print(f"Offline speech model is already installed: {MODEL_DIR}")
        return 0

    print("Downloading Vosk's small English speech model (about 40 MB) from the official model site…")
    try:
        request = urllib.request.Request(MODEL_URL, headers={"User-Agent": "Jarvis-Offline-Voice-Setup/1.0"})
        with urllib.request.urlopen(request, timeout=120) as response, ARCHIVE.open("wb") as out:
            total = int(response.headers.get("Content-Length", "0"))
            received = 0
            while True:
                chunk = response.read(1024 * 1024)
                if not chunk:
                    break
                received += len(chunk)
                if received > 200 * 1024 * 1024:
                    raise RuntimeError("Downloaded archive exceeded the expected size limit.")
                out.write(chunk)
                if total:
                    print(f"\rDownloaded {received / total * 100:.0f}%", end="", flush=True)
        print("\nExtracting model…")
        root = MODELS.resolve()
        with zipfile.ZipFile(ARCHIVE) as archive:
            expanded = 0
            for info in archive.infolist():
                member = PurePosixPath(info.filename)
                if member.is_absolute() or ".." in member.parts:
                    raise RuntimeError("The model archive contains an unsafe path; refusing to extract it.")
                if not member.parts or member.parts[0] != MODEL_NAME:
                    raise RuntimeError("The model archive had an unexpected folder layout.")
                expanded += info.file_size
                if expanded > 500 * 1024 * 1024:
                    raise RuntimeError("The extracted model exceeded the expected size limit.")
                destination = MODELS.joinpath(*member.parts)
                if not destination.resolve().is_relative_to(root):
                    raise RuntimeError("The model archive contains an unsafe path; refusing to extract it.")
                if info.is_dir():
                    destination.mkdir(parents=True, exist_ok=True)
                else:
                    destination.parent.mkdir(parents=True, exist_ok=True)
                    with archive.open(info) as source, destination.open("wb") as target:
                        while chunk := source.read(1024 * 1024):
                            target.write(chunk)
        if not (MODEL_DIR / "am").is_dir() or not (MODEL_DIR / "conf").is_dir():
            raise RuntimeError("The model download extracted but required model folders were missing.")
        print(f"Offline speech model installed to: {MODEL_DIR}")
        return 0
    except Exception as exc:
        print(f"Voice model setup failed: {exc}", file=sys.stderr)
        return 1
    finally:
        ARCHIVE.unlink(missing_ok=True)


if __name__ == "__main__":
    raise SystemExit(main())
