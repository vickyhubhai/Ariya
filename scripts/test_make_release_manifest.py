"""Checks the release manifest reads every published name and refuses the ones it cannot verify."""

from __future__ import annotations

import contextlib
import hashlib
import importlib.util
import io
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("make-release-manifest.py")
spec = importlib.util.spec_from_file_location("make_release_manifest", SCRIPT)
manifest = importlib.util.module_from_spec(spec)
spec.loader.exec_module(manifest)


class DescribeTest(unittest.TestCase):
    def test_android_mobile_name_is_unchanged(self):
        row = manifest.describe("Ariya-Eclipse-v1.3.0-Android-GMS-Universal.apk")
        self.assertEqual(
            (row["platform"], row["device"], row["variant"], row["architecture"], row["format"]),
            ("Android", "mobile", "GMS", "Universal", "apk"),
        )

    def test_android_tv_and_bundle_names(self):
        tv = manifest.describe("Ariya-Eclipse-v1.3.0-Android-TV-FOSS.apk")
        self.assertEqual((tv["device"], tv["variant"], tv["architecture"]), ("tv", "FOSS", "not separated (one TV build per variant)"))
        bundle = manifest.describe("Ariya-Eclipse-v1.3.0-Android-GMS.aab")
        self.assertEqual(bundle["architecture"], "universal (Android App Bundle)")

    def test_desktop_names_for_all_three_platforms(self):
        windows = manifest.describe("Ariya-Eclipse-v1.3.0-Windows-x64-Setup.exe")
        self.assertEqual((windows["platform"], windows["variant"], windows["format"]), ("Windows", "installer", "Setup.exe"))
        mac = manifest.describe("Ariya-Eclipse-v1.3.0-macOS-arm64.dmg")
        self.assertEqual((mac["platform"], mac["architecture"]), ("macOS", "arm64"))
        linux = manifest.describe("Ariya-Eclipse-v1.3.0-Linux-x64.tar.gz")
        self.assertEqual((linux["platform"], linux["format"]), ("Linux", "tar.gz"))

    def test_wrong_architecture_or_format_is_refused(self):
        with self.assertRaises(ValueError):
            manifest.describe("Ariya-Eclipse-v1.3.0-Windows-arm64-Setup.exe")
        with self.assertRaises(ValueError):
            manifest.describe("Ariya-Eclipse-v1.3.0-Linux-x64.msi")
        with self.assertRaises(ValueError):
            manifest.describe("Ariya-Eclipse-v1.3.0-Windows-x64.exe")


class ManifestTest(unittest.TestCase):
    def run_manifest(self, folder: Path, version: str = "1.3.0") -> tuple[int, str]:
        output = io.StringIO()
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
            code = manifest.main(["--dir", str(folder), "--version", version])
        return code, output.getvalue()

    def test_writes_checksums_for_the_bytes_it_hashed(self):
        with tempfile.TemporaryDirectory() as temp:
            folder = Path(temp)
            payload = b"not really an installer"
            (folder / "Ariya-Eclipse-v1.3.0-Windows-x64-Setup.exe").write_bytes(payload)
            code, output = self.run_manifest(folder)
            self.assertEqual(code, 0, output)
            expected = hashlib.sha256(payload).hexdigest()
            self.assertEqual(
                (folder / "SHA256SUMS.txt").read_text(encoding="utf-8"),
                f"{expected}  Ariya-Eclipse-v1.3.0-Windows-x64-Setup.exe\n",
            )
            text = (folder / "Ariya-Eclipse-v1.3.0-release-manifest.txt").read_text(encoding="utf-8")
            self.assertIn("platform=Windows  build=desktop", text)
            self.assertIn(f"sha256={expected}", text)
            self.assertIn("Signatures and notarisation are not checked", text)

    def test_an_old_version_cannot_be_staged_into_this_release(self):
        with tempfile.TemporaryDirectory() as temp:
            folder = Path(temp)
            (folder / "Ariya-Eclipse-v1.2.0-Linux-x64.deb").write_bytes(b"old")
            code, output = self.run_manifest(folder)
            self.assertEqual(code, 1)
            self.assertIn("announces v1.2.0", output)
            self.assertFalse((folder / "SHA256SUMS.txt").exists())


if __name__ == "__main__":
    unittest.main()
