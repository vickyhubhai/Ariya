"""Checks every branded image the project ships against the one file it is derived from.

`scripts/make-brand-assets.ps1` writes these; this reads them back and answers the two questions a
file listing cannot: is each asset the size its platform requires, and is the mark inside it still
the same shape rather than a stretched or cropped one? The logo's opaque pixels fill a box of a
particular aspect ratio, and every faithful variant keeps that ratio whatever canvas it sits on, so
comparing the boxes catches a distortion without needing the original's pixels to survive rescaling.

WebP is read as well as PNG, which is how the Android launcher layers - the one set of assets the
generator cannot write - are checked against the same rule.

Usage: python scripts/verify-brand-assets.py
"""

from __future__ import annotations

import sys
from io import BytesIO
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SOURCE = "assets/ariya_logo.png"

# name -> (path, width, height, whether the mark may sit on an opaque background)
EXPECTED: list[tuple[str, str, int | None, bool]] = [
    ("Windows icon frames", "desktop/packaging/icons/AppIcon.ico", None, False),
    ("macOS icon", "desktop/packaging/icons/AppIcon.icns", None, False),
    ("Linux/AppImage icon", "desktop/packaging/icons/AppIcon.png", 512, False),
    ("desktop window icon", "desktop/src/main/composeResources/drawable/logo.png", 256, False),
    ("shared UI logo", "ariya/src/commonMain/composeResources/drawable/ic_logo.png", 256, False),
    ("TV banner mark", "app/src/tv/res/drawable-xhdpi/tv_banner_logo.png", 264, False),
    ("Play Store icon", "app/src/main/ic_launcher-playstore.png", 512, True),
    ("in-app logo", "app/src/main/res/drawable-nodpi/ariya_logo.png", None, False),
]

# The adaptive launcher layers, at every density the app ships.
LAUNCHER_LAYERS = ["ic_launcher_foreground", "ic_launcher_round", "ic_launcher"]
LAUNCHER_DENSITIES = ["mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"]

# A variant may differ from the source's mark ratio by this much before it counts as distorted.
RATIO_TOLERANCE = 0.06


def mark_box(image: Image.Image) -> tuple[int, int, float]:
    """The opaque part of the mark, and its width/height ratio.

    A fully opaque image (the matted Play Store icon) has no alpha to go on, so its whole canvas is
    reported; the ratio check is skipped for those by the caller.
    """
    rgba = image.convert("RGBA")
    alpha = rgba.getchannel("A")
    box = alpha.getbbox()
    if box is None:
        raise AssertionError("the image is completely transparent")
    left, top, right, bottom = box
    return right - left, bottom - top, (right - left) / (bottom - top)


def check(name: str, relative: str, side: int | None, opaque: bool) -> list[str]:
    path = ROOT / relative
    failures: list[str] = []
    if not path.is_file():
        return [f"{name}: {relative} is missing"]

    with Image.open(path) as image:
        if side is not None and image.size != (side, side):
            failures.append(f"{name}: {relative} is {image.size[0]}x{image.size[1]}, expected {side}x{side}")
        elif image.size[0] != image.size[1]:
            failures.append(f"{name}: {relative} is not square ({image.size[0]}x{image.size[1]})")
        if not opaque and image.mode != "RGBA":
            failures.append(f"{name}: {relative} lost its transparency (mode {image.mode})")
        if opaque and image.getchannel("A").getextrema() != (255, 255):
            failures.append(f"{name}: {relative} should be opaque for the store listing")

        # The mark's own proportions, against the source's.
        if not opaque:
            _, _, ratio = mark_box(image)
            delta = abs(ratio - SOURCE_RATIO) / SOURCE_RATIO
            if delta > RATIO_TOLERANCE:
                failures.append(
                    f"{name}: {relative} marks a {ratio:.3f} aspect against the source's "
                    f"{SOURCE_RATIO:.3f} - stretched or cropped"
                )
    return failures


