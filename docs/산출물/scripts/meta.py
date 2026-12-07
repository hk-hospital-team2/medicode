"""산출물 공통: 문서 ID·개정 이력(판 번호 = 파일 이름에 붙는 판)·xlsx 도우미
문서를 고치면 REVISIONS의 그 문서에 한 줄 더함. 산출물 파일에는 학원 양식에 있는 칸만 쓰고 표지·개요 시트는 넣지 않음
(개정 이력은 요구사항 명세서의 Revision History에만 들어감)"""
import os

from openpyxl.utils import get_column_letter

from data import AUTHOR

OUT_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))   # docs/산출물
# 학원 양식 폴더: 저장소에 올리지 않음(_template/ 은 .gitignore). 다른 곳에 두었으면 MDC_TEMPLATE_DIR 로 지정
TEMPLATE_DIR = os.environ.get("MDC_TEMPLATE_DIR", os.path.join(OUT_DIR, "_template"))
BUILD = os.path.join(OUT_DIR, "_build")

DOCS = {
    "MDC-00": "개발예정 보고서", "MDC-01": "마인드맵",
    "MDC-02": "요구사항 명세서", "MDC-02.1": "요구사항 추적표", "MDC-03": "기능정의서", "MDC-04": "WBS",
    "MDC-05": "화면설계서", "MDC-06.1": "테이블정의서", "MDC-06.2": "테이블 ERD", "MDC-07": "API 명세서",
    "MDC-08": "System Architecture", "MDC-11": "이슈·리스크 관리대장",
    "MDC-06.3": "쿼리테스트", "MDC-12": "통합테스트 결과", "MDC-13": "결과보고서",
}

