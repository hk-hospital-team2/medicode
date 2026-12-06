"""산출물 공통 머리말: 문서 ID·개정 이력·xlsx 꾸미기 도우미
문서를 고치면 REVISIONS의 그 문서에 한 줄 더함 → 판 번호는 마지막 줄 값으로 자동 표시"""
import os

from openpyxl.styles import Alignment, Border, Font, PatternFill, Side
from openpyxl.utils import get_column_letter

from data import AUTHOR, HOSPITAL, PROJECT_FULL, TEAM

OUT_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))   # docs/산출물
# 학원 양식 폴더: 저장소에 올리지 않음(_template/ 은 .gitignore). 다른 곳에 두었으면 MDC_TEMPLATE_DIR 로 지정
TEMPLATE_DIR = os.environ.get("MDC_TEMPLATE_DIR", os.path.join(OUT_DIR, "_template"))
BUILD = os.path.join(OUT_DIR, "_build")

DOCS = {
    "MDC-00": "개발예정 보고서", "MDC-01": "마인드맵",
    "MDC-02": "요구사항 명세서", "MDC-02.1": "요구사항 추적표", "MDC-03": "기능정의서", "MDC-04": "WBS",
    "MDC-05": "화면설계서", "MDC-06.1": "테이블정의서", "MDC-06.2": "테이블 ERD", "MDC-07": "API 명세서",
    "MDC-08": "System Architecture", "MDC-11": "이슈·리스크 관리대장",
}

