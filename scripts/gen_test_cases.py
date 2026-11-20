#!/usr/bin/env python3
"""Gom mọi kịch bản kiểm thử trong docs/phases/*/README.md thành docs/testing/test-cases.csv.

Nguồn sự thật vẫn là bảng trong README từng phase; file CSV chỉ là bản máy đọc được,
để sau này nối vào bộ chạy tự động. Chạy lại script mỗi khi thêm / sửa kịch bản.

    python scripts/gen_test_cases.py          # ghi lại CSV
    python scripts/gen_test_cases.py --check  # lỗi nếu CSV cũ hơn README (dùng cho CI)
"""
import csv
import io
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PHASES = ROOT / "docs" / "phases"
OUT = ROOT / "docs" / "testing" / "test-cases.csv"

ROW = re.compile(r"^\|\s*(P\d+-[A-Z]?\d+)\s*\|(.*)\|\s*$")
UI_WORDS = re.compile(
    r"\b(bấm|chạm|chọn|vào tab|mở form|màn|hiện|kéo|vuốt|nhập)\b|\(máy\)", re.IGNORECASE
)

# Lớp chạy: static = lint/format/cấu trúc mã; rust = cargo test; ui = đo trên máy hoặc UI test.
LAYERS = ("static", "rust", "ui")


def classify(case_id: str, when: str, given: str) -> str:
    if case_id.startswith("P0-"):
        return "static"
    if "(máy)" in given or UI_WORDS.search(when):
        return "ui"
    return "rust"


def parse() -> list[dict]:
    rows = []
    for readme in sorted(PHASES.glob("phase-*/README.md")):
        phase = readme.parent.name
        for line in readme.read_text(encoding="utf-8").splitlines():
            m = ROW.match(line.strip())
            if not m:
                continue
            cells = [c.strip() for c in re.split(r"(?<!\\)\|", m.group(2))]
            if len(cells) != 3:
                raise SystemExit(f"{readme}: dòng {m.group(1)} không đủ 4 cột")
            given, when, then = cells
            rows.append(
                {
                    "id": m.group(1),
                    "phase": phase,
                    "layer": classify(m.group(1), when, given),
                    "given": given,
                    "when": when,
                    "then": then,
                    "automation": "todo",
                }
            )
    ids = [r["id"] for r in rows]
    dup = {i for i in ids if ids.count(i) > 1}
    if dup:
        raise SystemExit(f"Trùng mã kịch bản: {sorted(dup)}")
    return rows


def render(rows: list[dict]) -> str:
    buf = io.StringIO(newline="")
    w = csv.DictWriter(
        buf,
        fieldnames=["id", "phase", "layer", "given", "when", "then", "automation"],
        lineterminator="\n",
    )
    w.writeheader()
    w.writerows(rows)
    return buf.getvalue()


def main() -> int:
    text = render(parse())
    if "--check" in sys.argv:
        current = OUT.read_text(encoding="utf-8") if OUT.exists() else ""
        if current != text:
            print("test-cases.csv is stale: run python scripts/gen_test_cases.py")
            return 1
        return 0
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(text, encoding="utf-8", newline="")
    print("Wrote", OUT.relative_to(ROOT))
    return 0


if __name__ == "__main__":
    sys.exit(main())
