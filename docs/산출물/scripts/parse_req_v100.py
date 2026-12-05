"""김형준 「MediCode 요구사항 명세서 Ver 1.0.0」(PDF에서 뽑은 글자) → src/requirements_v1.0.0.json
사용: python parse_req_v100.py req.txt ../src/requirements_v1.0.0.json
한 번만 돌리면 됨(원본이 바뀌면 다시)."""
import json, re, sys

src, out = sys.argv[1], sys.argv[2]
lines = [l.rstrip("\n") for l in open(src, encoding="utf-8")]
lines = [l for l in lines if l.strip() != "=====PAGE====="]

LABELS = ["요구사항 ID", "유형", "수용여부", "구 분", "요구사항 고유번호", "요구사항", "요약",
          "설명", "구현방안", "전제조건", "출처"]
KEYS = {"요구사항 ID": "req_id", "유형": "type", "수용여부": "accept", "구 분": "category",
        "요구사항 고유번호": "no", "요구사항": "title", "요약": "summary", "설명": "desc",
        "구현방안": "impl", "전제조건": "pre", "출처": "source"}

def join(vals):
    text = ""
    for v in vals:
        s = v.strip()
        if not s:
            continue
        if not text:
            text = s
        elif s[0] in "①②③④⑤⑥⑦⑧⑨" or text.endswith((".", ":", ")")) and not text.endswith("등.") :
            text += "\n" + s
        else:
            text += ("" if text.endswith(("-", "·", "/")) else " ") + s
    return text

reqs, cur, field, buf = [], None, None, []
i = 0
while i < len(lines):
    s = lines[i].strip()
    nxt = lines[i + 1].strip() if i + 1 < len(lines) else ""
    if re.match(r"^\d+\.\s", s) and nxt == "요구사항 ID":
        if cur is not None:
            cur[KEYS[field]] = join(buf); reqs.append(cur)
        cur, field, buf = {"heading": s}, None, []
        i += 1; continue
    if cur is not None:
        label = None
        if s == "요구사항" and nxt == "설명":
            label = "설명"; i += 1
        elif s in LABELS and not (s == "요구사항" and field in ("title",)):
            # '요구사항' 은 고유번호 다음 한 번만 라벨
            if s == "요구사항" and "title" in cur:
                label = None
            else:
                label = s
        if label:
            if field:
                cur[KEYS[field]] = join(buf)
            field, buf = label, []
            if label == "요구사항":
                cur["title"] = ""
        elif field:
            buf.append(s)
    i += 1
if cur is not None:
    cur[KEYS[field]] = join(buf); reqs.append(cur)

for r in reqs:
    r.pop("heading", None)
print(len(reqs), [r["no"] for r in reqs][:3], [r["no"] for r in reqs][-3:])
json.dump(reqs, open(out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