# 문서 ID → [(판, 날짜, 내용, 작성)] 오래된 것부터
REVISIONS = {
    "MDC-02": [("1.0.0", "2026-12-01", "문서 최초 작성(요구사항 31개, 12-01 팀 결정 반영)", "김형준"),
               ("1.1.0", "2026-12-01", "보완안: 우선순위(Must 23·Should 8)·담당(A~D)·완료 확인 방법, 6개 항목 내용 보완", AUTHOR),
               ("1.1.1", "2026-12-06", "학원 양식으로 옮김. 요구사항마다 우선·담당·완료 확인 방법·보완 줄을 표에 넣음. MDC-022 보완을 실제 구현(계정 분리 + 트리거)으로 바로잡음, 유즈케이스 다이어그램 추가", AUTHOR),
               ("1.1.2", "2026-12-06", "구현 상태 갱신: MDC-003 표준코드 적재·MDC-005 검색 구현", AUTHOR),
               ("1.1.3", "2026-12-06", "구현 상태 갱신: MDC-004 두 판 비교 구현(실제 15,014개)", AUTHOR),
               ("1.1.4", "2026-12-06", "구현 상태 갱신: MDC-024 대시보드 구현", AUTHOR),
               ("1.1.5", "2026-12-06", "구현 상태 갱신: MDC-006·007 입찰 내역서 올리기·병합 구현(실제 1,803)", AUTHOR),
               ("1.1.6", "2026-12-06", "구현 상태 갱신: MDC-010 자동 연결 구현(정답표 단계별 건수와 같음)", AUTHOR),
               ("1.1.7", "2026-12-06", "구현 상태 갱신: MDC-013~016 점검 규칙 구현(실제 17 / 0 / 7 / 31 / 9그룹)", AUTHOR),
               ("1.1.8", "2026-12-06", "MDC-010 업체명 비교 규칙 보완(쉼표·붙임표·소문자·포함, 입찰 후보 1번): ②-2 일치 137 · 다름 12 · 비교 불가 14", AUTHOR),
               ("1.1.9", "2026-12-06", "구현 상태 갱신: MDC-008 품목 마스터 목록·상세 구현", AUTHOR),
               ("1.1.10", "2026-12-06", "구현 상태 갱신: MDC-020 점검 결과 처리·일괄 처리 구현", AUTHOR),
               ("1.1.11", "2026-12-06", "구현 상태 갱신: MDC-012 연결 변경 제안·승인, MDC-002 본인 제안 결재 거부 구현", AUTHOR),
               ("1.1.12", "2026-12-06", "구현 상태 갱신: MDC-020 공고 병합 뒤 자동 연결·재점검", AUTHOR),
               ("1.1.13", "2026-12-06", "구현 상태 갱신: MDC-021 제조사 변경 확인(실제 67건)", AUTHOR),
               ("1.1.14", "2026-12-06", "본문을 팀 공식본 v0.2.0(MDC_PM_001, 12-06 임종서)으로 바꿈: 출처(과업지시서 번호)·MDC-003 ⑤·MDC-027 ⑤ 등. '보완(v1.1.0)' 줄은 '구현 메모'로(실제 구현이 다르거나 더 자세한 점만)", AUTHOR)],
    "MDC-02.1": [("v1.0", "2026-12-02", "초안(md): 요구사항 → 기능 → 화면 → 테이블 → API → 시험", AUTHOR),
                 ("v1.1", "2026-12-06", "학원 양식(xlsx). API ID 열·구현 상태(12-06) 열 추가, ID 자동 검사", AUTHOR),
                 ("v1.2", "2026-12-06", "MDC-005 표준코드 검색 반영(StdSearchTests, STD-006~008)", AUTHOR),
                 ("v1.3", "2026-12-06", "MDC-003 표준코드 적재 반영(StdLoadTests·StdCsvFormatTests, STD-001~004)", AUTHOR),
                 ("v1.4", "2026-12-06", "MDC-004 두 판 비교 반영(StdCompareTests, STD-005)", AUTHOR),
                 ("v1.5", "2026-12-06", "MDC-024 대시보드 반영(DashboardTests, DASH-001·002)", AUTHOR),
                 ("v1.6", "2026-12-06", "MDC-006·007 입찰 내역서 올리기·병합 반영(BidTests, BID-001~004)", AUTHOR),
                 ("v1.7", "2026-12-06", "MDC-010 자동 연결 반영(LinkTests, LINK-001·003·004)", AUTHOR),
                 ("v1.8", "2026-12-06", "MDC-013~016 점검 규칙 반영(CheckTests, CHECK-001~003·007·008)", AUTHOR),
                 ("v1.9", "2026-12-06", "MDC-010 구현 상태에 ②-2 업체명 나눔(137 / 12 / 14) 반영", AUTHOR),
                 ("v1.10", "2026-12-06", "MDC-008 품목 마스터 반영(ItemTests, ITEM-001~003)", AUTHOR),
                 ("v1.11", "2026-12-06", "MDC-020 처리·일괄 처리 반영(HandleTests, CHECK-005·006)", AUTHOR),
                 ("v1.12", "2026-12-06", "MDC-012·002 반영(ProposalTests, REVIEW-001~006)", AUTHOR),
                 ("v1.13", "2026-12-06", "MDC-020 T-07 반영(MergeEventTests, 공고 병합 뒤 자동 재점검)", AUTHOR),
                 ("v1.14", "2026-12-06", "MDC-021 T-25 반영(MakerChangeTests, EXT-001~003)", AUTHOR)],
    "MDC-03": [("v1.0", "2026-12-02", "초안(md): FN-01~31", AUTHOR),
               ("v1.1", "2026-12-06", "학원 양식(xlsx) 대분류·소분류·설명·비고. 요구사항·우선·담당·화면을 비고에", AUTHOR),
               ("v1.2", "2026-12-06", "기준 요구사항을 팀 공식본 v0.2.0으로 표기", AUTHOR)],
    "MDC-04": [("v1.0", "2026-12-02", "초안(md): 개발일 12-02~12-08", AUTHOR),
               ("v1.1", "2026-12-06", "학원 양식(xlsx, 날짜별 간트). 기준일 12-06 실적 반영, 12-04 중간 점검 미달로 개발 12-07~12-09 재계획(팀 확인 필요)", AUTHOR),
               ("v1.2", "2026-12-06", "실적 반영: 2.3 업무 테이블 생성, 3.5 화면 공통 틀, 3.6 표준코드 검색 완료", AUTHOR),
               ("v1.3", "2026-12-06", "실적 반영: 4.2 표준코드 적재(A 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.4", "2026-12-06", "실적 반영: 4.4 두 판 비교(A 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.5", "2026-12-06", "실적 반영: 3.7 대시보드 완료", AUTHOR),
               ("v1.6", "2026-12-06", "실적 반영: 4.3 입찰 내역서 올리기·병합(A 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.7", "2026-12-06", "실적 반영: 5.1 자동 연결(B 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.8", "2026-12-06", "실적 반영: 5.2~5.5 점검 규칙 CHK-001~005(B 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.9", "2026-12-06", "실적 반영: 4.1 발판 데이터(A 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.10", "2026-12-06", "실적 반영: 6.1 품목 마스터 목록·상세(C 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.11", "2026-12-06", "실적 반영: 6.2 점검 결과 처리·일괄 처리(C 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.12", "2026-12-06", "실적 반영: 6.3 연결 변경 제안·승인함(C 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.13", "2026-12-06", "실적 반영: 6.4 자동 재점검(공고 병합 뒤 추가, C 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.14", "2026-12-06", "실적 반영: 4.5 제조사 변경 확인(A 몫을 D가 먼저 구현) 완료", AUTHOR)],
    "MDC-05": [("v1.0", "2026-12-06", "와이어프레임 판: 정보구조도·화면 흐름·화면 11개(번호 설명). 화면이 만들어지면 캡처로 바꿈", AUTHOR),
               ("v1.1", "2026-12-06", "SCR-03 비교 예시 비율을 실제 계산(15,014 / 305,522 = 4.91%)으로 고침", AUTHOR)],
    "MDC-06.1": [("v1.0", "2026-12-02", "초안(md): 17개 테이블", AUTHOR),
                 ("v1.1", "2026-12-06", "학원 양식(xlsx). 열마다 형식·키·NOT NULL·기본값, 실제 V20261202_0900(app_user·audit_log)과 맞춤, PK 이름 <테이블>_id 규칙", AUTHOR),
                 ("v1.2", "2026-12-06", "나머지 15개 테이블을 마이그레이션 V20261206_0110~0115로 반영. std9·rep9는 DB 계산 열, link_proposal에 제안자≠결재자 CHECK 추가", AUTHOR),
                 ("v1.3", "2026-12-06", "std_code에 검색용 계산 열 search_text·is_ended와 인덱스 추가(V20261206_1130)", AUTHOR),
                 ("v1.4", "2026-12-06", "std_compare.company_norm_changed 열, std_code 비교용 인덱스 추가(V20261206_1500). 비교 열 설명을 실제 정의로", AUTHOR),
                 ("v1.5", "2026-12-06", "bid_notice·bid_item·hospital_item 비고에 실제 건수와 병합 규칙", AUTHOR),
                 ("v1.6", "2026-12-06", "bid_item·hospital_item에 company 열(V20261206_1700), item_link 비고에 다시 돌릴 때 규칙과 실제 건수", AUTHOR),
                 ("v1.7", "2026-12-06", "std_code.company_norm 정리 규칙 보완(V20261206_1900, 쉼표·붙임표·소문자), bid_item.company 설명(입찰 후보 1번)", AUTHOR),
                 ("v1.8", "2026-12-06", "maker_change에 company_new·company_old 열(V20261206_2100)", AUTHOR)],
    "MDC-06.2": [("v1.0", "2026-12-06", "학원 양식(pptx). Mermaid ERD: 전체 개요 + 주제영역 6개", AUTHOR),
                 ("v1.1", "2026-12-06", "실제 마이그레이션과 맞춤(13자리 코드 VARCHAR, std_code 검색용 계산 열)", AUTHOR),
                 ("v1.2", "2026-12-06", "std_compare에 company_norm_changed 열 추가(V20261206_1500)", AUTHOR),
                 ("v1.3", "2026-12-06", "bid_item·hospital_item에 company 열 추가(V20261206_1700)", AUTHOR),
                 ("v1.4", "2026-12-06", "maker_change에 company_new·company_old 열 추가(V20261206_2100)", AUTHOR)],
    "MDC-07": [("v1.0", "2026-12-02", "초안(md)", AUTHOR),
               ("v1.1", "2026-12-06", "학원 양식(xlsx). API ID(AUTH·STD·BID·ITEM·LINK·REVIEW·CHECK·EXT·HIST)·화면 ID·처리 로직(AGENTS.md 패키지) 추가, 반영된 API 표시", AUTHOR),
               ("v1.2", "2026-12-06", "표준코드 검색을 StdSearchController로 분리(적재 담당 파일과 나눔), STD-008 상세 API 추가", AUTHOR),
               ("v1.3", "2026-12-06", "표준코드 적재·판 관리 반영(StdVersionController·StdLoadService), STD-004를 POST로", AUTHOR),
               ("v1.4", "2026-12-06", "두 판 비교 반영(STD-005 StdVersionController·StdCompareService, 오류 코드)", AUTHOR),
               ("v1.5", "2026-12-06", "대시보드 반영(DashboardController, DASH-001·002 응답·세는 기준)", AUTHOR),
               ("v1.6", "2026-12-06", "입찰 공고 반영(BID-001~004 BidPageController·BidController·BidUploadService·BidMergeService, 오류 코드)", AUTHOR),
               ("v1.7", "2026-12-06", "자동 연결 반영(LINK-001 동기 실행으로 바꿈·LinkAutoService, LINK-003 현황 화면·LINK-004 현황 API 추가)", AUTHOR),
               ("v1.8", "2026-12-06", "점검 반영(CHECK-001 화면 check/checks.html, CHECK-002·003 응답, CHECK-007 동기 실행으로 바꿈·CheckService, CHECK-008)", AUTHOR),
               ("v1.9", "2026-12-06", "품목 마스터 반영(ITEM-001 화면 조건·탭, ITEM-002 size 빼고 100개 고정·응답, ITEM-003 응답·404)", AUTHOR),
               ("v1.10", "2026-12-06", "점검 결과 처리 반영(CHECK-001·003 거르기 status·urgent, CHECK-005·006 응답·오류)", AUTHOR),
               ("v1.11", "2026-12-06", "연결 변경 제안·승인 반영(REVIEW-001~006 응답·오류·확인 3가지, 화면 폼 경로)", AUTHOR),
               ("v1.12", "2026-12-06", "CHECK-007 자동 실행 때(판 바뀜·공고 병합·승인) 정리", AUTHOR),
               ("v1.13", "2026-12-06", "제조사 변경 반영(EXT-001 화면 조건·탭, EXT-002 응답·오류, EXT-003 지금 상태)", AUTHOR)],
    "MDC-08": [("v1.0", "2026-12-02", "초안(md)", AUTHOR),
               ("v1.1", "2026-12-06", "학원 양식(pptx): 기술 스택·구성도·요청 흐름·개발·배포·시퀀스 3장. DB 계정 분리·트리거·.env 반영", AUTHOR)],
    "MDC-11": [("v1.0", "2026-12-02", "초안(md): 이슈 7·리스크 10·변경 3", AUTHOR),
               ("v1.1", "2026-12-06", "학원 양식(xlsx). 이슈 12(12-02~12-06 추가 5)·리스크 11·변경 요청 6, 등급(가능성×영향)", AUTHOR),
               ("v1.2", "2026-12-06", "이슈 I-13(원본 없는 날짜 5행)·I-14(이름 검색 속도) 추가, 둘 다 해결", AUTHOR),
               ("v1.3", "2026-12-06", "이슈 I-15(판 비교 정의·비율 4.92% → 4.91%) 추가, 해결", AUTHOR),
               ("v1.4", "2026-12-06", "이슈 I-16(공고 전 상태 변경 카드의 세는 기준, B 확인 필요) 추가", AUTHOR),
               ("v1.5", "2026-12-06", "이슈 I-17(공고 병합 규칙, A 확인 필요)·I-18(열 밀린 공고·재입찰 짐작, 해결) 추가", AUTHOR),
               ("v1.6", "2026-12-06", "이슈 I-19(②-2 업체명 비교 정답표 137/12/14 재현 안 됨, B 확인 필요) 추가", AUTHOR),
               ("v1.7", "2026-12-06", "이슈 I-16(공고 전 상태 변경 카드) 해결: 점검 엔진의 우선 검토 표시와 맞춤", AUTHOR),
               ("v1.8", "2026-12-06", "이슈 I-19(②-2 업체명 비교) 해결: 팀 대조 규칙으로 137 / 12 / 14 재현", AUTHOR),
               ("v1.9", "2026-12-06", "이슈 I-20(업체명 포함 판정이 다른 회사를 같다고 볼 수 있음, B 확인 필요) 추가", AUTHOR),
               ("v1.10", "2026-12-06", "변경 CR-07(베이스라인 D 선구현)·CR-08(요구사항 공식본 v0.2.0) 추가, I-12 진행 상황", AUTHOR)],
}