def check_icon_container(name: str, relative: str, magic: bytes, expect_png: bool) -> list[str]:
    """ICO and ICNS are containers, so PIL cannot open them; their bytes are read directly."""
    path = ROOT / relative
    if not path.is_file():
        return [f"{name}: {relative} is missing"]
    data = path.read_bytes()
    failures: list[str] = []
    if not data.startswith(magic):
        failures.append(f"{name}: {relative} does not start with {magic!r}")
        return failures
    if expect_png:
        # An ICO header is 6 bytes, then 16 per entry: the payload's length sits at entry+8 and its
        # offset at entry+12, both little-endian.
        count = int.from_bytes(data[4:6], "little")
        for index in range(count):
            entry = 6 + index * 16
            width = data[entry] or 256
            height = data[entry + 1] or 256
            length = int.from_bytes(data[entry + 8: entry + 12], "little")
            offset = int.from_bytes(data[entry + 12: entry + 16], "little")
            payload = data[offset:offset + 8]
            if payload != b"\x89PNG\r\n\x1a\n":
                failures.append(f"{name}: frame {index + 1}/{count} of {relative} is not a PNG")
                continue
            if length < 8 or offset + length > len(data):
                failures.append(f"{name}: {relative} frame {index + 1} declares a bad length {length}")
                continue
            with Image.open(BytesIO(data[offset:offset + length])) as frame:
                if frame.size != (width, height):
                    failures.append(
                        f"{name}: {relative} frame {index + 1} is addressed as {width}px but "
                        f"decodes to {frame.size[0]}x{frame.size[1]}"
                    )
        if count == 0:
            failures.append(f"{name}: {relative} has no frames")
    return failures


def check_icns(name: str, relative: str) -> list[str]:
    data = (ROOT / relative).read_bytes()
    if not data.startswith(b"icns"):
        return [f"{name}: {relative} is not an icns file"]
    total = int.from_bytes(data[4:8], "big")
    if total != len(data):
        return [f"{name}: {relative} declares {total} bytes but holds {len(data)}"]
    failures: list[str] = []
    cursor = 8
    chunks = 0
    while cursor + 8 <= len(data):
        tag = data[cursor:cursor + 4].decode("ascii", "replace")
        size = int.from_bytes(data[cursor + 4:cursor + 8], "big")
        if size < 8 or cursor + size > len(data):
            failures.append(f"{name}: {relative} chunk {tag} declares a bad length {size}")
            break
        if tag not in {"ic04", "ic05", "ic06", "ic07", "ic08", "ic09", "ic10", "ic11", "ic12", "ic13", "ic14"}:
            failures.append(f"{name}: {relative} holds an unexpected chunk {tag}")
        if data[cursor + 8:cursor + 16] != b"\x89PNG\r\n\x1a\n":
            failures.append(f"{name}: {relative} chunk {tag} is not a PNG")
        cursor += size
        chunks += 1
    if chunks == 0:
        failures.append(f"{name}: {relative} has no chunks")
    return failures


with Image.open(ROOT / SOURCE) as source:
    source_width, source_height = source.size
    _, _, SOURCE_RATIO = mark_box(source)
    if source.mode != "RGBA":
        print(f"source {SOURCE} is {source.mode}, not RGBA - it has lost its transparency")
        sys.exit(1)

failures: list[str] = []
for name, relative, side, opaque in EXPECTED:
    failures += check(name, relative, side, opaque)
failures += check_icon_container("Windows icon", "desktop/packaging/icons/AppIcon.ico", b"\x00\x00\x01\x00", True)
failures += check_icns("macOS icon", "desktop/packaging/icons/AppIcon.icns")

for density in LAUNCHER_DENSITIES:
    for layer in LAUNCHER_LAYERS:
        relative = f"app/src/main/res/mipmap-{density}/{layer}.webp"
        path = ROOT / relative
        if not path.is_file():
            failures.append(f"launcher {layer}: {relative} is missing")
            continue
        with Image.open(path) as image:
            if image.size[0] != image.size[1]:
                failures.append(f"launcher {layer}: {relative} is not square")
            if layer == "ic_launcher_foreground":
                _, _, ratio = mark_box(image)
                delta = abs(ratio - SOURCE_RATIO) / SOURCE_RATIO
                if delta > RATIO_TOLERANCE:
                    failures.append(
                        f"launcher {layer}: {relative} marks a {ratio:.3f} aspect against the "
                        f"source's {SOURCE_RATIO:.3f}"
                    )

print(f"source  {SOURCE}  {source_width}x{source_height} RGBA, mark aspect {SOURCE_RATIO:.3f}")
if failures:
    print("\n".join(failures))
    print(f"\n{len(failures)} problem(s)")
    sys.exit(1)
print("\nall branded assets present, correctly sized, and undistorted")
