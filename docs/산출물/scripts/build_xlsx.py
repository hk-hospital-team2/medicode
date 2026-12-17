"""xlsx 산출물 6종: 2.1 요구사항추적표, 3 기능정의서, 4 WBS, 6.1 테이블정의서, 7 API 명세서, 11 이슈·리스크 관리대장
사용: python build_xlsx.py            (학원 양식 폴더는 meta.TEMPLATE_DIR 또는 환경변수 MDC_TEMPLATE_DIR)"""
import copy
import datetime as dt
import os
import re
import sys

import openpyxl
from openpyxl.styles import Alignment
from openpyxl.utils import get_column_letter

import data as D
from meta import OUT_DIR, TEMPLATE_DIR, fit_heights, widths


def tpl(name):
    return openpyxl.load_workbook(os.path.join(TEMPLATE_DIR, name))


def out(name):
    return os.path.join(OUT_DIR, name)


def clear_below(ws, row):
    for rng in list(ws.merged_cells.ranges):
        if rng.min_row >= row:
            ws.unmerge_cells(str(rng))
    ws.delete_rows(row, ws.max_row)


API_IDS = {a[0] for a in D.API}
FN_IDS = {fn[0] for fn in D.FUNCS}
SCR_IDS = {s["id"] for s in D.SCREENS}
TBL_IDS = {t["name"] for t in D.TABLES}


def check_ids():
    """적힌 ID가 실제로 있는지 검사 — 없으면 멈춤"""
    bad = []
    for fn in D.FUNCS:
        for s in re.findall(r"SCR-\d\d", fn[7]):
            if s not in SCR_IDS:
                bad.append((fn[0], s))
    for a in D.API:
        if a[1].startswith("SCR") and a[1] not in SCR_IDS:
            bad.append((a[0], a[1]))
    for req, (tbls, _) in D.TRACE.items():
        for t in re.findall(r"[a-z_]{4,}", tbls):
            if t not in TBL_IDS and t not in ("flyway_schema_history", "is_demo"):
                bad.append((req, t))
    for a, b, _ in D.RELS:
        if a not in TBL_IDS or b not in TBL_IDS:
            bad.append(("REL", a, b))
    if bad:
        sys.exit(f"없는 ID: {bad}")


def grab(cell):
    """셀 서식을 값으로 복사(다른 통합문서에도 붙일 수 있게)"""
    return dict(font=copy.copy(cell.font), fill=copy.copy(cell.fill), border=copy.copy(cell.border),
                alignment=copy.copy(cell.alignment), number_format=cell.number_format)


def put(ws, r, c, v, st, wrap_text=None, **align):
    cell = ws.cell(row=r, column=c, value=v)
    for k, x in st.items():
        setattr(cell, k, copy.copy(x))
    if wrap_text is not None or align:
        a = cell.alignment
        cell.alignment = Alignment(horizontal=align.get("horizontal", a.horizontal), vertical=align.get("vertical", "center"),
                                   wrap_text=a.wrap_text if wrap_text is None else wrap_text)
    return cell


def plain_styles():
    """양식이 없는 산출물(2.1·11)도 3.기능정의서 양식의 제목·머리·본문 서식을 그대로 씀"""
    ws = tpl("3.기능정의서.xlsx").worksheets[0]
    return grab(ws["A2"]), grab(ws["A3"]), grab(ws["A4"]), grab(ws["B4"])


# ───────────── 3. 기능정의서 ─────────────
def build_func_def():
    wb = tpl("3.기능정의서.xlsx")
    ws = wb.worksheets[0]
    title, head, cen, left = grab(ws["A2"]), grab(ws["A3"]), grab(ws["A4"]), grab(ws["B4"])
    clear_below(ws, 1)
    widths(ws, [14, 26, 66, 30])
    put(ws, 2, 1, "기능정의서", title)
    ws.merge_cells("A2:D2")
    for i, h in enumerate(["대분류", "소분류", "설명", "비고"], 1):
        put(ws, 3, i, h, head)
    order = list(dict.fromkeys(fn[1] for fn in D.FUNCS))
    r, groups = 4, []
    for fid, big, name, desc, req, pri, own, scr in sorted(D.FUNCS, key=lambda fn: order.index(fn[1])):
        if groups and groups[-1][0] == big:
            groups[-1][2] = r
        else:
            groups.append([big, r, r])
        put(ws, r, 1, big, cen, True)
        put(ws, r, 2, name, cen, True)
        put(ws, r, 3, desc, left, True)
        put(ws, r, 4, f"{fid} · {req}" + ("" if pri == "M" else " · Should") + f"\n화면 {scr}", cen, True)
        r += 1
    for big, a, b in groups:
        if b > a:
            ws.merge_cells(start_row=a, start_column=1, end_row=b, end_column=1)
    fit_heights(ws, 4)
    wb.save(out("3.기능정의서.xlsx"))


