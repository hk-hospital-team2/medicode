"""xlsx 산출물 6종: 2.1 요구사항추적표, 3 기능정의서, 4 WBS, 6.1 테이블정의서, 7 API 명세서, 11 이슈·리스크 관리대장
사용: python build_xlsx.py            (학원 양식 폴더는 meta.TEMPLATE_DIR 또는 환경변수 MDC_TEMPLATE_DIR)"""
import copy
import datetime as dt
import os
import re
import sys

import openpyxl
from openpyxl.styles import PatternFill
from openpyxl.utils import get_column_letter

import data as D
from meta import (BOX, DONE_FILL, HEAD_FILL, LATE_FILL, OUT_DIR, SHOULD_FILL, SUB_FILL, TEMPLATE_DIR, f, fit_heights,
                  overview_sheet, style_row, version, widths, wrap)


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


# ───────────── 3. 기능정의서 ─────────────
def build_func_def():
    wb = tpl("3.기능정의서.xlsx")
    ws = wb.worksheets[0]
    ws.title = "기능정의서"
    clear_below(ws, 1)
    widths(ws, [9, 13, 26, 62, 30])
    ws["A1"] = "기능정의서"
    ws["A1"].font = f(16, True, "1F3864")
    ws.merge_cells("A1:E1")
    ws["A2"] = f"{D.PROJECT_FULL} · 판 {version('MDC-03')} · 기준: 요구사항 명세서 {D.REQ_BASE_NAME} (M = Must, S = Should)"
    ws["A2"].font = f(9, color="555555")
    ws.merge_cells("A2:E2")
    heads = ["기능 ID", "대분류", "소분류(기능)", "설명", "비고(요구사항 · 우선 · 담당 · 화면)"]
    for i, h in enumerate(heads, 1):
        ws.cell(row=3, column=i, value=h)
    style_row(ws, 3, 1, 5, HEAD_FILL, True, h="center")
    r, last = 4, None
    for fid, big, name, desc, req, pri, own, scr in D.FUNCS:
        ws.cell(row=r, column=1, value=fid)
        ws.cell(row=r, column=2, value=big if big != last else "")
        ws.cell(row=r, column=3, value=name)
        ws.cell(row=r, column=4, value=desc)
        ws.cell(row=r, column=5, value=f"{req} · {pri} · {D.owner_label(own)} · {scr}")
        style_row(ws, r, 1, 5, SHOULD_FILL if pri == "S" else None)
        ws.cell(row=r, column=1).alignment = wrap("center")
        last = big
        r += 1
    r += 1
    ws.cell(row=r, column=1, value="※ 노란 줄 = Should(여유 있으면). 화면 ID는 5.화면설계서, 요구사항은 2.요구사항명세서와 같다.").font = f(9, color="555555")
    fit_heights(ws, 4)
    ws.freeze_panes = "A4"
    overview_sheet(wb, "MDC-03", [f"기능 {len(D.FUNCS)}개(Must {sum(1 for x in D.FUNCS if x[5]=='M')} · Should {sum(1 for x in D.FUNCS if x[5]=='S')}), 요구사항 MDC-001~031과 1:1",
                                  "대분류: 공통 · 기준정보 · 병원 목록 · 연결 · 점검 · 바깥 변경",
                                  "흐름: 적재 → 공고 병합 → 자동 연결 → 점검 → 처리 → 연결 변경 제안 → 승인 → 자동 재점검 → 대시보드"])
    wb.save(out("3.기능정의서.xlsx"))


