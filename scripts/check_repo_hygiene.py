#!/usr/bin/env python3
"""Fast, dependency-free checks for repository hygiene (not an Android build)."""

from __future__ import annotations

import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

PATTERNS = {
    "private-key PEM block": re.compile(r"-{5}BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY-{5}"),
    "GitHub token": re.compile(r"\b(?:gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})\b"),
    "Google OAuth client secret": re.compile(r"\bGOCSPX-[A-Za-z0-9_-]{20,}\b"),
    "Supabase secret API key": re.compile(r"\bsb_secret_[A-Za-z0-9_-]{20,}\b"),
    "AWS access key ID": re.compile(r"\bAKIA[0-9A-Z]{16}\b"),
    "Slack token": re.compile(r"\bxox[baprs]-[A-Za-z0-9-]{20,}\b"),
    "Stripe secret key": re.compile(r"\b(?:sk|rk)_(?:live|test)_[A-Za-z0-9]{20,}\b"),
    "Telegram bot token": re.compile(r"\b\d{8,10}:[A-Za-z0-9_-]{35}\b"),
    "inline Supabase service-role JWT": re.compile(
        r"""SUPABASE_SERVICE_ROLE_KEY\s*[:=]\s*['"]eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{10,}['"]"""
    ),
    "inline ImageKit private key": re.compile(
        r"""IMAGEKIT_PRIVATE_KEY\s*[:=]\s*['"][A-Za-z0-9+/=_-]{24,}['"]"""
    ),
}


def tracked_files() -> list[str]:
    result = subprocess.run(
        ["git", "ls-files", "-z"],
        cwd=ROOT,
        check=True,
        stdout=subprocess.PIPE,
    )
    return [item.decode("utf-8") for item in result.stdout.split(b"\0") if item]


def main() -> int:
    errors: list[str] = []
    paths = tracked_files()

    for path in paths:
        normalized = path.replace("\\", "/")
        name = Path(normalized).name
        if normalized.startswith(".platform/local-history/"):
            errors.append(f"IDE local history must not be tracked: {path}")
        if name == ".env" or (name.startswith(".env.") and name != ".env.example"):
            errors.append(f"Environment secret file must not be tracked: {path}")
        if Path(name).suffix.lower() in {".jks", ".keystore", ".p12", ".pfx"}:
            errors.append(f"Signing material must not be tracked: {path}")

        candidate = ROOT / path
        try:
            if candidate.stat().st_size > 2_000_000:
                continue
            content = candidate.read_text(encoding="utf-8")
        except (OSError, UnicodeDecodeError):
            continue

        for label, pattern in PATTERNS.items():
            if pattern.search(content):
                errors.append(f"Possible {label} found in tracked file: {path}")

    ignore_file = ROOT / ".gitignore"
    ignore_text = ignore_file.read_text(encoding="utf-8") if ignore_file.exists() else ""
    required_ignores = [
        ".platform/local-history/",
        ".env",
        "*.jks",
        "*.keystore",
        "key.properties",
    ]
    for entry in required_ignores:
        if entry not in ignore_text:
            errors.append(f".gitignore is missing required entry: {entry}")

    manifest_path = ROOT / "app" / "src" / "main" / "AndroidManifest.xml"
    try:
        manifest = ET.parse(manifest_path).getroot()
        application = manifest.find("application")
        if application is None or application.get(ANDROID_NS + "allowBackup") != "false":
            errors.append("AndroidManifest.xml must explicitly disable app-data backups.")
    except (OSError, ET.ParseError) as error:
        errors.append(f"Could not validate AndroidManifest.xml backup policy: {error}")

    canonical_migrations = ROOT / "supabase" / "migrations"
    migrations = sorted(canonical_migrations.glob("*.sql")) if canonical_migrations.is_dir() else []
    if not migrations:
        errors.append("Canonical migration directory is missing or contains no SQL migrations.")
    names = [migration.name for migration in migrations]
    if len(names) != len(set(names)):
        errors.append("Duplicate SQL migration filenames found in the canonical migration directory.")
    for migration in migrations:
        if migration.stat().st_size == 0:
            errors.append(f"Empty canonical SQL migration: {migration.relative_to(ROOT)}")

    for required in ("app/module.toml", "docs/project/PROJECT_CONTEXT.md", "supabase/migrations"):
        if not (ROOT / required).exists():
            errors.append(f"Required project path is missing: {required}")

    if errors:
        print("Repository hygiene: FAILED")
        for error in errors:
            print(f" - {error}")
        return 1

    print(
        "Repository hygiene: PASSED "
        f"({len(paths)} tracked files, {len(migrations)} canonical SQL migrations)."
    )
    print("This check does not compile Android code or validate/deploy live Supabase state.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
