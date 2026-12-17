"""Convert an independently downloaded, pinned Word Atlas data file into six offline books.

Word Atlas contributors — CC BY 4.0 https://creativecommons.org/licenses/by/4.0/
See docs/content-sources.md for upstream, changes and the SHA-256 origin.
"""
import hashlib
import json
from pathlib import Path
import re
import sys

SOURCE = "https://raw.githubusercontent.com/designfuchen/word-atlas/a921543afba6b9600030f85617ef0a11c6f4ac55/data/word-atlas.json"
SHA256 = "c892cccac179b3812693282b84f9f0c4653b224f302a111cd2f980e091c91ca5"
SIZES = {"A1": 785, "A2": 1039, "B1": 1465, "B2": 2127, "C1": 1608, "C2": 274}
OUTPUT = Path(__file__).resolve().parents[1] / "app/src/main/assets/wordpacks"


def prepare(path):
    data = path.read_bytes()
    if hashlib.sha256(data).hexdigest() != SHA256:
        raise ValueError("Unexpected source revision. Check attribution and schema before updating.")
    books = {name: [] for name in SIZES}
    ids = set()
    for item in json.loads(data):
        uid = item["id"]
        if uid in ids or not re.fullmatch("[a-z0-9-]+", uid):
            raise ValueError(uid)
        ids.add(uid)
        sense, example = item["senses"][0], item["ex"][0]
        details = {
            "senses": [[s["pos"], s["en"], s["zh"]] for s in item["senses"][1:]],
            "example": [item["ex"][1]["en"], item["ex"][1]["zh"]],
            "family": item["fam"], "synonyms": item["syn"], "antonyms": item["ant"],
        }
        fields = [
            uid, item["w"], sense["pos"], sense["en"], sense["zh"], example["en"], example["zh"],
            item["uk"], item["us"], " · ".join(item["col"]),
            item["tip"], item.get("note", ""),
            json.dumps(details, ensure_ascii=False, separators=(",", ":")),
        ]
        if not all(fields[:7]) or any(re.search(r"[\t\r\n\0]", field) for field in fields):
            raise ValueError(uid)
        books[item["cefr"]].append("\t".join(fields))
    for name, count in SIZES.items():
        if len(books[name]) != count:
            raise ValueError(name)
        result = OUTPUT / f"atlas-{name}.tsv"
        result.write_text("\n".join(books[name]) + "\n", encoding="utf-8", newline="\n")
        print(result.name, count, hashlib.sha256(result.read_bytes()).hexdigest())


def dictionary():
    # Byte positions refer to the uncompressed UTF-8 stream with LF endings.
    lines = []
    for name in SIZES:
        offset = 0
        for row in (OUTPUT / f"atlas-{name}.tsv").read_bytes().splitlines(keepends=True):
            if b"\r" in row or not row.endswith(b"\n"):
                raise ValueError(f"Use LF line endings for {name}")
            uid, word, _, en, zh = row.decode("utf-8").split("\t")[:5]
            lines.append("\t".join([uid, word, en, zh, name, str(offset), str(len(row)-1)]))
            offset += len(row)
    return ("\n".join(lines) + "\n").encode("utf-8")


def check():
    ids = set()
    senses = 0
    for name, count in SIZES.items():
        rows = (OUTPUT / f"atlas-{name}.tsv").read_text(encoding="utf-8").splitlines()
        if len(rows) != count:
            raise ValueError(f"{name} count changed")
        for index, text in enumerate(rows, 1):
            row = text.split("\t")
            if (len(row) != 13 or not all(row[:9]) or not re.fullmatch("[a-z0-9-]+", row[0])
                    or row[0] in ids or len(row[1]) > 96 or len(row[-1]) > 8192):
                raise ValueError(f"{name} row {index}")
            ids.add(row[0])
            detail = json.loads(row[-1])
            if len(detail["example"]) != 2 or not all(detail["example"]):
                raise ValueError(f"{name} example {index}")
            for triple in detail["senses"]:
                if len(triple) != 3 or not all(triple):
                    raise ValueError(f"{name} sense {index}")
            for key in ("family", "synonyms", "antonyms"):
                if not isinstance(detail[key], list) or not all(detail[key]):
                    raise ValueError(f"{name} {key} {index}")
            senses += 1 + len(detail["senses"])
    if (len(ids), senses) != (7298, 13733):
        raise ValueError("Review counts and attribution before a data upgrade")
    if (OUTPUT / "lookup.tsv").read_bytes() != dictionary():
        raise ValueError("Offline dictionary index does not match its source books")
    print(f"Verified {len(ids)} entries, {senses} senses and {len(ids)*2} examples.")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit(f"Usage: python tools/prepare_atlas.py INPUT_JSON | --check\nSource: {SOURCE}")
    if sys.argv[1] != "--check":
        prepare(Path(sys.argv[1]))
        (OUTPUT / "lookup.tsv").write_bytes(dictionary())
    check()