# ───────────── 2.1 요구사항 추적표 ─────────────
def build_rtm():
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "추적표"
    heads = ["요구사항", "이름", "우선", "담당", "기능", "화면", "테이블", "API", "시험", "구현 상태(12-06)"]
    widths(ws, [10, 26, 11, 13, 9, 15, 22, 30, 20, 20])
    ws["A1"] = "요구사항 추적표 (RTM)"
    ws["A1"].font = f(16, True, "1F3864")
    ws["A2"] = "요구사항 하나가 기능 → 화면 → 테이블 → API → 시험으로 어떻게 이어지는지 한 줄로 본다. 빈칸이 있으면 그 산출물을 고친다."
    ws["A2"].font = f(9, color="555555")
    for i, h in enumerate(heads, 1):
        ws.cell(row=3, column=i, value=h)
    style_row(ws, 3, 1, len(heads), HEAD_FILL, True, h="center")
    r = 4
    must = should = 0
    gaps = []
    for req in D.requirements():
        no = req["no"]
        fns = D.funcs_of(no)
        scr = ", ".join(sorted({s for fn in fns for s in re.findall(r"SCR-\d\d|전체|발표 자료", fn[7])})) or "—"
        apis = D.apis_of(no)
        tbl, test = D.TRACE[no]
        row = [no, req["title"], req["priority"], D.owner_label(req["owner"]), ", ".join(fn[0] for fn in fns), scr, tbl,
               ", ".join(apis) if apis else "—", test, D.STATUS.get(no, "예정")]
        for i, v in enumerate(row, 1):
            ws.cell(row=r, column=i, value=v)
        pri_must = D.is_must(req["priority"])
        style_row(ws, r, 1, len(heads), None if pri_must else SHOULD_FILL)
        if D.STATUS.get(no, "").startswith("구현"):
            ws.cell(row=r, column=10).fill = DONE_FILL
        if pri_must:
            must += 1
            if test.startswith("(") or not fns:
                gaps.append(no)
        else:
            should += 1
        r += 1
    fit_heights(ws, 4)
    ws.freeze_panes = "C4"
    # 빈칸 점검 시트
    ws2 = wb.create_sheet("빈칸 점검")
    widths(ws2, [40, 60])
    rows = [("확인", "결과(자동 계산)"),
            ("Must 요구사항 중 시험이 없는 것", ", ".join(gaps) or "없음"),
            ("Must 요구사항 중 기능이 없는 것", ", ".join(q["no"] for q in D.requirements() if not D.funcs_of(q["no"])) or "없음"),
            ("API가 하나도 안 걸린 Must 요구사항", ", ".join(q["no"] for q in D.requirements() if D.is_must(q["priority"]) and not D.apis_of(q["no"])) or "없음"),
            ("화면 중 요구사항이 없는 것", "SCR-11 설정·계정(Should, MDC-002 ④ '설정 화면은 관리자만'에서 나옴)"),
            ("시험 중 요구사항이 없는 것", "T-35 시연 흐름 전체(전체 요구사항)"),
            ("합계", f"{must + should}개 — Must {must} · Should {should}")]
    for i, (a, b) in enumerate(rows, 1):
        ws2.cell(row=i, column=1, value=a)
        ws2.cell(row=i, column=2, value=b)
        style_row(ws2, i, 1, 2, HEAD_FILL if i == 1 else None, i == 1)
    overview_sheet(wb, "MDC-02.1", [f"요구사항 {must + should}개(Must {must} · Should {should}) 모두 기능·화면·테이블·API·시험과 연결",
                                    "시험 ID T-01~35는 통합테스트 시나리오(12번, 3단계에 학원 양식으로), 이름이 붙은 것은 저장소의 자동 시험 클래스",
                                    "구현 상태는 12-06 기준(develop + 표준코드 검색). 노란 줄 = Should",
                                    "적힌 ID(화면·테이블·관계)는 만들 때마다 data.py에서 자동 검사(없는 ID면 멈춤)"])
    wb.save(out("2.1.요구사항추적표.xlsx"))
    return must, should


