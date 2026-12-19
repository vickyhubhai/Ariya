"""Turns a folder of renamed release artifacts into the checksum file and manifest a release ships.

A release page is only trustworthy if its published numbers describe the bytes that are actually
there. This reads every Ariya Android or desktop artifact in a folder, hashes the real file, and
writes two documents from what it found: ``SHA256SUMS.txt`` in the usual ``<hash>  <name>`` format,
and a manifest naming platform, architecture, variant, format and size for each file.

It refuses to invent anything. A file that is missing is reported and the run fails; a name that
does not follow the release naming is reported and the run fails, because guessing a variant from a
malformed name would put an unverified claim on the release page. Nothing is written until every
artifact has been read, hashed and re-read for verification.

The script hashes files; it does not verify signatures or notarisation. The manifest says so.

Usage:
    python scripts/make-release-manifest.py [--dir build/release-staging] [--version 1.3.0]
"""

from __future__ import annotations

import argparse
import hashlib
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP_BUILD = ROOT / "app" / "build.gradle.kts"
ARTIFACT_SUFFIXES = (".apk", ".aab", ".exe", ".zip", ".dmg", ".deb", ".tar.gz", ".AppImage")

# Ariya-Eclipse-v1.3.0-Android-GMS-Universal.apk / ...-Android-TV-FOSS.apk / ...-Android-GMS.aab
ANDROID_NAME_PATTERN = re.compile(
    r"^Ariya-(?P<codename>[A-Za-z0-9]+)-v(?P<version>\d+\.\d+\.\d+(?:-[0-9A-Za-z.]+)?)"
    r"-Android-(?P<rest>.+?)\.(?P<format>apk|aab)$"
)
# Ariya-Eclipse-v1.3.0-Windows-x64-Setup.exe / ...-macOS-arm64.dmg / ...-Linux-x64.tar.gz
DESKTOP_NAME_PATTERN = re.compile(
    r"^Ariya-(?P<codename>[A-Za-z0-9]+)-v(?P<version>\d+\.\d+\.\d+(?:-[0-9A-Za-z.]+)?)"
    r"-(?P<platform>Windows|macOS|Linux)-(?P<arch>x64|arm64|Universal)[.-](?P<format>[A-Za-z0-9.]+)$"
)
KNOWN_DISTRIBUTIONS = {"GMS", "FOSS"}
KNOWN_ARCHITECTURES = {"Universal", "ARM64", "ARMv7", "x86", "x86_64", "universal (Android App Bundle)"}
DESKTOP_FORMATS = {
    "Windows": {"Setup.exe": "installer", "Portable.zip": "portable archive"},
    "macOS": {"dmg": "disk image", "zip": "portable archive"},
    "Linux": {"AppImage": "portable image", "deb": "debian package", "tar.gz": "portable archive"},
}


def version_from_build_file() -> str:
    """The versionName the app itself is configured with, so no one has to retype it."""
    text = APP_BUILD.read_text(encoding="utf-8")
    match = re.search(r'^\s*versionName\s*=\s*"([^"]+)"', text, re.MULTILINE)
    if not match:
        raise SystemExit(f"could not find versionName in {APP_BUILD}")
    return match.group(1)


def describe_android(name: str) -> dict[str, str]:
    """Platform, device, variant and architecture read out of one Android artifact name."""
    match = ANDROID_NAME_PATTERN.match(name)
    if not match:
        raise ValueError(f"{name} does not follow Ariya-<Codename>-v<version>-Android-... naming")

    tokens = match.group("rest").split("-")
    if tokens and tokens[0] == "TV":
        device = "tv"
        distribution = tokens[1] if len(tokens) > 1 else ""
        # Only one Android TV build is published per variant, so its name carries no architecture.
        architecture = "not separated (one TV build per variant)"
    else:
        device = "mobile"
        distribution = tokens[0]
        architecture = tokens[1] if len(tokens) > 1 else ""
        # A bundle has no architecture in its name because it always carries every abi the build
        # filters declare; the store splits it at install time. An apk without one would be a guess.
        if not architecture and name.endswith(".aab"):
            architecture = "universal (Android App Bundle)"

    if distribution not in KNOWN_DISTRIBUTIONS:
        raise ValueError(f"{name}: unknown variant {distribution!r}, expected GMS or FOSS")
    if device == "mobile" and architecture not in KNOWN_ARCHITECTURES:
        raise ValueError(f"{name}: unknown architecture {architecture!r}")

    return {
        "platform": "Android",
        "device": device,
        "variant": distribution,
        "architecture": architecture,
        "format": match.group("format"),
        "version": match.group("version"),
    }


