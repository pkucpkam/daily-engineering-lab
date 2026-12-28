#!/usr/bin/env python3
"""Gom câu Self-check và câu hỏi tổng hợp của từng chủ đề thành thẻ Anki.

Chạy từ gốc repo:   python tools/build_flashcards.py
Kiểm tra trong CI:  python tools/build_flashcards.py --check

Kết quả là docs/flashcards/daily-engineering-lab.txt. Mỗi thẻ có mã cố định, nên nhập lại
sẽ cập nhật nội dung mà không mất lịch sử ôn của bạn.
"""
import html
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUTPUT = ROOT / "docs" / "flashcards" / "daily-engineering-lab.txt"
CONTENT_DIRS = ("00-foundations", "01-software-engineering", "02-devops-and-cloud", "03-production-troubleshooting")
HEADER = "#separator:tab\n#html:true\n#guid column:1\n#deck column:2\n#tags column:5\n"


SELF_CHECK = "(?:Self-check|tự kiểm tra)"


def section(text, heading_pattern):
    """Nội dung dưới heading cấp 2 hoặc 3 đầu tiên khớp mẫu, tới heading cùng cấp hoặc cao hơn."""
    match = re.search(rf"^(#{{2,3}}) [^\n]*{heading_pattern}[^\n]*\n", text, re.M | re.I)
    if not match:
        return ""
    rest = text[match.end():]
    end = re.search(rf"^#{{2,{len(match[1])}}} ", rest, re.M)
    return rest[: end.start()] if end else rest


def numbered_items(text):
    """Tách danh sách '1. …' ở đầu dòng; dòng thụt vào hoặc nối tiếp thuộc về mục đang mở."""
    items = {}
    current = None
    for line in text.splitlines():
        match = re.match(r"(?:\*\*)?(\d+)\.(?:\*\*)?\s+(.*)", line)
        # Chỉ nhận số kế tiếp, để "2. …" nằm trong lời giải không mở nhầm mục mới.
        if match and int(match[1]) == len(items) + 1:
            current = len(items) + 1
            items[current] = [match[2]]
        elif current and not re.match(r"</?(details|summary)|---\s*$|➡️", line):
            items[current].append(line)
    return [("\n".join(lines)).strip() for _, lines in sorted(items.items())]


def answer_items(text):
    """Đáp án trong repo có ba kiểu trình bày; thử kiểu có dấu hiệu rõ nhất trước."""
    by_heading = re.split(r"^### SC\d+.*$", text, flags=re.M)[1:]
    if by_heading:
        return [re.sub(r"</?details>|<summary>.*?</summary>|^---\s*$", "", part, flags=re.M).strip() for part in by_heading]
    by_summary = re.findall(r"<summary>\s*\d+\. .*?</summary>(.*?)</details>", text, re.S)
    if by_summary:
        return [part.strip() for part in by_summary]
    return numbered_items(text)


def to_html(markdown):
    """Đủ dùng cho thẻ: code, đậm, nghiêng, link (chỉ giữ chữ), xuống dòng."""
    blocks = []

    def keep(rendered):
        blocks.append(rendered)
        return f"\x00{len(blocks) - 1}\x00"

    text = re.sub(r"```\w*\n(.*?)```", lambda m: keep("<pre>" + html.escape(m[1].rstrip()) + "</pre>"), markdown, flags=re.S)
    text = re.sub(r"<code>(.*?)</code>", lambda m: keep(f"<code>{m[1]}</code>"), text)
    text = re.sub(r"`([^`\n]+)`", lambda m: keep("<code>" + html.escape(m[1]) + "</code>"), text)
    text = re.sub(r"!?\[([^\]]*)\]\((?:<[^>]*>|[^)]*)\)", r"\1", text)
    text = html.escape(text, quote=False)
    text = re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", text, flags=re.S)
    text = re.sub(r"(?<![\w*])\*([^*\n]+)\*(?![\w*])", r"<i>\1</i>", text)
    # Link có thể bọc quanh code, nên khôi phục từ ngoài vào trong.
    for _ in range(2):
        text = re.sub(r"\x00(\d+)\x00", lambda m: blocks[int(m[1])], text)
    return text.strip().replace("\t", " ").replace("\n", "<br>")


def card(guid, deck, question, answer, tags):
    return "\t".join((guid, f"Daily Engineering Lab::{deck}", to_html(question), to_html(answer), tags))


def lesson_cards(readme, problems):
    text = readme.read_text(encoding="utf-8").replace("\r\n", "\n")
    lesson_id = re.search(r"^id: (\S+)$", text, re.M)
    title = re.search(r'^title: "?(.*?)"?$', text, re.M)
    solutions = readme.with_name("solutions.md")
    if not (lesson_id and title and solutions.exists()):
        return []
    lesson_id, phase = lesson_id[1], re.search(r"^phase: (\S+)$", text, re.M)
    questions = numbered_items(section(text, SELF_CHECK))
    answers = answer_items(section(solutions.read_text(encoding="utf-8").replace("\r\n", "\n"), SELF_CHECK))
    if not questions or len(questions) != len(answers):
        problems.append(f"{lesson_id}: {len(questions)} câu hỏi, {len(answers)} đáp án")
        return []
    prefix = lesson_id.split("-")[0]
    tags = f"{prefix} {lesson_id}" + (f" {phase[1]}" if phase else "")
    return [
        card(f"{lesson_id}-{number}", prefix, f"**{lesson_id} · {title[1]}**\n\n{question}", answer, tags)
        for number, (question, answer) in enumerate(zip(questions, answers), 1)
    ]


def topic_cards(readme):
    guide = re.search(r"<!-- GUIDE:START -->(.*?)<!-- GUIDE:END -->", readme.read_text(encoding="utf-8").replace("\r\n", "\n"), re.S)
    if not guide:
        return []
    topic = readme.parent.name
    pairs = re.findall(r"<details><summary>(.*?)</summary>\n(.*?)</details>", guide[1], re.S)
    return [
        card(f"topic-{topic}-{number}", "Tổng hợp", f"**{topic}**\n\n{html.unescape(question)}", answer, f"tong-hop {topic}")
        for number, (question, answer) in enumerate(pairs, 1)
    ]


def main():
    cards, problems = [], []
    for directory in CONTENT_DIRS:
        for readme in sorted((ROOT / directory).rglob("README.md"), key=Path.as_posix):
            if "target" not in readme.parts and "node_modules" not in readme.parts:
                cards += lesson_cards(readme, problems) + topic_cards(readme)
    content = HEADER + "\n".join(cards) + "\n"
    print(f"{len(cards)} thẻ, {len(problems)} bài không ghép được câu hỏi với đáp án")
    for problem in problems:
        print("  -", problem)
    if "--check" in sys.argv:
        if not OUTPUT.exists() or OUTPUT.read_text(encoding="utf-8") != content:
            sys.exit("Bộ thẻ đã cũ. Chạy: python tools/build_flashcards.py")
        return
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(content, encoding="utf-8", newline="\n")


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    main()