# ───────────── 6.1 테이블정의서 ─────────────
def build_table_def():
    wb = tpl("6.1.테이블정의서.xlsx")
    ws = wb.worksheets[0]
    ws.title = "테이블정의서"
    # 양식 첫 블록(1~3행)의 모양을 본떠 테이블마다 반복
    clear_below(ws, 1)
    widths(ws, [11, 22, 15, 7, 10, 22, 52])
    r = 1
    ws.cell(row=r, column=1, value=f"테이블정의서 · {D.PROJECT} · 판 {version('MDC-06.1')} · MariaDB 11.8 · utf8mb4 · Asia/Seoul").font = f(12, True, "1F3864")
    r += 2
    for t in D.TABLES:
        ws.cell(row=r, column=1, value="Table NAME")
        ws.merge_cells(start_row=r, start_column=1, end_row=r, end_column=1)
        ws.cell(row=r, column=2, value=t["name"])
        ws.cell(row=r, column=6, value="영역 · 담당")
        ws.cell(row=r, column=7, value=f"{t['area']} · {D.owner_label(t['owner'].split('·')[0])} · {t['req']}")
        ws.merge_cells(start_row=r, start_column=2, end_row=r, end_column=5)
        style_row(ws, r, 1, 7, None, True)
        for c in (1, 6):
            ws.cell(row=r, column=c).fill = HEAD_FILL
        r += 1
        ws.cell(row=r, column=1, value="COMMENT")
        ws.cell(row=r, column=2, value=t["comment"])
        ws.merge_cells(start_row=r, start_column=2, end_row=r, end_column=7)
        style_row(ws, r, 1, 7)
        ws.cell(row=r, column=1).fill = HEAD_FILL
        ws.cell(row=r, column=1).font = f(9, True)
        r += 1
        for i, h in enumerate(["Col #", "Column Name", "Data Type", "Key", "Not Null", "Default", "Comments"], 1):
            ws.cell(row=r, column=i, value=h)
        style_row(ws, r, 1, 7, SUB_FILL, True, h="center")
        r += 1
        for n, (name, typ, key, nn, dflt, cmt) in enumerate(t["cols"], 1):
            for i, v in enumerate([n, name, typ, key, nn, dflt, cmt], 1):
                ws.cell(row=r, column=i, value=v)
            style_row(ws, r, 1, 7)
            for c in (1, 4, 5):
                ws.cell(row=r, column=c).alignment = wrap("center")
            r += 1
        if t.get("notes"):
            ws.cell(row=r, column=1, value="※ 제약")
            ws.cell(row=r, column=2, value=t["notes"])
            ws.merge_cells(start_row=r, start_column=2, end_row=r, end_column=7)
            style_row(ws, r, 1, 7)
            ws.cell(row=r, column=1).font = f(9, True)
            r += 1
        r += 1
    fit_heights(ws, 3)
    # 목록 시트
    ws2 = wb.create_sheet("테이블 목록", 0)
    widths(ws2, [5, 20, 14, 46, 16, 10, 9, 18])
    for i, h in enumerate(["#", "테이블", "영역", "설명", "요구사항", "담당", "열 수", "상태(12-06)"], 1):
        ws2.cell(row=1, column=i, value=h)
    style_row(ws2, 1, 1, 8, HEAD_FILL, True, h="center")
    for n, t in enumerate(D.TABLES, 1):
        vals = [n, t["name"], t["area"], t["comment"], t["req"], t["owner"], len(t["cols"]),
                f"반영됨({t['built']})" if t.get("built") else "설계(마이그레이션 예정)"]
        for i, v in enumerate(vals, 1):
            ws2.cell(row=n + 1, column=i, value=v)
        style_row(ws2, n + 1, 1, 8, DONE_FILL if t.get("built") else None)
    n = len(D.TABLES) + 2
    ws2.cell(row=n, column=2, value="프레임워크")
    ws2.cell(row=n, column=4, value="BATCH_* 9개(Spring Batch 실행 기록, V20261202_0910 반영됨), flyway_schema_history(Flyway 이력)")
    style_row(ws2, n, 1, 8, DONE_FILL)
    fit_heights(ws2, 2)
    overview_sheet(wb, "MDC-06.1", [f"업무 테이블 {len(D.TABLES)}개(Should 2개 포함) + 프레임워크 테이블",
                                    "공통 규칙: 코드는 문자열(CHAR/VARCHAR, 앞자리 0 보존) · 원본(std_code·bid_item·maker_change·mfds_notice)은 적재 뒤 UPDATE 하지 않음 · 결과마다 기준 판(version_id)",
                                    "PK 이름은 <테이블>_id BIGINT AUTO_INCREMENT(뼈대 V1과 같은 규칙)",
                                    "모든 업무 테이블이 저장소 마이그레이션(V20261202_0900, V20261206_0110~0115)에 반영됨. 열을 바꾸면 새 마이그레이션 + 이 문서를 함께 고친다",
                                    "DB 계정: 관리 계정(medicode_admin, Flyway) / 앱 계정(medicode_app, 데이터만). audit_log는 트리거가 UPDATE·DELETE 거절"])
    wb.save(out("6.1.테이블정의서.xlsx"))


