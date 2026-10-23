#!/usr/bin/env python3
"""국토교통부 '철도역 빠른 환승 정보'(공공데이터포털 15151816) CSV 를 앱 자산 JSON 으로 바꾼다.

원본: https://www.data.go.kr/data/15151816/fileData.do (연 1회 갱신, 현재 2025-09-23 판)
실행: python3 tools/gen_fast_transfer.py   (프로젝트 루트에서)

- 서울 노선 운영기관 행만 남기고, 노선명을 subway_lines.json 의 이름으로 맞춘다.
- 환승이후역(갈아탈 노선에서 가는 방향)은 남긴다. 사당 4호선→2호선처럼 방향에 따라 칸이 갈리는
  역이 있다. 환승기점역은 이후역과 같은 정보라 버린다.
- 같은 (노선, 역, 종착역, 환승선)에 칸/문이 둘 이상이면 모두 남긴다 — 앱이 방향을 판별한다.
- 칸·문이 비어 있는 행, 노선명·역명이 빈 행은 버린다.
"""
import csv
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "tools" / "fast_transfer_source.csv"
OUT = ROOT / "data" / "src" / "main" / "assets" / "fast_transfer.json"

# (운영기관, 원본 노선명) → 앱 노선명. 여기 없는 조합은 서울 노선이 아니라서 버린다.
LINE_NAMES = {
    ("서울교통공사", "1호선"): "1호선", ("코레일", "1호선"): "1호선",
    ("서울교통공사", "2호선"): "2호선",
    ("서울교통공사", "3호선"): "3호선", ("코레일", "3호선"): "3호선",
    ("서울교통공사", "4호선"): "4호선", ("코레일", "4호선"): "4호선",
    ("서울교통공사", "5호선"): "5호선",
    ("서울교통공사", "6호선"): "6호선",
    ("서울교통공사", "7호선"): "7호선",
    ("서울교통공사", "8호선"): "8호선",
    ("서울시메트로9호선주식회사", "9호선"): "9호선",
    ("코레일", "경의중앙"): "경의중앙선",
    ("공항철도주식회사", "공항철도"): "공항철도",
    ("코레일", "경춘"): "경춘선",
    ("코레일", "수인분당"): "수인분당선",
    ("네오트랜스주식회사", "신분당선"): "신분당선",
    ("우이신설경전철주식회사", "우이신설"): "우이신설선",
}


def main() -> None:
    entries = set()
    dropped = 0
    with open(SRC, encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f):
            line = LINE_NAMES.get((r["철도운영기관명"], r["노선명"]))
            to_line = LINE_NAMES.get((r["환승철도운영기관명"], r["환승선"]))
            station = r["역명"].strip()
            if not (line and to_line and station) or not r["차량순서"] or not r["차량출입문번호"]:
                dropped += 1
                continue
            entries.add((line, station, r["종착역명"].strip(), to_line, r["환승이후역명"].strip(),
                         int(r["차량순서"]), int(r["차량출입문번호"])))
    rows = [list(e) for e in sorted(entries)]
    OUT.write_text(json.dumps({"entries": rows}, ensure_ascii=False, separators=(",", ":")) + "\n",
                   encoding="utf-8")
    print(f"{len(rows)}행 저장 ({dropped}행 제외) → {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