# 문서 ID → [(판, 날짜, 내용, 작성)] 오래된 것부터
REVISIONS = {
    # 요구사항 명세서는 팀 공식본(MDC_PM_001)의 판 번호를 따른다. 옛 판(1.0.0~1.1.14) 기록은 git 이력에 있음
    "MDC-02": [("0.1.0", "2026-12-01", "문서 최초 작성", "임종서"),
               ("0.2.0", "2026-12-06", "요구사항 수정", "김태경"),
               ("0.3.0", "2026-12-06", "구현 반영(MDC-001·003·010·022·031 구현방안)", "김태경"),
               ("0.4.0", "2026-12-07", "구현 반영(MDC-027 구현방안)", "김태경"),
               ("0.5.0", "2026-12-07", "구현 반영(MDC-009·019 구현방안)", "김태경"),
               ("0.6.0", "2026-12-07", "구현 반영(MDC-003 엑셀 파일 거절·해마다 바뀐 양, MDC-027 직전 수집과 비교)", "김태경")],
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
                 ("v1.14", "2026-12-06", "MDC-021 T-25 반영(MakerChangeTests, EXT-001~003)", AUTHOR),
                 ("v1.15", "2026-12-07", "학원 양식 그대로 정리(표지·개요·추가 시트 뺌, 금융 프로젝트 때와 같은 모양)", AUTHOR),
                 ("v1.16", "2026-12-07", "식약처 공급중단·회수 수집(MDC-027) 구현 반영", AUTHOR),
                 ("v1.17", "2026-12-07", "Should 구현 반영(MDC-009·011·017~019·023·025·026), MDC-001·003·022·028~030 상태와 시험 이름 갱신", AUTHOR),
                 ("v1.18", "2026-12-07", "MDC-003·013·022·024·027 상태와 시험 이름 갱신(PR #31~33)", AUTHOR),
               ("v1.19", "2026-12-07", "구현 상태에 실데이터 검증(통합테스트 12-07) 결과 반영: MDC-005·017·022·023·024·026·027", AUTHOR)],
    "MDC-03": [("v1.0", "2026-12-02", "초안(md): FN-01~31", AUTHOR),
               ("v1.1", "2026-12-06", "학원 양식(xlsx) 대분류·소분류·설명·비고. 요구사항·우선·담당·화면을 비고에", AUTHOR),
               ("v1.2", "2026-12-06", "기준 요구사항을 팀 공식본 v0.2.0으로 표기", AUTHOR),
               ("v1.3", "2026-12-07", "학원 양식 그대로 정리(표지·개요·추가 시트 뺌, 금융 프로젝트 때와 같은 모양)", AUTHOR),
               ("v1.4", "2026-12-07", "FN-09·19·23·25 설명을 구현에 맞춤(CHK-012 실제 61개, 정확도 화면 SCR-07)", AUTHOR),
               ("v1.5", "2026-12-07", "FN-03·13·22·24·27 설명에 PR #31~33 반영", AUTHOR)],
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
               ("v1.14", "2026-12-06", "실적 반영: 4.5 제조사 변경 확인(A 몫을 D가 먼저 구현) 완료", AUTHOR),
               ("v1.15", "2026-12-07", "학원 양식 그대로 정리(표지·개요·추가 시트 뺌, 금융 프로젝트 때와 같은 모양)", AUTHOR),
               ("v1.16", "2026-12-07", "식약처 공급중단·회수 수집(MDC-027) 구현 반영", AUTHOR),
               ("v1.17", "2026-12-07", "실적 반영: 3.5 화면 통일, 3.8 이력·설정, 4.7 연도별 비교, 4.8 적재 다시 실행, 4.9 급여 조회, 5.6 Should 점검·후보, 6.5 CSV, 7.5 정확도 완료", AUTHOR),
               ("v1.18", "2026-12-07", "실적 추가: 3.9 대시보드 식약처·품목 처리 기록, 4.10 해마다 바뀐 양, 4.11 식약처 직전 비교, 5.7 코드 대상 아님 완료", AUTHOR),
               ("v1.19", "2026-12-07", "7.1·7.3·7.4 완료, 7.2 진행(실데이터 통합 12-07, 기능 동결은 12-09)", AUTHOR)],
    "MDC-05": [("v1.0", "2026-12-06", "와이어프레임 판: 정보구조도·화면 흐름·화면 11개(번호 설명). 화면이 만들어지면 캡처로 바꿈", AUTHOR),
               ("v1.1", "2026-12-06", "SCR-03 비교 예시 비율을 실제 계산(15,014 / 305,522 = 4.91%)으로 고침", AUTHOR),
               ("v1.2", "2026-12-07", "학원 양식 그대로 정리(표지·개요·추가 시트 뺌, 금융 프로젝트 때와 같은 모양)", AUTHOR),
               ("v1.3", "2026-12-07", "SCR-02 식약처 공지 품목, SCR-03 해마다 바뀐 양·엑셀 파일 거절, SCR-09 직전 수집과 비교", AUTHOR)],
    "MDC-06.1": [("v1.0", "2026-12-02", "초안(md): 17개 테이블", AUTHOR),
                 ("v1.1", "2026-12-06", "학원 양식(xlsx). 열마다 형식·키·NOT NULL·기본값, 실제 V20261202_0900(app_user·audit_log)과 맞춤, PK 이름 <테이블>_id 규칙", AUTHOR),
                 ("v1.2", "2026-12-06", "나머지 15개 테이블을 마이그레이션 V20261206_0110~0115로 반영. std9·rep9는 DB 계산 열, link_proposal에 제안자≠결재자 CHECK 추가", AUTHOR),
                 ("v1.3", "2026-12-06", "std_code에 검색용 계산 열 search_text·is_ended와 인덱스 추가(V20261206_1130)", AUTHOR),
                 ("v1.4", "2026-12-06", "std_compare.company_norm_changed 열, std_code 비교용 인덱스 추가(V20261206_1500). 비교 열 설명을 실제 정의로", AUTHOR),
                 ("v1.5", "2026-12-06", "bid_notice·bid_item·hospital_item 비고에 실제 건수와 병합 규칙", AUTHOR),
                 ("v1.6", "2026-12-06", "bid_item·hospital_item에 company 열(V20261206_1700), item_link 비고에 다시 돌릴 때 규칙과 실제 건수", AUTHOR),
                 ("v1.7", "2026-12-06", "std_code.company_norm 정리 규칙 보완(V20261206_1900, 쉼표·붙임표·소문자), bid_item.company 설명(입찰 후보 1번)", AUTHOR),
                 ("v1.8", "2026-12-06", "maker_change에 company_new·company_old 열(V20261206_2100)", AUTHOR),
                 ("v1.9", "2026-12-07", "학원 양식 그대로 정리(표지·개요·추가 시트 뺌, 금융 프로젝트 때와 같은 모양)", AUTHOR),
                 ("v1.10", "2026-12-07", "식약처 공급중단·회수 수집(MDC-027) 구현 반영", AUTHOR),
                 ("v1.11", "2026-12-07", "year_list 비고: 지금 코드는 쓰지 않음(연도별 비교는 bid_item에서 계산)", AUTHOR),
                 ("v1.12", "2026-12-07", "mfds_notice에 first_fetch_id 열 추가(V20261207_1500)", AUTHOR)],
    "MDC-06.2": [("v1.0", "2026-12-06", "학원 양식(pptx). Mermaid ERD: 전체 개요 + 주제영역 6개", AUTHOR),
                 ("v1.1", "2026-12-06", "실제 마이그레이션과 맞춤(13자리 코드 VARCHAR, std_code 검색용 계산 열)", AUTHOR),
                 ("v1.2", "2026-12-06", "std_compare에 company_norm_changed 열 추가(V20261206_1500)", AUTHOR),
                 ("v1.3", "2026-12-06", "bid_item·hospital_item에 company 열 추가(V20261206_1700)", AUTHOR),
                 ("v1.4", "2026-12-06", "maker_change에 company_new·company_old 열 추가(V20261206_2100)", AUTHOR),
                 ("v1.5", "2026-12-07", "학원 양식 그대로 정리(표지·개요·추가 시트 뺌, 금융 프로젝트 때와 같은 모양)", AUTHOR),
                 ("v1.6", "2026-12-07", "식약처 공급중단·회수 수집(MDC-027) 구현 반영", AUTHOR),
                 ("v1.7", "2026-12-07", "mfds_notice → mfds_fetch 관계(처음 저장한 수집) 추가", AUTHOR)],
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
               ("v1.13", "2026-12-06", "제조사 변경 반영(EXT-001 화면 조건·탭, EXT-002 응답·오류, EXT-003 지금 상태)", AUTHOR),
               ("v1.14", "2026-12-07", "학원 양식 그대로 정리(표지·개요·추가 시트 뺌, 금융 프로젝트 때와 같은 모양)", AUTHOR),
               ("v1.15", "2026-12-07", "식약처 공급중단·회수 수집(MDC-027) 구현 반영", AUTHOR),
               ("v1.16", "2026-12-07", "BID-005·006 연도별 비교, HIST-001~004(다시 실행은 /api/std/versions/{id}/rerun), ITEM-004·005, LINK-002, CHECK-009~011, REVIEW-007, SET-001~003을 실제 코드로. CHECK-004는 따로 두지 않음 표시", AUTHOR),
               ("v1.17", "2026-12-07", "DASH-001·002 식약처 공지 품목, STD-001·002 해마다 바뀐 양·엑셀 파일 거절(400), ITEM-003 audits, EXT-001 직전 수집과 비교", AUTHOR)],
    "MDC-08": [("v1.0", "2026-12-02", "초안(md)", AUTHOR),
               ("v1.1", "2026-12-06", "학원 양식(pptx): 기술 스택·구성도·요청 흐름·개발·배포·시퀀스 3장. DB 계정 분리·트리거·.env 반영", AUTHOR),
               ("v1.2", "2026-12-07", "학원 양식 그대로 정리(표지·개요·추가 시트 뺌, 금융 프로젝트 때와 같은 모양)", AUTHOR)],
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
               ("v1.10", "2026-12-06", "변경 CR-07(베이스라인 D 선구현)·CR-08(요구사항 공식본 v0.2.0) 추가, I-12 진행 상황", AUTHOR),
               ("v1.11", "2026-12-07", "학원 양식 그대로 정리(표지·개요·추가 시트 뺌, 금융 프로젝트 때와 같은 모양)", AUTHOR),
               ("v1.12", "2026-12-07", "식약처 공급중단·회수 수집(MDC-027) 구현 반영", AUTHOR),
               ("v1.13", "2026-12-07", "이슈 I-21(CHK-012 확인 값 261 → 실제 61)·I-22(year_list 안 씀) 추가, I-06 근거에 팀원 직접 호출 확인", AUTHOR),
               ("v1.14", "2026-12-07", "이슈 I-23(표준코드 2024-10-14 공식 파일 코드 망가짐) 추가", AUTHOR),
               ("v1.15", "2026-12-07", "I-03 해결(1,803개로 다시 셈), I-24 급여 API 미신청·I-25 판 오가면 재발 추가, 결함 시트 BUG-01~04", AUTHOR)],
    "MDC-06.3": [("v1.0", "2026-12-07", "쿼리 23개(제약·핵심 조회·속도), 실데이터 복사본에서 실행", AUTHOR)],
    "MDC-12": [("v1.0", "2026-12-07", "통합테스트 T-01~T-35 실데이터 실행: 통과 34 · 부분 1(팀원 PC), 결함 4건 해결", AUTHOR)],
    "MDC-13": [("v0.1", "2026-12-07", "초안: 학원 결과보고서 양식 12장, 실데이터 화면(집계 부분만), 팀 확인 칸 남김", AUTHOR)]
}


def version(doc_id):
    return REVISIONS[doc_id][-1][0]


def updated(doc_id):
    return REVISIONS[doc_id][-1][1]


# ── xlsx 도우미 ──
def widths(ws, ws_widths):
    for i, w in enumerate(ws_widths, start=1):
        ws.column_dimensions[get_column_letter(i)].width = w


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
