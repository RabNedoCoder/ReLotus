#!/usr/bin/env python3
"""Fetch the latest standalone universal TikTok APK (com.zhiliaoapp.musically) for Re:lotus CI."""

from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import urllib.request
import zipfile
from pathlib import Path

PACKAGE = "com.zhiliaoapp.musically"
APKPURE_URLS = [
    f"https://d.apkpure.com/b/APK/{PACKAGE}?version=latest",
    f"https://d.apkpure.net/b/APK/{PACKAGE}?version=latest",
]
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
VERSION_RE = re.compile(r"(\d+\.\d+\.\d+(?:\.\d+)?)")


def is_valid_standalone_apk(path: Path) -> bool:
    if not path.exists() or path.stat().st_size < 10_000_000:
        return False
    try:
        with zipfile.ZipFile(path, "r") as zf:
            names = set(zf.namelist())
            return "AndroidManifest.xml" in names and "classes.dex" in names
    except zipfile.BadZipFile:
        return False


def probe_latest() -> tuple[str, str]:
    last_err = None
    for url in APKPURE_URLS:
        try:
            req = urllib.request.Request(url, method="HEAD", headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=20) as resp:
                cd = resp.headers.get("Content-Disposition", "")
                final_url = resp.geturl() or url
                m = VERSION_RE.search(cd) or VERSION_RE.search(final_url)
                version = m.group(1) if m else "latest"
                return version, url
        except Exception as err:
            last_err = err
    raise RuntimeError(f"Failed to probe latest TikTok APK from APKPure: {last_err}")


def fetch_apkeditor(tools_dir: Path) -> Path:
    jar = tools_dir / "APKEditor.jar"
    if jar.exists() and jar.stat().st_size > 1_000_000:
        return jar
    tools_dir.mkdir(parents=True, exist_ok=True)
    req = urllib.request.Request(
        "https://api.github.com/repos/REAndroid/APKEditor/releases/latest",
        headers={"User-Agent": UA, "Accept": "application/vnd.github+json"},
    )
    with urllib.request.urlopen(req, timeout=20) as resp:
        rel = json.loads(resp.read().decode("utf-8"))
    asset_url = None
    for asset in rel.get("assets", []):
        if asset.get("name", "").endswith(".jar"):
            asset_url = asset["browser_download_url"]
            break
    if not asset_url:
        raise RuntimeError("APKEditor JAR asset not found in latest release")
    part = jar.with_suffix(".jar.part")
    subprocess.check_call(["curl", "-fLsS", "--retry", "3", "-A", UA, "-o", str(part), asset_url])
    part.replace(jar)
    return jar


def download_apk(out_path: Path, url: str | None, tools_dir: Path) -> None:
    if is_valid_standalone_apk(out_path):
        print(f"Using cached standalone APK: {out_path} ({out_path.stat().st_size // 1048576} MB)")
        return

    out_path.parent.mkdir(parents=True, exist_ok=True)
    candidates = [url] if url else list(APKPURE_URLS)
    raw_path = out_path.with_suffix(".download")

    downloaded = False
    for candidate in candidates:
        print(f"Downloading TikTok APK from {candidate} ...")
        res = subprocess.run(
            ["curl", "-fLsS", "--retry", "3", "--retry-delay", "3", "-A", UA, "-o", str(raw_path), candidate]
        )
        if res.returncode == 0 and raw_path.exists() and raw_path.stat().st_size > 10_000_000:
            downloaded = True
            break
        raw_path.unlink(missing_ok=True)

    if not downloaded:
        raise RuntimeError("Could not download TikTok APK from any source")

    if is_valid_standalone_apk(raw_path):
        raw_path.replace(out_path)
        print(f"Verified standalone APK: {out_path} ({out_path.stat().st_size // 1048576} MB)")
        return

    # If the source returned a split bundle (.xapk / .apkm), merge it with APKEditor
    print("Downloaded file is a split bundle; merging into standalone APK with APKEditor...")
    jar = fetch_apkeditor(tools_dir)
    merged = out_path.with_suffix(".merged.apk")
    subprocess.check_call(["java", "-Xmx2g", "-jar", str(jar), "m", "-i", str(raw_path), "-o", str(merged)])
    raw_path.unlink(missing_ok=True)
    if not is_valid_standalone_apk(merged):
        merged.unlink(missing_ok=True)
        raise RuntimeError("Merged APK failed validation")
    merged.replace(out_path)
    print(f"Merged standalone APK ready: {out_path} ({out_path.stat().st_size // 1048576} MB)")


def main() -> None:
    parser = argparse.ArgumentParser(description="Probe or download latest universal TikTok APK")
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_probe = sub.add_parser("probe")
    p_probe.add_argument("--url", default="")
    p_probe.add_argument("--github-output", default=os.environ.get("GITHUB_OUTPUT", ""))

    p_dl = sub.add_parser("download")
    p_dl.add_argument("out", type=Path)
    p_dl.add_argument("--url", default="")
    p_dl.add_argument("--tools", type=Path, default=Path("tools"))

    args = parser.parse_args()
    if args.cmd == "probe":
        if args.url:
            m = VERSION_RE.search(args.url)
            version = m.group(1) if m else "custom"
            url = args.url
        else:
            version, url = probe_latest()
        print(f"tiktok_version={version}")
        print(f"tiktok_url={url}")
        if args.github_output:
            with open(args.github_output, "a", encoding="utf-8") as fh:
                fh.write(f"tiktok_version={version}\n")
                fh.write(f"tiktok_url={url}\n")
    elif args.cmd == "download":
        download_apk(args.out, args.url or None, args.tools)


if __name__ == "__main__":
    main()