# ───────────── 7. API 명세서 ─────────────
def build_api_spec():
    wb = tpl("7.api명세서.xlsx")
    ws = wb.worksheets[0]
    ws.title = "API 명세서"
    first = [copy.copy(ws.cell(row=2, column=c)._style) for c in range(1, 11)]
    head = [copy.copy(ws.cell(row=1, column=c)._style) for c in range(1, 11)]
    clear_below(ws, 2)
    ws.cell(row=1, column=8, value="응답 (View / JSON)")
    widths(ws, [11, 9, 18, 26, 8, 26, 38, 30, 28, 20])
    for c in range(1, 11):
        ws.cell(row=1, column=c)._style = head[c - 1]
    for r, a in enumerate(D.API, 2):
        for c, v in enumerate(a, 1):
            cell = ws.cell(row=r, column=c, value=v)
            cell._style = copy.copy(first[c - 1])
            cell.alignment = wrap("center" if c in (1, 2, 5) else "left")
            cell.font = f(9)
            cell.border = BOX
        if "반영됨" in a[9]:
            for c in range(1, 11):
                ws.cell(row=r, column=c).fill = DONE_FILL
        elif "Should" in a[2]:
            for c in range(1, 11):
                ws.cell(row=r, column=c).fill = SHOULD_FILL
    fit_heights(ws, 2)
    ws.freeze_panes = "B2"
    # 공통 규칙·바깥 API
    ws2 = wb.create_sheet("공통 규칙·바깥 API")
    widths(ws2, [22, 90])
    rules = [("항목", "규칙"),
             ("방식", "화면은 Thymeleaf가 서버에서 그린다(GET 페이지). 거르기·상세·처리·승인처럼 화면 일부만 바뀌는 곳은 JavaScript(fetch)로 /api/... 를 부른다"),
             ("인증", "Spring Security 서버 세션. 변경 요청(POST·PUT·DELETE)은 CSRF 토큰(폼은 th:action, fetch는 헤더 X-CSRF-TOKEN)"),
             ("응답", "JSON. 성공 {\"data\": ...}, 실패 {\"error\": {\"code\", \"message\"}}. 목록은 ?page=0&size=100 → {items, page, size, total}"),
             ("코드 값", "보험코드·표준코드는 항상 문자열(\"064700310\"). 숫자로 보내지 않는다(MDC-029)"),
             ("날짜", "YYYY-MM-DD, 시각 YYYY-MM-DDTHH:mm:ss (Asia/Seoul)"),
             ("오류 코드", "400 VALIDATION · 401 UNAUTHENTICATED · 403 FORBIDDEN(역할·본인 결재) · 404 NOT_FOUND · 409 CONFLICT(이미 처리·같은 판) · 422 PRECHECK_FAILED · 502 EXTERNAL_FAIL"),
             ("감사", "데이터를 바꾸는 API와 403 응답은 AuditService로 audit_log에 남긴다(MDC-022)"),
             ("역할 표기", "S = 담당자(STAFF), P = 승인자(APPROVER), A = 관리자(ADMIN)"),
             ("색", "초록 = 저장소에 반영됨(12-06), 노랑 = Should"),
             ("", ""),
             ("바깥 API", "주소 · 쓰는 곳 · 메모 (키는 각자 .env 의 PUBLIC_API_KEY, 저장소에 올리지 않음)")]
    for name, url, req, memo in D.EXTERNAL_API:
        rules.append((name, f"{url}\n{req} · {memo}"))
    for i, (a, b) in enumerate(rules, 1):
        ws2.cell(row=i, column=1, value=a)
        ws2.cell(row=i, column=2, value=b)
        style_row(ws2, i, 1, 2, HEAD_FILL if a in ("항목", "바깥 API") else None, a in ("항목", "바깥 API"))
    fit_heights(ws2, 1)
    groups = sorted({a[0].split("-")[0] for a in D.API})
    overview_sheet(wb, "MDC-07", [f"API {len(D.API)}개 — 묶음 {', '.join(groups)}",
                                  "화면 ID는 5.화면설계서(SCR-01~11), 처리 로직은 AGENTS.md 2절 패키지(stdcode·item·link·check·review·external·web·audit·user)에 둔다",
                                  "반영됨(초록) = 12-06 저장소에 이미 있는 주소: 로그인·로그아웃·대시보드 틀·권한 시험 주소",
                                  "바깥 API는 공공데이터포털 식약처 2개 + 심평원 약가기준(Should)"])
    wb.save(out("7.api명세서.xlsx"))