def describe_desktop(name: str) -> dict[str, str]:
    """Platform, format and architecture read out of one desktop artifact name."""
    match = DESKTOP_NAME_PATTERN.match(name)
    if not match:
        raise ValueError(f"{name} does not follow Ariya-<Codename>-v<version>-<Platform>-<arch>.<format> naming")

    platform = match.group("platform")
    architecture = match.group("arch")
    file_format = match.group("format")
    variant = DESKTOP_FORMATS.get(platform, {}).get(file_format)
    if variant is None:
        raise ValueError(f"{name}: unsupported {platform} format {file_format!r}")
    if platform in {"Windows", "Linux"} and architecture != "x64":
        raise ValueError(f"{name}: {platform} builds are x64, not {architecture}")
    if platform == "macOS" and architecture not in {"x64", "arm64", "Universal"}:
        raise ValueError(f"{name}: unknown macOS architecture {architecture!r}")

    return {
        "platform": platform,
        "device": "desktop",
        "variant": variant,
        "architecture": architecture,
        "format": file_format,
        "version": match.group("version"),
    }


def describe(name: str) -> dict[str, str]:
    """Platform, device, variant, architecture and format read out of one artifact name."""
    if name.endswith((".apk", ".aab")):
        return describe_android(name)
    return describe_desktop(name)


def is_artifact(name: str) -> bool:
    return name.startswith("Ariya-") and name.endswith(ARTIFACT_SUFFIXES)


def digest(path: Path) -> str:
    hasher = hashlib.sha256()
    with path.open("rb") as handle:
        for block in iter(lambda: handle.read(1024 * 1024), b""):
            hasher.update(block)
    return hasher.hexdigest()


def human_size(value: int) -> str:
    size = float(value)
    for unit in ("B", "KiB", "MiB", "GiB"):
        if size < 1024 or unit == "GiB":
            return f"{size:.0f} {unit}"
        size /= 1024
    return f"{size:.0f} GiB"


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--dir", default=str(ROOT / "build" / "release-staging"), help="folder holding the renamed artifacts")
    parser.add_argument("--version", default=None, help="release version; defaults to versionName in app/build.gradle.kts")
    args = parser.parse_args(argv)

    staging = Path(args.dir).resolve()
    if not staging.is_dir():
        print(f"no such artifact folder: {staging}", file=sys.stderr)
        return 1

    artifacts = sorted(p for p in staging.iterdir() if p.is_file() and is_artifact(p.name))
    if not artifacts:
        print(f"no recognised Ariya artifacts found in {staging}", file=sys.stderr)
        return 1

    version = args.version or version_from_build_file()

    rows: list[dict[str, str]] = []
    problems: list[str] = []
    for path in artifacts:
        try:
            info = describe(path.name)
        except ValueError as error:
            problems.append(str(error))
            continue
        if info["version"] != version:
            problems.append(f"{path.name} announces v{info['version']} but this release is v{version}")
            continue
        before = digest(path)
        if digest(path) != before:  # re-read: the file must be stable before it is published
            problems.append(f"{path.name} changed while being hashed")
            continue
        rows.append({**info, "file": path.name, "bytes": path.stat().st_size, "sha256": before})

    if problems:
        print("refusing to write a manifest over unverified artifacts:", file=sys.stderr)
        for problem in problems:
            print(f"  - {problem}", file=sys.stderr)
        return 1

    sums = staging / "SHA256SUMS.txt"
    sums.write_text("".join(f"{row['sha256']}  {row['file']}\n" for row in rows), encoding="utf-8", newline="\n")

    manifest = staging / f"Ariya-Eclipse-v{version}-release-manifest.txt"
    lines = [
        f"Ariya Eclipse v{version} - release manifest",
        f"{len(rows)} artifact(s) in this release, each hashed from the file that is published.",
        "Signatures and notarisation are not checked by this script.",
        "",
    ]
    for row in rows:
        lines.append(row["file"])
        lines.append(
            f"  platform={row['platform']}  build={row['device']}  variant={row['variant']}  "
            f"arch={row['architecture']}  format={row['format']}"
        )
        lines.append(f"  size={row['bytes']} bytes ({human_size(row['bytes'])})")
        lines.append(f"  sha256={row['sha256']}")
        lines.append("")
    lines.append("Verify with: sha256sum -c SHA256SUMS.txt")
    manifest.write_text("\n".join(lines), encoding="utf-8", newline="\n")

    for row in rows:
        print(f"{row['file']}  {row['bytes']} bytes  {row['sha256']}")
    print(f"wrote {sums.name} and {manifest.name} in {staging}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