# ───────────── 2.1 요구사항 추적표 (학원 양식 없음 → 기능정의서 서식) ─────────────
def build_rtm():
    title, head, cen, left = plain_styles()
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "요구사항추적표"
    heads = ["요구사항 ID", "요구사항", "우선순위", "기능", "화면", "테이블", "API", "시험", "구현 상태"]
    widths(ws, [11, 26, 12, 16, 15, 24, 30, 24, 22])
    put(ws, 2, 1, "요구사항 추적표", title)
    ws.merge_cells(start_row=2, start_column=1, end_row=2, end_column=len(heads))
    for i, h in enumerate(heads, 1):
        put(ws, 3, i, h, head)
    r = 4
    must = should = 0
    for req in D.requirements():
        no = req["no"]
        fns = D.funcs_of(no)
        scr = ", ".join(sorted({s for fn in fns for s in re.findall(r"SCR-\d\d|전체|발표 자료", fn[7])})) or "-"
        apis = D.apis_of(no)
        tbl, test = D.TRACE[no]
        row = [no, req["title"], req["priority"], ", ".join(fn[0] for fn in fns), scr, tbl,
               ", ".join(apis) if apis else "-", test, D.STATUS.get(no, "예정")]
        for i, v in enumerate(row, 1):
            put(ws, r, i, v, cen if i in (1, 3) else left, True)
        if D.is_must(req["priority"]):
            must += 1
        else:
            should += 1
        r += 1
    fit_heights(ws, 4)
    ws.freeze_panes = "C4"
    wb.save(out("2.1.요구사항추적표.xlsx"))
    return must, should


# ───────────── 6.1 테이블정의서 ─────────────
def build_table_def():
    wb = tpl("6.1.테이블정의서.xlsx")
    ws = wb.worksheets[0]
    lab, val, head, cen, left = grab(ws["A2"]), grab(ws["B2"]), grab(ws["A4"]), grab(ws["A5"]), grab(ws["B5"])
    clear_below(ws, 1)
    widths(ws, [11, 24, 16, 8, 10, 22, 56])
    r = 2
    for t in D.TABLES:
        put(ws, r, 1, "Table NAME", lab)
        put(ws, r, 2, t["name"], val)
        put(ws, r + 1, 1, "COMMENT", lab)
        put(ws, r + 1, 2, t["comment"] + (f" / {t['notes']}" if t.get("notes") else ""), val)
        for i, h in enumerate(["Col #", "Column Name", "Data Type", "Key", "Not Null", "Default", "Comments"], 1):
            put(ws, r + 2, i, h, head)
        r += 3
        for n, (name, typ, key, nn, dflt, cmt) in enumerate(t["cols"], 1):
            for i, v in enumerate([n, name, typ, key, nn, dflt, cmt], 1):
                put(ws, r, i, v, cen if i in (1, 4, 5) else left, True)
            r += 1
        r += 1
    fit_heights(ws, 2, size=8)
    wb.save(out("6.1.테이블정의서.xlsx"))


# ───────────── 7. API 명세서 ─────────────
def build_api_spec():
    wb = tpl("7.api명세서.xlsx")
    ws = wb.worksheets[0]
    ws.title = "API명세서"
    body = [grab(ws.cell(row=2, column=c)) for c in range(1, 11)]
    clear_below(ws, 2)
    ws.cell(row=1, column=8, value="응답 View (HTML/JSON)")
    widths(ws, [12, 10, 22, 28, 10, 26, 34, 28, 34, 22])
    for r, a in enumerate(D.API, 2):
        for c, v in enumerate(a, 1):
            put(ws, r, c, v, body[c - 1])
    fit_heights(ws, 2, size=11)
    ws.freeze_panes = "A2"
    wb.save(out("7.api명세서.xlsx"))


