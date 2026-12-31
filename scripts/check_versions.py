#!/usr/bin/env python3
"""Report Java, Tomcat, and Doxygen updates not covered by Renovate."""

import argparse
import datetime as dt
import json
import os
import re
import sys
import time
import urllib.request
from pathlib import Path

URLS = {
    "eclipse-temurin": "https://endoflife.date/api/eclipse-temurin.json",
    "tomcat": "https://endoflife.date/api/tomcat.json",
    "doxygen": "https://api.github.com/repos/doxygen/doxygen/releases/latest",
}


class CheckError(Exception):
    pass


def download(request: urllib.request.Request, tries: int = 3) -> bytes:
    for attempt in range(1, tries + 1):
        try:
            with urllib.request.urlopen(request, timeout=20) as response:
                return response.read()
        except OSError:
            if attempt == tries:
                raise
            time.sleep(5 * attempt)
    raise AssertionError("unreachable")


def fetch(name: str, data_dir: Path | None) -> object:
    try:
        if data_dir is not None:
            raw = (data_dir / f"{name}.json").read_bytes()
        else:
            headers = {"Accept": "application/vnd.github+json"}
            if name == "doxygen" and os.environ.get("GH_TOKEN"):
                headers["Authorization"] = f"Bearer {os.environ['GH_TOKEN']}"
            request = urllib.request.Request(URLS[name], headers=headers)
            raw = download(request)
        return json.loads(raw)
    except Exception as exc:
        raise CheckError(f"{name}.json を取得または読み込みできません: {exc}") from exc


def numeric_version(value: object, label: str) -> tuple[int, ...]:
    if not isinstance(value, str) or not re.fullmatch(r"\d+(?:\.\d+)+", value):
        raise CheckError(f"{label} の版が不正です: {value!r}")
    return tuple(int(part) for part in value.split("."))


def cycle(value: object, label: str) -> tuple[int, ...]:
    if not isinstance(value, str) or not re.fullmatch(r"\d+(?:\.\d+)?", value):
        raise CheckError(f"{label} の系列が不正です: {value!r}")
    return tuple(int(part) for part in value.split("."))


def read_current(root: Path) -> dict[str, tuple[int, ...]]:
    try:
        mvn = (root / "scripts/mvn.sh").read_text()
        pom = (root / "pom.xml").read_text()
        docker = (root / "Dockerfile").read_text()
        docs = (root / ".github/workflows/api-docs.yml").read_text()
    except OSError as exc:
        raise CheckError(f"版のファイルを読めません: {exc}") from exc
    java_values = [
        re.search(r"^jdk=(\d+)$", mvn, re.MULTILINE),
        re.search(r"<release>(\d+)</release>", pom),
        re.search(r"^FROM maven:3-eclipse-temurin-(\d+)@", docker, re.MULTILINE),
        re.search(r"^FROM eclipse-temurin:(\d+)-jre-alpine@", docker, re.MULTILINE),
    ]
    if any(match is None for match in java_values):
        raise CheckError("Java の版を必要な 4 ファイルから読めません")
    java = tuple(int(match.group(1)) for match in java_values if match is not None)
    if len(set(java)) != 1:
        raise CheckError("Java の版が scripts/mvn.sh、pom.xml、Dockerfile で一致しません")
    tomcat_match = re.search(r"<artifactId>webapp-runner</artifactId>\s*<version>([^<]+)</version>", pom)
    docs_match = re.search(r"^\s+DOXYGEN_VERSION:\s*([0-9]+(?:\.[0-9]+)+)\s*$", docs, re.MULTILINE)
    if not tomcat_match or not docs_match:
        raise CheckError("Tomcat または Doxygen の現在の版を読めません")
    return {"java": (java[0],), "tomcat": numeric_version(tomcat_match.group(1), "Tomcat")[:2],
            "doxygen": numeric_version(docs_match.group(1), "Doxygen")}


def eol_soon(entry: dict, today: dt.date, label: str) -> bool:
    value = entry.get("eol")
    if value is False or value is None:
        return False
    if value is True:
        return True
    if not isinstance(value, str):
        raise CheckError(f"{label} の eol が不正です")
    try:
        return (dt.date.fromisoformat(value) - today).days <= 365
    except ValueError as exc:
        raise CheckError(f"{label} の eol 日付が不正です: {value}") from exc