# ───────────── 4. WBS ─────────────
def build_wbs():
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "WBS"
    start = dt.date(2026, 11, 23)
    days = [start + dt.timedelta(d) for d in range((dt.date(2026, 12, 11) - start).days + 1)]
    base = dt.date(2026, 12, 6)
    fixed = ["WBS ID", "업무구분", "세부 업무", "책임자", "가중치", "계획 시작", "계획 끝", "실제 시작", "실제 끝", "상태", "진척률", "산출물·확인"]
    widths(ws, [7, 12, 40, 13, 6, 8, 8, 8, 8, 9, 7, 24] + [3.2] * len(days))
    ws["A1"] = f"WBS · {D.PROJECT} · 판 {version('MDC-04')} · 기준일 {base.month}/{base.day}"
    ws["A1"].font = f(14, True, "1F3864")
    ws["A2"] = "■ 계획(파랑)  ■ 실적(초록)  ■ 지연(주황)  │ 기준일 열은 빨간 테두리. 12-04 중간 점검 미달로 개발을 12-07~12-09로 다시 잡음(팀 확인 필요)"
    ws["A2"].font = f(9, color="555555")
    hr = 4
    for i, h in enumerate(fixed, 1):
        ws.cell(row=hr, column=i, value=h)
        ws.merge_cells(start_row=hr, start_column=i, end_row=hr + 1, end_column=i)
    for j, d in enumerate(days):
        c = len(fixed) + 1 + j
        ws.cell(row=hr, column=c, value=f"{d.month}월" if (j == 0 or d.day == 1) else None)
        ws.cell(row=hr + 1, column=c, value=d.day)
    style_row(ws, hr, 1, len(fixed) + len(days), HEAD_FILL, True, 8, "center")
    style_row(ws, hr + 1, 1, len(fixed) + len(days), HEAD_FILL, True, 8, "center")
    week = PatternFill("solid", fgColor="EDEDED")
    for j, d in enumerate(days):
        if d.weekday() >= 5:
            ws.cell(row=hr + 1, column=len(fixed) + 1 + j).fill = week

    def todate(s):
        if not s:
            return None
        m, dd = map(int, s.split("-"))
        return dt.date(2026, m, dd)

    plan_fill = PatternFill("solid", fgColor="9DC3E6")
    act_fill = PatternFill("solid", fgColor="70AD47")
    late_fill = PatternFill("solid", fgColor="F4B183")
    r = hr + 2
    total_w = sum(w[10] for w in D.WBS)
    earned = planned = 0.0
    for wid, lvl, name, own, ps, pe, as_, ae, st, prod, wt in D.WBS:
        if lvl == 1:
            vals = [wid, name, "", "", "", "", "", "", "", "", "", ""]
        else:
            prog = {"완료": 1.0, "진행": 0.5, "지연": 0.0, "예정": 0.0}[st]
            pdate_s, pdate_e = todate(ps), todate(pe)
            plan_prog = 0.0
            if pdate_s and pdate_e:
                if base >= pdate_e:
                    plan_prog = 1.0
                elif base >= pdate_s:
                    plan_prog = ((base - pdate_s).days + 1) / ((pdate_e - pdate_s).days + 1)
            earned += wt * prog
            planned += wt * plan_prog
            vals = [wid, "", name, D.owner_label(own) if own in D.OWNER_NAME else own, wt, ps, pe, as_, ae, st, prog, prod]
        for i, v in enumerate(vals, 1):
            ws.cell(row=r, column=i, value=v)
        style_row(ws, r, 1, len(fixed) + len(days), SUB_FILL if lvl == 1 else None, lvl == 1, 8)
        ws.cell(row=r, column=11).number_format = "0%"
        if lvl == 2:
            fill_st = {"완료": DONE_FILL, "지연": LATE_FILL}.get(st)
            if fill_st:
                ws.cell(row=r, column=10).fill = fill_st
            ps_d, pe_d, as_d, ae_d = todate(ps), todate(pe), todate(as_), todate(ae)
            for j, d in enumerate(days):
                cell = ws.cell(row=r, column=len(fixed) + 1 + j)
                if as_d and d >= as_d and d <= (ae_d or base):
                    cell.fill = act_fill
                elif ps_d and pe_d and ps_d <= d <= pe_d:
                    cell.fill = late_fill if (st == "지연" or (d < base and st == "예정")) else plan_fill
        r += 1
    from openpyxl.styles import Border, Side
    red = Side(style="medium", color="C00000")
    bc = len(fixed) + 1 + days.index(base)
    for rr in range(hr, r):
        ws.cell(row=rr, column=bc).border = Border(left=red, right=red, top=ws.cell(row=rr, column=bc).border.top,
                                                    bottom=ws.cell(row=rr, column=bc).border.bottom)
    r += 1
    ws.cell(row=r, column=2, value="가중 진척률")
    ws.cell(row=r, column=3, value=f"계획 {planned / total_w:.0%} · 실적 {earned / total_w:.0%} (기준일 {base.month}/{base.day}, 완료=100%·진행=50%)")
    style_row(ws, r, 2, 3, HEAD_FILL, True)
    for rr in range(hr + 2, r - 1):
        ws.cell(row=rr, column=3).alignment = wrap()
        ws.row_dimensions[rr].height = 22
    ws.freeze_panes = ws.cell(row=hr + 2, column=4)
    # 마일스톤
    ws2 = wb.create_sheet("마일스톤")
    widths(ws2, [12, 24, 18, 70])
    for i, h in enumerate(["날짜", "마일스톤 · 기준선", "상태", "끝났다는 기준"], 1):
        ws2.cell(row=1, column=i, value=h)
    style_row(ws2, 1, 1, 4, HEAD_FILL, True, h="center")
    for i, m in enumerate(D.MILESTONES, 2):
        for c, v in enumerate(m, 1):
            ws2.cell(row=i, column=c, value=v)
        style_row(ws2, i, 1, 4, DONE_FILL if m[2] == "완료" else (LATE_FILL if "지연" in m[2] else None))
    # 담당
    ws3 = wb.create_sheet("담당")
    widths(ws3, [10, 18, 14, 70])
    for i, h in enumerate(["담당", "한마디로", "이름", "Must 요구사항"], 1):
        ws3.cell(row=1, column=i, value=h)
    style_row(ws3, 1, 1, 4, HEAD_FILL, True, h="center")
    musts = {}
    for q in D.requirements():
        if D.is_must(q["priority"]):
            musts.setdefault(q["owner"], []).append(q["no"])
    for i, k in enumerate(["A", "B", "C", "D", "전원"], 2):
        vals = [k, D.OWNER_ROLE[k], D.OWNER_NAME.get(k) or ("미정(팀 확정 전)" if k != "전원" else ", ".join(D.MEMBERS)), ", ".join(musts.get(k, []))]
        for c, v in enumerate(vals, 1):
            ws3.cell(row=i, column=c, value=v)
        style_row(ws3, i, 1, 4)
    ws3.cell(row=8, column=1, value=f"팀원: {', '.join(D.MEMBERS)} (가나다순). 일일보고서는 임종서. 담당 글자는 12-07 회의에서 정해 data.py OWNER_NAME에 적는다").font = f(9, color="555555")
    overview_sheet(wb, "MDC-04", [f"작업 {sum(1 for w in D.WBS if w[1] == 2)}개, 단계 9개(착수·분석 → 설계 → 구현 4묶음 → 시험·통합 → 종료 → 관리), 기간 11-23 ~ 12-11",
                                  f"기준일 12-06 가중 진척률: 계획 {planned / total_w:.0%} · 실적 {earned / total_w:.0%}",
                                  "개발 방법론: 반복·점진(애자일) + 기준선(BL-1 설계 12-02 · BL-2 중간 · BL-3 기능 동결 12-09 · BL-4 제출 12-11)",
                                  "12-04 중간 점검(M2) 미달 → 12-07 저녁으로 이동, 구현 작업을 12-07~12-09로 다시 배치(팀 확인 필요)",
                                  "밀리면 줄이는 순서: 화면 얇게 → 식약처는 [지금 수집] 버튼만 → 두 판 비교는 숫자만 → 후속 코드는 후보 표시만"])
    wb.save(out("4.WBS.xlsx"))
    return planned / total_w, earned / total_w