def version(doc_id):
    return REVISIONS[doc_id][-1][0]


def updated(doc_id):
    return REVISIONS[doc_id][-1][1]


# ── xlsx 꾸미기 ──
NAVY = "1F3864"
HEAD_FILL = PatternFill("solid", fgColor="D9E1F2")
SUB_FILL = PatternFill("solid", fgColor="F2F2F2")
MUST_FILL = PatternFill("solid", fgColor="FFFFFF")
SHOULD_FILL = PatternFill("solid", fgColor="FFF2CC")
DONE_FILL = PatternFill("solid", fgColor="E2EFDA")
LATE_FILL = PatternFill("solid", fgColor="FCE4D6")
THIN = Side(style="thin", color="999999")
BOX = Border(left=THIN, right=THIN, top=THIN, bottom=THIN)
FONT = "맑은 고딕"


def f(size=9, bold=False, color="000000"):
    return Font(name=FONT, size=size, bold=bold, color=color)


def wrap(h="left", v="center"):
    return Alignment(horizontal=h, vertical=v, wrap_text=True)


def style_row(ws, row, c1, c2, fill=None, bold=False, size=9, h="left"):
    for c in range(c1, c2 + 1):
        cell = ws.cell(row=row, column=c)
        cell.border = BOX
        cell.font = f(size, bold)
        cell.alignment = wrap(h)
        if fill:
            cell.fill = fill


