#!/usr/bin/env python3
"""Chọn lab Maven cần chạy và chia nhóm cho GitHub Actions. In ra: groups=<JSON>

SCOPE: "all" hoặc tiền tố đường dẫn (chạy tay). Để trống thì so với commit BASE.
"""
import json
import os
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LABS_PER_GROUP = 8


def git(*arguments):
    result = subprocess.run(["git", "-c", "core.quotepath=off", *arguments], cwd=ROOT, capture_output=True, check=True)
    return result.stdout.decode("utf-8").splitlines()


def selected_labs(scope, base):
    labs = [str(Path(pom).parent.as_posix()) for pom in git("ls-files", "*/lab/pom.xml")]
    if scope:
        return [lab for lab in labs if scope == "all" or lab.startswith(scope)]
    # Nhánh mới đẩy lần đầu: GitHub gửi mã toàn số 0, không có gì để so.
    if not base or set(base) == {"0"}:
        changed = git("ls-files")
    else:
        changed = git("diff", "--name-only", f"{base}...HEAD")
    return [lab for lab in labs if any(name.startswith(lab + "/") for name in changed)]


def group(labs):
    # Lab được kiểm chứng trên Windows; Testcontainers cần Docker Linux nên phải tách riêng.
    needs_docker = [lab for lab in labs if "testcontainers" in (ROOT / lab / "pom.xml").read_text(encoding="utf-8")]
    others = [lab for lab in labs if lab not in needs_docker]
    groups = []
    for system, items in (("windows-latest", others), ("ubuntu-latest", needs_docker)):
        for start in range(0, len(items), LABS_PER_GROUP):
            name = f"{system.split('-')[0]}-{start // LABS_PER_GROUP + 1}"
            groups.append({"name": name, "os": system, "labs": "\n".join(items[start:start + LABS_PER_GROUP])})
    return groups


if __name__ == "__main__":
    labs = selected_labs(os.environ.get("SCOPE", "").strip(), os.environ.get("BASE", "").strip())
    print("groups=" + json.dumps(group(labs)))