# ───────────── 4. WBS (학원 양식 WBS 시트: WBS ID · 업무구분 3단 · 책임자 · 날짜별 진척율) ─────────────
def build_wbs():
    wb = tpl("4.WBS.xlsx")
    del wb["개요"]                                   # 양식 작성 안내 시트
    ws = wb["WBS"]
    st = {k: grab(ws[c]) for k, c in dict(head="A1", pct="G3", wid="A5", name="B6", own="E11", wt="F11", bar="J11", late="K13", day="I11").items()}
    clear_below(ws, 1)
    start = dt.date(2026, 11, 23)
    days = [start + dt.timedelta(d) for d in range((dt.date(2026, 12, 11) - start).days + 1)]
    base = dt.date(2026, *map(int, D.WBS_BASE.split("-")))   # 기준일(data.WBS_BASE)
    C0 = 7                                           # 첫 날짜 열(G)
    last = C0 + len(days) - 1
    widths(ws, [12, 12, 12, 36, 31, 11] + [5.5] * len(days))   # 책임자: 역할 + 함께한 사람
    for c, h in ((1, "WBS ID"), (2, "업무구분"), (5, "책임자")):
        put(ws, 1, c, h, st["head"])
    ws.merge_cells("A1:A5")
    ws.merge_cells("B1:D5")
    ws.merge_cells("E1:E5")
    for r, h in enumerate(["월", "주", "일", "총진척율", "일별 진척율"], 1):
        put(ws, r, 6, h, st["head"])
    month, week = {}, {}
    for j, d in enumerate(days):
        month.setdefault(f"{d.year}.{d.month:02d}", []).append(C0 + j)
        week.setdefault(f"{j // 7 + 1}주차", []).append(C0 + j)
        put(ws, 3, C0 + j, d.day, st["head"])
    for row, groups in ((1, month), (2, week)):
        for label, cols in groups.items():
            put(ws, row, cols[0], label, st["head"])
            if len(cols) > 1:
                ws.merge_cells(start_row=row, start_column=cols[0], end_row=row, end_column=cols[-1])

    def todate(s):
        if not s:
            return None
        m, dd = map(int, s.split("-"))
        return dt.date(2026, m, dd)

    total_w = sum(w[10] for w in D.WBS)
    first, r = 7, 7
    put(ws, 6, 1, "WWT000000", st["wid"])
    put(ws, 6, 2, D.PROJECT, st["name"])
    ws.merge_cells("B6:D6")
    lvl1_rows, children = [], {}
    earned = planned = 0.0
    n1 = n2 = 0
    for wid, lvl, name, own, ps, pe, as_, ae, stt, prod, wt in D.WBS:
        if lvl == 1:
            n1, n2 = n1 + 1, 0
            put(ws, r, 1, f"WWT{n1:02d}0000", st["wid"])
            put(ws, r, 2, f"{wid}. {name}", st["name"])
            ws.merge_cells(start_row=r, start_column=2, end_row=r, end_column=4)
            lvl1_rows.append(r)
            children[r] = []
        else:
            n2 += 1
            put(ws, r, 1, f"WWT{n1:02d}{n2:02d}00", st["wid"])
            put(ws, r, 3, f"{wid} {name}", st["name"])
            ws.merge_cells(start_row=r, start_column=3, end_row=r, end_column=4)
            put(ws, r, 5, D.owner_label(own), st["own"])
            put(ws, r, 6, wt / total_w, st["wt"])
            children[lvl1_rows[-1]].append(r)
            done = stt == "완료" and as_ and ae
            s_d, e_d = (todate(as_), todate(ae)) if done else (todate(ps), todate(pe))
            for j, d in enumerate(days):
                if s_d and e_d and s_d <= d <= e_d:
                    put(ws, r, C0 + j, wt / total_w if d == e_d else None, st["late" if stt == "지연" else "bar"])
            prog = {"완료": 1.0, "진행": 0.5, "지연": 0.0, "예정": 0.0}[stt]
            ps_d, pe_d = todate(ps), todate(pe)
            plan_prog = 0.0
            if ps_d and pe_d:
                plan_prog = 1.0 if base >= pe_d else (((base - ps_d).days + 1) / ((pe_d - ps_d).days + 1) if base >= ps_d else 0.0)
            earned += wt * prog
            planned += wt * plan_prog
        r += 1
    end = r - 1
    for p, kids in children.items():
        put(ws, p, 6, f"=SUM({','.join(f'F{k}' for k in kids)})" if kids else 0, st["wt"])
    put(ws, 6, 6, f"=SUM({','.join(f'F{k}' for k in lvl1_rows)})", st["wt"])
    for j in range(len(days)):
        col = get_column_letter(C0 + j)
        put(ws, 5, C0 + j, f"=SUM({col}{first}:{col}{end})", st["pct"])
        put(ws, 4, C0 + j, f"=SUM($G$5:{col}5)", st["pct"])
    ws.freeze_panes = ws.cell(row=6, column=C0)
    wb.save(out("4.WBS.xlsx"))
    return planned / total_w, earned / total_w


