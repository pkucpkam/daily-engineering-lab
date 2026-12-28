#!/usr/bin/env python3
"""Tìm link nội bộ hỏng trong mọi file Markdown của repo. Không kiểm tra link ra ngoài.

Chạy từ gốc repo: python tools/check_links.py
"""
import re
import subprocess
import sys
from pathlib import Path
from urllib.parse import unquote

ROOT = Path(__file__).resolve().parent.parent
# File mẫu chứa link giả định, chỉ đúng sau khi được chép sang bài thật.
IGNORED_DIRS = ("docs/templates/",)
# Đích dạng <…> được có dấu ngoặc; dạng thường được có một cặp ngoặc lồng bên trong.
LINK = re.compile(r"\]\((?:<([^>\n]+)>|((?:[^()\s]|\([^()\s]*\))+))(?:\s+\"[^\"]*\")?\)")


def markdown_files():
    output = subprocess.run(
        ["git", "-c", "core.quotepath=off", "ls-files", "-z", "-co", "--exclude-standard", "*.md"],
        cwd=ROOT, capture_output=True, check=True).stdout.decode("utf-8")
    return [name for name in output.split("\0") if name and not name.startswith(IGNORED_DIRS)]


def without_code(text):
    text = re.sub(r"^(\s*)(```|~~~).*?^\s*\2", lambda m: "\n" * m[0].count("\n"), text, flags=re.M | re.S)
    return re.sub(r"`[^`\n]*`", "", text)


def main():
    broken = []
    checked = 0
    for name in markdown_files():
        path = ROOT / name
        if not path.exists():
            continue
        for number, line in enumerate(without_code(path.read_text(encoding="utf-8")).splitlines(), 1):
            for match in LINK.finditer(line):
                target = unquote(match[1] or match[2]).split("#")[0]
                if not target or re.match(r"[a-zA-Z][a-zA-Z0-9+.-]*:", target):
                    continue
                checked += 1
                if not (path.parent / target).exists():
                    broken.append(f"{name}:{number}: {target}")
    print(f"Đã kiểm tra {checked} link nội bộ, {len(broken)} hỏng")
    print("\n".join(broken))
    return 1 if broken else 0


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(main())