def widths(ws, ws_widths):
    for i, w in enumerate(ws_widths, start=1):
        ws.column_dimensions[get_column_letter(i)].width = w


def overview_sheet(wb, doc_id, summary_lines, index=0):
    """맨 앞 '개요' 시트: 프로젝트·문서 ID·판·개정 이력·요약"""
    ws = wb.create_sheet("개요", index)
    widths(ws, [16, 12, 14, 70, 12])
    ws["A1"] = f"{DOCS[doc_id]}"
    ws["A1"].font = f(16, True, NAVY)
    ws["A2"] = PROJECT_FULL
    ws["A2"].font = f(10, True)
    ws["A3"] = f"{TEAM} · {HOSPITAL}"
    ws["A3"].font = f(9, color="555555")
    rows = [("문서 ID", doc_id), ("판", version(doc_id)), ("최종 수정일", updated(doc_id)), ("작성", AUTHOR)]
    r = 5
    for k, v in rows:
        ws.cell(row=r, column=1, value=k)
        ws.cell(row=r, column=2, value=v)
        ws.merge_cells(start_row=r, start_column=2, end_row=r, end_column=4)
        style_row(ws, r, 1, 4)
        ws.cell(row=r, column=1).fill = HEAD_FILL
        ws.cell(row=r, column=1).font = f(9, True)
        r += 1
    r += 1
    ws.cell(row=r, column=1, value="요약").font = f(11, True, NAVY)
    r += 1
    for line in summary_lines:
        ws.cell(row=r, column=1, value="· " + line)
        ws.merge_cells(start_row=r, start_column=1, end_row=r, end_column=5)
        ws.cell(row=r, column=1).alignment = wrap()
        ws.cell(row=r, column=1).font = f(9)
        ws.row_dimensions[r].height = 15 * max(1, len(line) // 60 + 1)
        r += 1
    r += 1
    ws.cell(row=r, column=1, value="개정 이력").font = f(11, True, NAVY)
    r += 1
    for i, h in enumerate(["판", "날짜", "작성", "변경 내용"]):
        ws.cell(row=r, column=[1, 2, 3, 4][i], value=h)
    style_row(ws, r, 1, 4, HEAD_FILL, True, h="center")
    r += 1
    for ver, day, what, who in REVISIONS[doc_id]:
        ws.cell(row=r, column=1, value=ver)
        ws.cell(row=r, column=2, value=day)
        ws.cell(row=r, column=3, value=who)
        ws.cell(row=r, column=4, value=what)
        style_row(ws, r, 1, 4)
        ws.row_dimensions[r].height = 15 * max(1, len(what) // 45 + 1)
        r += 1
    ws.sheet_view.showGridLines = False
    return ws


def fit_heights(ws, start, size=9, skip_merged=True):
    """줄바꿈 칸 글자 수로 행 높이 어림(openpyxl은 자동 높이를 못 함)"""
    import math
    merged = {}
    for rng in ws.merged_cells.ranges:
        w = sum((ws.column_dimensions[get_column_letter(c)].width or 8.43) for c in range(rng.min_col, rng.max_col + 1))
        merged[(rng.min_row, rng.min_col)] = None if rng.max_row > rng.min_row else w
    for row in ws.iter_rows(min_row=start):
        lines = 1
        for cell in row:
            if not isinstance(cell.value, str) or not (cell.alignment and cell.alignment.wrap_text):
                continue
            key = (cell.row, cell.column)
            if key in merged:
                if merged[key] is None:
                    continue
                col_w = merged[key]
            else:
                col_w = ws.column_dimensions[get_column_letter(cell.column)].width or 8.43
            need = sum(max(1, math.ceil(sum(1.8 if ord(ch) > 0x2E80 else 1.0 for ch in part) * (size / 9.0) / max(col_w - 1.5, 1)))
                       for part in cell.value.split("\n"))
            lines = max(lines, need)
        ws.row_dimensions[row[0].row].height = round(size * 1.45 * lines + 4, 1)