# ───────────── 11. 이슈·리스크 관리대장 (학원 양식 없음 → 기능정의서 서식) ─────────────
def build_issue_risk():
    title, head, cen, left = plain_styles()
    wb = openpyxl.Workbook()
    sheets = [("이슈", ["ID", "날짜", "내용", "영향", "담당", "기한", "상태", "조치", "근거"], [6, 7, 44, 20, 9, 7, 10, 44, 22], D.ISSUES),
              ("리스크", ["ID", "리스크", "가능성", "영향", "등급", "대응", "징후(이게 보이면 대응 시작)", "담당", "상태"], [6, 34, 7, 6, 7, 50, 26, 9, 8], D.RISKS),
              ("변경 요청", ["ID", "날짜", "요청", "결정", "반영 문서"], [7, 7, 60, 14, 34], D.CHANGES),
              ("결함", ["ID", "발견 시험", "내용", "심각도", "담당", "상태"], [8, 12, 60, 8, 10, 12], D.DEFECTS)]
    for k, (name, heads, ws_w, rows) in enumerate(sheets):
        ws = wb.active if k == 0 else wb.create_sheet()
        ws.title = name
        widths(ws, ws_w)
        put(ws, 2, 1, "이슈·리스크 관리대장" if k == 0 else name, title)
        ws.merge_cells(start_row=2, start_column=1, end_row=2, end_column=len(heads))
        for i, h in enumerate(heads, 1):
            put(ws, 3, i, h, head)
        for r, it in enumerate(rows, 4):
            for c, v in enumerate(it, 1):
                put(ws, r, c, v, left if len(str(v)) > 12 else cen, True)
        fit_heights(ws, 4)
        ws.freeze_panes = "A4"
    wb.save(out("11.이슈리스크관리대장.xlsx"))


# ───────────── 12. 통합테스트 결과 (학원 양식 없음 → 기능정의서 서식, 시나리오 v1.0 3절 기록 양식) ─────────────
BUG_OF = {"T-09": "BUG-03", "T-15": "BUG-01", "T-24": "BUG-01", "T-32": "BUG-04", "T-33": "BUG-02"}


def build_itest():
    title, head, cen, left = plain_styles()
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "통합테스트"
    heads = ["번호", "시험", "기대 결과", "날짜", "실행자", "판정", "실제 값", "결함 번호", "메모"]
    widths(ws, [6, 16, 30, 7, 7, 6, 60, 8, 34])
    put(ws, 2, 1, "통합테스트 결과", title)
    ws.merge_cells(start_row=2, start_column=1, end_row=2, end_column=len(heads))
    for i, h in enumerate(heads, 1):
        put(ws, 3, i, h, head)
    day = D.ITEST_DATE[5:]
    for r, (tid, name, expect, actual, res, note) in enumerate(D.ITEST, 4):
        row = [tid, name, expect, day, D.ITEST_BY.get(tid, "전원"), res, actual, BUG_OF.get(tid, ""), note]
        for c, v in enumerate(row, 1):
            put(ws, r, c, v, left if len(str(v)) > 12 else cen, True)
    r = 4 + len(D.ITEST)
    ok = sum(x[4] == "통과" for x in D.ITEST)
    put(ws, r + 1, 1, f"합계: {len(D.ITEST)}개 중 통과 {ok} · 부분 {len(D.ITEST) - ok}. 데이터: 실데이터 복사본(검증용 DB), 앱 localhost. "
                       f"계정: staff1·approver1·admin1(비밀번호는 .env에만). 실데이터에 없는 경우(오류 행, 식약처 실패)는 JUnit 시험으로 확인", left, True)
    ws.merge_cells(start_row=r + 1, start_column=1, end_row=r + 1, end_column=len(heads))
    fit_heights(ws, 4)
    ws.freeze_panes = "A4"
    ws.page_setup.orientation = "landscape"                 # 인쇄: 가로, 너비 한 장
    ws.sheet_properties.pageSetUpPr.fitToPage = True
    ws.page_setup.fitToWidth, ws.page_setup.fitToHeight = 1, 0
    wb.save(out("12.통합테스트결과.xlsx"))


if __name__ == "__main__":
    check_ids()
    build_func_def()
    m, s = build_rtm()
    build_table_def()
    build_api_spec()
    p, e = build_wbs()
    build_issue_risk()
    build_itest()
    print(f"xlsx 6종 완료 · 요구사항 Must {m} Should {s} · WBS 계획 {p:.0%} 실적 {e:.0%}")