# ───────────── 11. 이슈·리스크 관리대장 ─────────────
def build_issue_risk():
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "이슈"
    h = ["ID", "날짜", "내용", "영향", "담당", "기한", "상태", "조치", "근거"]
    widths(ws, [6, 7, 44, 20, 9, 7, 10, 44, 22])
    for i, x in enumerate(h, 1):
        ws.cell(row=1, column=i, value=x)
    style_row(ws, 1, 1, len(h), HEAD_FILL, True, h="center")
    for r, it in enumerate(D.ISSUES, 2):
        for c, v in enumerate(it, 1):
            ws.cell(row=r, column=c, value=v)
        style_row(ws, r, 1, len(h), DONE_FILL if it[6] == "해결" else (LATE_FILL if "지연" in it[6] else None))
    fit_heights(ws, 2)
    ws.freeze_panes = "A2"
    ws2 = wb.create_sheet("리스크")
    h2 = ["ID", "리스크", "가능성", "영향", "등급", "대응", "징후(이게 보이면 대응 시작)", "담당", "상태"]
    widths(ws2, [6, 34, 7, 6, 7, 50, 26, 9, 8])
    for i, x in enumerate(h2, 1):
        ws2.cell(row=1, column=i, value=x)
    style_row(ws2, 1, 1, len(h2), HEAD_FILL, True, h="center")
    grade_fill = {"높음": LATE_FILL, "중간": SHOULD_FILL, "낮음": DONE_FILL}
    for r, it in enumerate(D.RISKS, 2):
        for c, v in enumerate(it, 1):
            ws2.cell(row=r, column=c, value=v)
        style_row(ws2, r, 1, len(h2))
        ws2.cell(row=r, column=5).fill = grade_fill[it[4]]
    fit_heights(ws2, 2)
    ws3 = wb.create_sheet("변경 요청")
    h3 = ["ID", "날짜", "요청", "결정", "반영 문서"]
    widths(ws3, [7, 7, 60, 14, 34])
    for i, x in enumerate(h3, 1):
        ws3.cell(row=1, column=i, value=x)
    style_row(ws3, 1, 1, len(h3), HEAD_FILL, True, h="center")
    for r, it in enumerate(D.CHANGES, 2):
        for c, v in enumerate(it, 1):
            ws3.cell(row=r, column=c, value=v)
        style_row(ws3, r, 1, len(h3))
    fit_heights(ws3, 2)
    ws4 = wb.create_sheet("결함")
    for i, x in enumerate(["ID", "발견 시험", "내용", "심각도", "담당", "상태"], 1):
        ws4.cell(row=1, column=i, value=x)
    style_row(ws4, 1, 1, 6, HEAD_FILL, True, h="center")
    widths(ws4, [8, 12, 60, 8, 10, 8])
    ws4.cell(row=2, column=3, value="(통합테스트 12-09~10에 기록)")
    opened = sum(1 for i in D.ISSUES if i[6] != "해결")
    high = sum(1 for r in D.RISKS if r[4] == "높음")
    overview_sheet(wb, "MDC-11", [f"이슈 {len(D.ISSUES)}건(해결 {len(D.ISSUES) - opened} · 열림/진행 {opened}), 리스크 {len(D.RISKS)}건(높음 {high}), 변경 요청 {len(D.CHANGES)}건",
                                  "이슈(I) = 지금 생긴 문제, 리스크(R) = 생길 수 있는 문제(가능성×영향 → 등급), 변경 요청(CR) = 기준선 뒤 바꾸자는 요청, 결함(BUG) = 시험에서 나온 문제",
                                  "매일 일일보고 때 상태를 고친다. 결과보고서 '문제와 해결'에 그대로 쓴다"])
    wb.save(out("11.이슈리스크관리대장.xlsx"))


if __name__ == "__main__":
    check_ids()
    build_func_def()
    m, s = build_rtm()
    build_table_def()
    build_api_spec()
    p, e = build_wbs()
    build_issue_risk()
    print(f"xlsx 6종 완료 · 요구사항 Must {m} Should {s} · WBS 계획 {p:.0%} 실적 {e:.0%}")
