"""Writes src/veloquix_botrunner/languages.py from the shared catalog in spec/languages.json.

Run it from anywhere after the catalog changes: ``python scripts/generate_languages.py``.
"""

from __future__ import annotations

import json
import re
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parent.parent
CATALOG = ROOT.parent / "spec" / "languages.json"
OUTPUT = ROOT / "src" / "veloquix_botrunner" / "languages.py"

HEADER = '''\
"""Language codes BotRunner can speak and understand.

Generated from spec/languages.json by scripts/generate_languages.py; do not edit by hand.
"""

# ruff: noqa: D106


class Languages:
    """Language codes BotRunner can speak and understand, grouped by language.

    ``COMMON`` is the usual choice when the regional variant does not matter.
    """
'''


def constant_name(name: str) -> str:
    return re.sub(r"(?<=[a-z0-9])(?=[A-Z])", "_", name).upper()


def render(catalog: list[dict[str, Any]]) -> str:
    lines = [HEADER]
    for language in catalog:
        lines.append(f"    class {language['language']}:")
        lines.extend(f'        {constant_name(v["name"])} = "{v["code"]}"' for v in language["variants"])
        lines.append("")
    return "\n".join(lines)


def main() -> None:
    OUTPUT.write_text(render(json.loads(CATALOG.read_text(encoding="utf-8"))), encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
