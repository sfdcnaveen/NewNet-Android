#!/usr/bin/env python3
"""Validates Android string resources and locale parity against values/strings.xml."""

import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

RES_DIR = Path("app/src/main/res")
BASE_FILE = RES_DIR / "values" / "strings.xml"
PLACEHOLDER_RE = re.compile(r"%(?:\d+\$)?[sdfoxegc]")


def load_strings(path: Path) -> dict[str, tuple[str, bool]]:
    tree = ET.parse(path)
    root = tree.getroot()
    out: dict[str, tuple[str, bool]] = {}
    for elem in root.findall("string"):
        name = elem.attrib.get("name")
        if not name:
            continue
        translatable = elem.attrib.get("translatable", "true").lower() != "false"
        text = "".join(elem.itertext())
        out[name] = (text, translatable)
    return out


def placeholders(text: str) -> list[str]:
    return sorted(PLACEHOLDER_RE.findall(text))


def main() -> int:
    if not BASE_FILE.exists():
        print(f"ERROR: Base strings file not found: {BASE_FILE}")
        return 1

    try:
        base = load_strings(BASE_FILE)
    except ET.ParseError as exc:
        print(f"ERROR: Invalid XML in {BASE_FILE}: {exc}")
        return 1

    translatable_keys = {k for k, (_, tr) in base.items() if tr}
    errors: list[str] = []

    locale_files = sorted(
        p for p in RES_DIR.glob("values-*/strings.xml") if p.is_file()
    )

    for loc_file in locale_files:
        try:
            localized = load_strings(loc_file)
        except ET.ParseError as exc:
            errors.append(f"{loc_file}: invalid XML ({exc})")
            continue

        loc_keys = set(localized.keys())
        missing = sorted(translatable_keys - loc_keys)
        extra = sorted(loc_keys - set(base.keys()))

        if missing:
            errors.append(f"{loc_file}: missing keys: {', '.join(missing)}")
        if extra:
            errors.append(f"{loc_file}: extra keys not in base: {', '.join(extra)}")

        for key in sorted(loc_keys & set(base.keys())):
            base_ph = placeholders(base[key][0])
            loc_ph = placeholders(localized[key][0])
            if base_ph != loc_ph:
                errors.append(
                    f"{loc_file}: placeholder mismatch for '{key}' (base={base_ph}, localized={loc_ph})"
                )

    if errors:
        print("String parity check FAILED:")
        for err in errors:
            print(f"  - {err}")
        return 1

    print(
        f"String check passed: {len(base)} base strings across {len(locale_files)} locale file(s)."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