def run(root: Path, today: dt.date, data_dir: Path | None) -> str:
    current = read_current(root)
    java_data, tomcat_data = fetch("eclipse-temurin", data_dir), fetch("tomcat", data_dir)
    release = fetch("doxygen", data_dir)
    if not isinstance(java_data, list) or not all(isinstance(item, dict) for item in java_data):
        raise CheckError("eclipse-temurin.json の形式が正しくありません")
    if not isinstance(tomcat_data, list) or not all(isinstance(item, dict) for item in tomcat_data):
        raise CheckError("tomcat.json の形式が正しくありません")
    if not isinstance(release, dict):
        raise CheckError("doxygen.json の形式が正しくありません")
    java_entry = next((item for item in java_data if cycle(item.get("cycle"), "Java") == current["java"]), None)
    tomcat_entry = next((item for item in tomcat_data if cycle(item.get("cycle"), "Tomcat") == current["tomcat"]), None)
    if java_entry is None:
        raise CheckError(f"Java {current['java'][0]} 系列が一覧にありません")
    if tomcat_entry is None:
        raise CheckError(f"Tomcat {'.'.join(map(str, current['tomcat']))} 系列が一覧にありません")
    lines = []
    newer_lts = []
    for item in java_data:
        series = cycle(item.get("cycle"), "Java")
        if series <= current["java"] or item.get("lts") is not True:
            continue
        date = item.get("releaseDate")
        try:
            released = dt.date.fromisoformat(date) if isinstance(date, str) else None
        except ValueError as exc:
            raise CheckError(f"Java {series[0]} の releaseDate が不正です: {date}") from exc
        if released is None:
            raise CheckError(f"Java {series[0]} の releaseDate が不正です: {date!r}")
        if released <= today:
            newer_lts.append(series)
    if newer_lts:
        version = max(newer_lts)[0]
        lines.append(f"- Java: 現在の `{current['java'][0]}` より新しい LTS 系列 `{version}` を確認（scripts/mvn.sh, pom.xml, Dockerfile, README.md, CLAUDE.md）。")
    for label, entry, series in (("Java", java_entry, current["java"]), ("Tomcat", tomcat_entry, current["tomcat"])):
        if eol_soon(entry, today, label):
            value = entry.get("eol")
            ended = value is True or (isinstance(value, str) and dt.date.fromisoformat(value) < today)
            when = "サポート終了済み" if ended else f"サポート終了日 `{value}`"
            lines.append(f"- {label} `{'.'.join(map(str, series))}`: {when}。")
    tag = release.get("tag_name")
    match = re.fullmatch(r"Release_([0-9]+(?:_[0-9]+)+)", tag) if isinstance(tag, str) else None
    if not match:
        raise CheckError("Doxygen の tag_name が不正です")
    latest_text = match.group(1).replace("_", ".")
    latest = numeric_version(latest_text, "Doxygen latest")
    published = release.get("published_at")
    try:
        published_date = dt.datetime.fromisoformat(published.replace("Z", "+00:00")).date() if isinstance(published, str) else None
    except ValueError as exc:
        raise CheckError(f"Doxygen の published_at が不正です: {published}") from exc
    if published_date is None:
        raise CheckError(f"Doxygen の published_at が不正です: {published!r}")
    if latest > current["doxygen"] and (today - published_date).days >= 7:
        filename = f"doxygen-{latest_text}.linux.bin.tar.gz"
        assets = release.get("assets")
        if not isinstance(assets, list):
            raise CheckError("Doxygen の assets が不正です")
        asset = next((item for item in assets if isinstance(item, dict) and item.get("name") == filename), None)
        digest = asset.get("digest") if asset else None
        if not isinstance(digest, str) or not re.fullmatch(r"sha256:[0-9a-fA-F]{64}", digest):
            raise CheckError(f"Doxygen {filename} の SHA256 digest がありません")
        sha = digest.removeprefix("sha256:")
        lines.append(f"- Doxygen: `{'.'.join(map(str, current['doxygen']))}` から `{latest_text}` に更新（SHA256 `{sha}`、.github/workflows/api-docs.yml の DOXYGEN_VERSION、DOXYGEN_SHA256、Release_ URL）。")
    return "" if not lines else "## 版の更新確認\n\n" + "\n".join(lines) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--today", type=dt.date.fromisoformat)
    parser.add_argument("--data-dir", type=Path)
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[1])
    args = parser.parse_args()
    try:
        body = run(args.root, args.today or dt.datetime.now(dt.timezone.utc).date(), args.data_dir)
    except (CheckError, OSError, ValueError) as exc:
        print(f"check_versions: {exc}", file=sys.stderr)
        return 1
    if body:
        sys.stdout.write(body)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
