"""MediCode 산출물 공통 데이터 (한 곳에서 고치면 모든 산출물이 같이 바뀜)

정본 순서: 요구사항 팀 공식본 MDC_PM_001 v0.2.0(12-06, v1.0.0 + v1.1.0 보완을 합친 판, src/requirements_v0.2.0.json)
→ v1.1.0 보완안의 우선·담당·확인 방법
→ 이 파일(기능·화면·테이블·API·WBS·이슈). 숫자는 팀이 직접 센 값만 쓴다(근거는 docs 근거 목록 W-xx).
"""
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)                      # docs/산출물
REPO = os.path.dirname(os.path.dirname(ROOT))     # 저장소 루트

PROJECT = "MediCode"
PROJECT_FULL = "MediCode — 병원 약품 품목 마스터 정합성 점검 시스템"
HOSPITAL = "일산병원 공개 자료를 모델로 한 가상 병원"
TEAM = "한경닷컴 IT교육센터 병원 팀프로젝트 2조"
COURSE = "AI와 자바(Spring) 풀스택 과정"
MEMBERS = ["김태경", "김형준", "임종서", "지승현"]   # 가나다순
PERIOD = ("2026-11-23", "2026-12-11")
AUTHOR = "김태경"
REPO_URL = "https://github.com/hk-hospital-team2/medicode"

# 맡은 영역 → 이름 (12-17 역할 분담: 글자 대신 이름으로만 표시)
OWNER_NAME = {"A": "김태경", "B": "김형준", "C": "임종서", "D": "지승현"}
OWNER_ROLE = {"A": "데이터 들여오기", "B": "연결·점검", "C": "처리·승인(+PM)", "D": "공통·화면", "전원": "전원"}


def owner_label(code):
    base, plus = (code.split("+", 1) + [""])[:2]       # "D+김형준" → 역할 D에 실제로 함께한 사람
    if plus and base in OWNER_NAME:
        return f"{owner_label(base)} + {plus}"
    if code in OWNER_NAME:
        return OWNER_NAME[code]
    return code


# ───────────────────────── 요구사항 ─────────────────────────
# 팀 공식본(12-06 #산출물 「요구사항명세서」 스레드, 임종서). v1.0.0 본문에 v1.1.0 보완을 넣고 출처(과업지시서 번호 등)를 더한 판.
# 옛 v1.0.0 본문은 src/requirements_v1.0.0.json 에 그대로 둔다(바뀐 점 비교용)
REQ_BASE = json.load(open(os.path.join(ROOT, "src", "requirements_v0.2.0.json"), encoding="utf-8"))
REQ_BASE_NAME = "팀 공식본 MDC_PM_001 v0.2.0(12-06)"

# v1.1.0 보완안: 번호 → (우선, 담당, 완료 확인 방법)
REQ_V110 = {
    "MDC-001": ("Must", "D", "시연 계정 3개로 로그인, 실패 횟수 초과 시 잠금 안내"),
    "MDC-002": ("Must", "D", "권한 없는 요청이 403이고 감사 이력에 남음. 본인 제안 승인 시도가 거부됨"),
    "MDC-003": ("Must", "A", "2026-08-31판 적재 + 건너뛴 행 = 309,889행. 같은 판을 두 번 넣어도 중복 없음"),
    "MDC-004": ("Must(집계만)", "A", "2025-10-31 → 2026-08-31 변경 건수와 병원 영향 품목 수가 SQL로 직접 센 값과 같음"),
    "MDC-005": ("Must", "D", "알고 있는 보험코드로 검색하면 나옴"),
    "MDC-006": ("Must(정기형)", "A", "2026 정기 본공고 1,615 + 퇴장방지 188행 적재, 오류 행은 행 번호·원인 표시"),
    "MDC-007": ("Must(1,803까지)", "A", "원내코드 기준 1,803개. 추가 공고 병합(→1,859)은 Should"),
    "MDC-008": ("Must", "C", "검색·필터 후 상세에 병원 정보와 심평원 정보가 나란히 보임"),
    "MDC-009": ("Should", "A", "2025→2026: 이어짐 1,646 / 빠짐 129 / 신규 157"),
    "MDC-010": ("Must", "B", "연결 방식별 건수가 정답표와 같음. 업체명이 다른 건은 '확인 필요'로 감"),
    "MDC-011": ("Should", "B", "(Must에서는 MDC-005 검색 + MDC-012 제안으로 대신)"),
    "MDC-012": ("Must", "C", "제안 → 다른 사람 승인 → 현재 연결 변경·이전 연결 보존·재점검이 한 번에 됨. 반려는 사유 필수"),
    "MDC-013": ("Must(CHK-001)", "B", "CHK-001 17건. CHK-002는 일산 0건이라 Should(가상 데이터)"),
    "MDC-014": ("Must", "B", "7건, 그중 공고 전 6건"),
    "MDC-015": ("Must", "B", "31건, 우선 검토 15·전환 중 14·공고 후 2"),
    "MDC-016": ("Must", "B", "9그룹 21개, 그룹 단위 처리"),
    "MDC-017": ("Should", "B", "1건"),
    "MDC-018": ("Should", "B", "일산 0건 → 가상 데이터"),
    "MDC-019": ("Should", "B", "참고 표시. 실제 61건(단위를 맞춰 비교, I-21)"),
    "MDC-020": ("Must", "C", "처리 후 재점검 시 신규·유지·재발·해소가 맞게 나뉨"),
    "MDC-021": ("Must", "A", "2026 정기입찰 제조사 변경 67건 모두 확인"),
    "MDC-022": ("Must", "D", "앱 계정으로 audit_log를 UPDATE·DELETE하면 DB가 거부함"),
    "MDC-023": ("Should", "C", "앞자리 0이 보존된 CSV"),
    "MDC-024": ("Must", "D", "카드 숫자가 SQL로 직접 센 값과 같음"),
    "MDC-025": ("Should(1순위)", "B", "규칙별 정탐·오탐·미탐 표"),
    "MDC-026": ("Should", "A", "품목 하나 조회, 실패 시 '확인할 수 없음'"),
    "MDC-027": ("Must", "A", "수집 → 원내 품목 대조 → 검토 대상 표시. 같은 공고는 한 번만 저장"),
    "MDC-028": ("Must", "전원", "저장소에 비밀값·원본 파일 없음. 화면에 가상 병원·가짜 데이터 표시"),
    "MDC-029": ("Must", "전원", "코드 열이 문자열이고 앞자리 0 보존, 결과마다 기준일 기록"),
    "MDC-030": ("Must", "D", "공통 틀(메뉴·목록·상세)과 상태 색이 모든 화면에서 같음"),
    "MDC-031": ("Must", "D", "4명 PC에서 같은 명령으로 실행되고 GitHub Actions 빌드가 통과함"),
}

# 요구사항 명세서 v0.3.0(구현 반영): 팀 공식본 v0.2.0 본문에서 실제 구현과 다르거나 더 자세해진 '구현방안'만 바꿈.
# 2.요구사항명세서.docx는 팀 공식본 파일(src/요구사항명세서_v0.2.0.docx)을 그대로 두고 아래 칸만 고쳐 만든다
REQ_EDIT = {
    "MDC-001": {"impl": "Spring Security의 서버 세션으로 인증 상태를 관리하고, 비밀번호는 BCrypt로 저장한다.\n"
                        "로그인 시 세션 ID를 변경하고, 실패 횟수는 계정 기준으로 세어 5번 연속 실패하면 10분 동안 로그인을 막는다. 로그인에 성공하면 실패 횟수를 0으로 되돌린다."},
    "MDC-003": {"impl": "Spring Batch 작업이 Apache Commons CSV(cp949)로 파일을 읽어 MyBatis로 std_code_version, std_code에 나눠 저장하고, 실행 기록과 재실행을 남긴다.\n"
                        "코드 열은 문자열(VARCHAR)로 저장하고, 8자리 제품코드는 앞에 0을 붙여 9자리로 맞춘 뒤, 적재가 끝나면 재점검 작업을 이어서 실행한다.\n"
                        "Spring Boot 4.1에서는 프로젝트를 만들 때 \"Spring Batch JDBC\"(spring-boot-starter batch-jdbc)를 고른다. 그래야 실행 기록과 재실행 정보가 DB에 남는다.\n"
                        "실행 기록 테이블(BATCH_*)은 앱 DB 계정이 만들 수 없으므로 Flyway 마이그레이션으로 만든다. 적재 요청은 바로 접수(202)하고 작업은 뒤에서 실행한다.\n"
                        "적재 전에 표준코드 값을 훑어 절반 넘게 뒤 7자리가 0이면(엑셀로 저장해 숫자로 바뀐 파일) 판을 만들지 않고 이유를 돌려준다.\n"
                        "적재가 끝나면 기준일 바로 앞·뒤 판과 비교해 두고, 판 관리 화면에 기준일 순으로 이웃한 판끼리 해마다 바뀐 양을 보여 준다."},
    "MDC-006": {"impl": "Apache POI로 xlsx를 읽고 셀 값을 문자열로 받아 코드 앞자리 0을 보존한다. 머리글 이름으로 열을 찾아 정기형·수시형을 판별한다.\n"
                        "병원 약 목록 CSV도 받는다(머리글: 원내코드 필수, 보험코드·성분명·규격·제형·업체명·입찰그룹·퇴장방지, 열 순서 상관없음). "
                        "UTF-8(BOM 허용)을 먼저 보고 깨지면 cp949로 읽으며, 엑셀과 같은 모양(수시형)으로 바꿔 저장·병합·연결·점검을 그대로 쓴다.\n"
                        "공고와 행은 bid_notice, bid_item에 저장하고 원본 파일명은 따로 보관한다. 파일 종류(.xlsx·.csv)를 먼저 확인하고, 모든 행이 틀린 파일·100MB 넘는 파일은 까닭을 알려 준다."},
    "MDC-009": {"impl": "연도별 목록을 따로 저장하지 않고, 그 해 정기 본공고·퇴장방지 내역서(bid_item)의 오류 없는 행을 원내코드 하나당 한 줄로 고른 뒤"
                        "(같은 해 두 공고에 있으면 게시일이 늦은 공고 값) 원내코드 기준 교집합·차집합 SQL로 비교할 때마다 계산한다.\n"
                        "지난해 공고는 비교에만 쓰고 원내 품목(hospital_item)에 병합하지 않는다(가장 최근 해만 병합)."},
    "MDC-010": {"impl": "현재 기준일 버전으로 단계별 연결 SQL을 차례로 실행하고 결과를 item_link에 저장한다.\n"
                        "기준일이 바뀌면 연결을 다시 계산한다. 승인으로 바뀐 연결은 다시 계산할 때 덮어쓰지 않는다.\n"
                        "②-2 업체명 비교는 (주)·㈜·주식회사·(유)·띄어쓰기·마침표·쉼표·붙임표(-)를 지우고 영문은 소문자로 바꾼 뒤, 한쪽이 다른 쪽을 포함하면 같다고 본다. "
                        "병원 쪽 업체명은 입찰 후보 1번의 제품코드가 보험코드와 같을 때의 입찰선정회사1(수시형은 제약회사)을 쓴다."},
    "MDC-019": {"impl": "병원 규격과 맞는 표준코드 행의 규격·제품명에서 함량을 뽑아 mg·ml·IU·농도(mg/ml)로 바꾼 뒤 같은 종류끼리만 비교한다.\n"
                        "밀리그람·Unit 같은 표기, '/' 뒤 분모 부피, 복합제(250/100MG), 제품명 농도 × 규격 부피도 반영한다. 쉼표는 무시한다."},
    "MDC-022": {"impl": "audit_log 테이블에 INSERT만 허용하고 수정·삭제 API를 두지 않는다.\n"
                        "DB 계정을 둘로 나눈다. 테이블을 만들고 고치는 관리 계정(Flyway 전용)과, 앱이 쓰는 앱 계정(데이터 읽기·쓰기만, DDL·TRUNCATE 불가)이다.\n"
                        "MariaDB 11.8에는 한 테이블만 빼는 권한 문장(DENY)이 없으므로, audit_log에 BEFORE UPDATE·BEFORE DELETE 트리거를 두어 어느 계정이든 수정·삭제를 오류로 거절한다."},
    "MDC-027": {"impl": "스케줄러(@Scheduled)가 매일 정한 시각(기본 06:00)에, 관리자는 [지금 수집] 버튼으로 Spring RestClient가 두 API를 500행씩 끝까지 받아 mfds_notice에 저장한다.\n"
                        "같은 공고는 (종류, 고유 값)으로 한 번만 저장하고, 원문은 raw_json에 그대로 둔다. 하루 2천여 건이라 Spring Batch 대신 한 트랜잭션으로 저장·대조한다.\n"
                        "대조 결과는 점검 결과(EXT-001·002)와 같은 방식(신규·유지·재발·해소)으로 처리 이력을 남기고, 수집할 때마다 mfds_fetch에 성공·실패와 까닭을 남긴다.\n"
                        "공지마다 처음 저장한 수집(first_fetch_id)을 남겨, 마지막 성공 수집을 바로 앞 성공 수집과 비교(받은 행 증감·새 공지·새로 걸린 품목·해소)해 '전날과 비교'로 보여 준다."},
    "MDC-030": {"impl": "로그인하면 업무 화면(/app) 한 장으로 들어간다. 위쪽 탭 14개(점검현황·약품마스터·표준코드 검색·보험코드 연결·점검대상·승인함·입찰 공고·연도별 비교·바깥 변경·판갱신 비교·처리이력·기준판 관리·설정·계정·점검 정확도)를 "
                        "회색 업무형 스타일의 목록 + 아래 상세 양식으로 보여 주고, 데이터는 JavaScript(fetch)가 기존 JSON API에서 받는다. 역할에 없는 탭·버튼은 숨기고 서버가 다시 막는다.\n"
                        "Thymeleaf 화면(공통 조각·app.css)은 그대로 두어 같은 기능을 두 방식으로 쓸 수 있다. 오류는 한글 오류 화면(403·404·4xx·5xx)으로 보여 준다.\n"
                        "실무 손놀림: 점검현황의 '오늘 할 일' 띠, 미처리·우선 검토 많은 규칙부터, 체크해서 한꺼번에 처리, 규칙별 자주 쓰는 근거, Enter 저장 뒤 다음 줄로 이동."},
    "MDC-031": {"impl": "Gradle Wrapper(Java Toolchain 17)로 빌드와 의존성 버전을 맞춘다. JDK를 따로 설치하지 않아도 Gradle이 Java 17을 받아 쓴다.\n"
                        "MariaDB는 Docker Compose(utf8mb4, Asia/Seoul)로 띄우고, 시연 때는 Spring Boot JAR 하나만 실행한다.\n"
                        "비밀값은 .env 한 곳에 두고, 자동 시험은 Testcontainers(MariaDB 11.8)로 실행한다."},
}


# 12-17 산출물 대조 반영: 명세서 숫자를 실제 값으로, 12-08에 더한 기능을 설명에 보탬
def _desc(no, old, new=None, extra=None):
    base = REQ_EDIT.get(no, {}).get("desc") or next(r["desc"] for r in REQ_BASE if r["no"] == no)
    if old:
        assert old in base, (no, old)
        base = base.replace(old, new)
    if extra:
        base = base.rstrip() + "\n" + extra
    REQ_EDIT.setdefault(no, {})["desc"] = base


_desc("MDC-004", "15,014개, 4.92%", "15,014개, 4.91%")
_desc("MDC-019", "(261개, 표기 차이 포함)", "(실데이터 61개, 표기 차이 포함)")
_desc("MDC-024", "문제 건수는 CHK-001·002·003·004·005·006·010의 미처리 건으로 하고, CHK-005는 그룹 수로 센다. (CHK-012 제외)",
      "문제 건수는 CHK-001·002·003·004·005·006·010과 식약처 대조 EXT-001·002의 미처리 건으로 하고, CHK-005는 그룹 수로 센다. (CHK-012 제외)",
      "⑤ 부서장·약사위원회 보고용 1쪽 요약(/reports/summary)을 만든다.")
_desc("MDC-031", "JUnit 5 시험", "JUnit 6 시험")
_desc("MDC-012", None, None, "⑤ 승인 전 확인에 이전·새 코드의 일반명코드를 견준 '같은 성분(참고)'을 함께 보여 주되, 승인을 막지는 않는다.")
_desc("MDC-020", None, None, "⑤ 관리자는 사유를 적어 처리한 결과를 미처리로 되돌릴 수 있고, 목록에 경과 일수를 보여 오래 걸린 것부터 볼 수 있다.")
_desc("MDC-027", None, None, "⑥ 공급중단에 걸린 품목은 일반명코드가 같고 함량만 다른 대체 후보를 화면(/links/alternatives)으로 보여 준다.")
REQ_EDIT.setdefault("MDC-025", {})["impl"] = ("앱 안의 AccuracyService가 정답을 심어 둔 가상 품목(원내코드 ZDEMO-xx)을 현재 판의 실제 코드로 만들어 점검 판정에 넣고, "
                                              "규칙별 정탐·오탐·미탐을 센다. 메모리에서만 계산해 DB는 바뀌지 않고, 결과는 정확도 화면(/checks/accuracy)에서 본다.")


def requirements():
    out = []
    for r in REQ_BASE:
        pri, own, chk = REQ_V110[r["no"]]
        out.append(dict(r, **REQ_EDIT.get(r["no"], {}), priority=pri, owner=own, check=chk))
    return out


def is_must(pri):
    return pri.startswith("Must")


# ───────────────────────── 기능 (기능정의서) ─────────────────────────
# (기능 ID, 대분류, 기능명, 설명, 요구사항, 우선(M/S), 담당, 화면)
FUNCS = [
    ("FN-01", "공통", "로그인·로그아웃·실패 잠금", "아이디·비밀번호로 로그인(서버 세션, BCrypt). 5번 연속 실패 시 10분 잠금하고 남은 시간을 안내. 로그인 성공·실패를 감사 이력에 남김. 회원가입 없음(관리자가 발급)", "MDC-001", "M", "D", "SCR-01"),
    ("FN-02", "공통", "역할 권한·제안자≠승인자", "담당자·승인자·관리자 역할로 메뉴와 기능을 나눔. 서버가 모든 변경 요청에서 역할을 다시 확인하고, 권한 없는 요청은 403 + 감사 기록. 본인 제안은 승인·반려 불가", "MDC-002", "M", "D", "전체"),
    ("FN-03", "기준정보", "표준코드 판 적재", "심평원 표준코드 CSV(cp949, 22열)를 Spring Batch 작업으로 적재. 열 이름·개수가 다르면 중단. 코드 앞자리 0 보존, 기준일별 보관, 같은 판 재적재는 거부. 엑셀로 망가진 파일(표준코드 절반 넘게 뒤 7자리 0)은 적재 전 거절. 끝나면 자동 연결·재점검, 판 관리에 해마다 바뀐 양(이웃한 판끼리)", "MDC-003", "M", "A", "SCR-03"),
    ("FN-04", "기준정보", "두 판 비교 집계", "두 기준일 사이 신규·제거·취소·양도양수 종료·업체명 변경 건수와 비율, 병원 영향 품목 수를 집계. 영향 품목 수를 누르면 품목 목록(빠짐·취소·양도양수 종료·업체 바뀜 먼저, 업체명 표기만 바뀐 것은 뒤로)", "MDC-004", "M", "A", "SCR-03"),
    ("FN-05", "기준정보", "표준코드 검색", "보험코드·표준코드·제품명·업체명 일부로 현재 판을 검색. 결과에 대표코드·품목기준코드·규격·취소일자·양도양수 일자", "MDC-005", "M", "D", "SCR-04"),
    ("FN-06", "병원 목록", "입찰 내역서 업로드·검증", "입찰 내역서(xlsx)를 올려 양식(정기형·수시형)을 판별하고 행마다 검증. 병원 약 목록 CSV(원내코드·보험코드·성분명 등 머리글, UTF-8·cp949)도 받음. 오류 행은 행 번호·원인을 보여 주고 정상 행만 저장", "MDC-006", "M", "A", "SCR-05"),
    ("FN-07", "병원 목록", "공고 병합", "원내코드 기준으로 공고들을 병합(본공고 1,615 + 퇴장방지 188 = 1,803). 값이 다르면 게시일이 늦은 공고 값", "MDC-007", "M", "A", "SCR-05"),
    ("FN-08", "병원 목록", "품목 마스터 조회", "원내코드·보험코드·제품명·성분명 검색과 점검 결과·연결 방식·입찰그룹 거르기. 상세에 병원 정보와 심평원 정보를 나란히", "MDC-008", "M", "C", "SCR-06"),
    ("FN-09", "병원 목록", "연도별 목록 비교", "두 해 정기입찰 목록(본공고 + 퇴장방지)의 이어짐·빠짐·신규 수와 목록, 이어짐 중 보험코드 바뀐 품목(2025→2026 실제 1,646 / 129 / 157, 바뀜 90)", "MDC-009", "S", "A", "SCR-05"),
    ("FN-10", "연결", "보험코드 자동 연결", "① 제품코드 → ②-1 대표코드 가운데 9자리 → ②-2 포장코드 가운데 9자리(업체명 같을 때만) → ③ 연결 없음. 연결 방식을 저장해 이유가 보이게. 승인으로 바뀐 연결(MANUAL)은 덮어쓰지 않음", "MDC-010", "M", "B", "SCR-06"),
    ("FN-11", "연결", "미연결 후보 제시", "성분명·규격으로 후보 점수를 매겨 상위 후보를 보여 줌. 유력(90점 이상)·참고·이름만 비슷으로 표시, 상태가 같으면 지난 계산을 다시 씀", "MDC-011", "S", "B", "SCR-06"),
    ("FN-12", "연결", "연결 변경 제안·승인·반영", "담당자가 새 보험코드와 근거로 제안 → 다른 사람이 승인 전 확인 3가지(9자리·현재 판에 있음·취소/종료 아님) 후 승인 → 한 트랜잭션에서 연결 교체·이전 연결 보존·감사 기록·목록 전체 재점검. 반려는 사유 필수. 같은 품목 동시 제안은 품목 행을 잠가 한 건만, 동시 결재는 409. 승인 전 확인 표에 '같은 성분(참고)'(일반명코드 비교, 막지 않고 안내)", "MDC-012", "M", "C", "SCR-06, SCR-08"),
    ("FN-13", "점검", "CHK-001 형식 오류 / CHK-002 미등록", "'표준코드' 열이 9자리 숫자가 아님(17개) / 9자리인데 현재 판에 없음(일산 0건 → 가상 데이터, Should). CHK-001 탭 [코드 대상 아님 고르기]: 보험코드 없는 품목만 골라 정상(예외)·근거를 채움(처리는 사람이)", "MDC-013", "M", "B", "SCR-07"),
    ("FN-14", "점검", "CHK-003 허가 취소", "연결 제품의 모든 포장이 취소된 품목(7개, 공고 전 6)", "MDC-014", "M", "B", "SCR-07"),
    ("FN-15", "점검", "CHK-004 양도양수 종료·후속 코드", "양도양수 일자가 지난 옛 업체 코드(31개). 후속 코드는 같은 품목기준코드·다른 업체·사용 중 제품에서 고르고, 못 고르면 '확인 필요'", "MDC-015", "M", "B", "SCR-07"),
    ("FN-16", "점검", "CHK-005 중복 후보", "같은 보험코드를 쓰는 원내코드를 그룹으로(9그룹 21개). 그룹 단위 처리", "MDC-016", "M", "B", "SCR-07"),
    ("FN-17", "점검", "CHK-006 원내코드 제품 변경", "공고마다 보험코드가 다른 원내코드(1개)", "MDC-017", "S", "B", "SCR-07"),
    ("FN-18", "점검", "CHK-010 마약 표시", "심평원 마약인데 입찰그룹에 마약 표시 없음(일산 0건 → 가상 데이터)", "MDC-018", "S", "B", "SCR-07"),
    ("FN-19", "점검", "CHK-012 함량 비교(참고)", "병원 규격 함량이 맞는 표준코드 행들의 규격·제품명 함량과 겹치지 않음. mg·ml·IU·농도로 바꿔 같은 종류끼리 비교(실제 61개, 참고만, 대시보드 문제 건수 제외)", "MDC-019", "S", "B", "SCR-07"),
    ("FN-20", "점검", "점검 결과 처리·자동 재점검", "조치 완료 / 정상(예외) + 근거 메모(필수), 체크해서 일괄 처리, 규칙별 자주 쓰는 근거, Enter 저장 뒤 다음 줄. 적재·승인·수집 뒤 자동 재점검해 신규·유지·재발·해소로 나눔(겹치면 최대 3번 다시 함). 경과 일수·오래 걸린 것부터, 관리자는 사유를 적고 미처리로 되돌림", "MDC-020", "M", "C", "SCR-07"),
    ("FN-21", "바깥 변경", "제조사 변경 확인", "제조사 변경 안내 파일을 올려 건별로 '변경 전 코드가 병원 목록에 있음 / 변경 후 코드가 입찰 후보에 있음' 판정(67건)", "MDC-021", "M", "A", "SCR-09"),
    ("FN-22", "공통", "변경·감사 이력", "처리·제안·승인·반려·반영·재점검·적재·로그인·권한 거부를 기록. 조회만(수정·삭제 없음), DB 트리거로 수정·삭제 거절. 품목 상세 이력 탭에 그 품목의 처리 기록(최근 50건)", "MDC-022", "M", "D", "SCR-10"),
    ("FN-23", "병원 목록", "CSV 내보내기", "품목 마스터·점검 결과는 화면과 같은 조건, 연결 변경(승인된 제안)은 상태별로 UTF-8(BOM) CSV. 코드 앞자리 0 보존, 엑셀 수식 실행 막기, 내려받기 감사 기록", "MDC-023", "S", "C", "SCR-06"),
    ("FN-24", "공통", "대시보드", "카드 5개(원내코드 수·공식 코드 연결률·공고 전 상태 변경·미처리 검토 대상·승인 대기), 규칙별 카드, 최근 재점검, 식약처 공지에 걸린 품목(수·최근 10건, 사유·일자). 업무 화면 점검현황의 '오늘 할 일' 띠(우선 검토·그 밖의 미처리·제조사 변경 연결 필요·승인 대기·식약처 수집 실패), 누르면 그 목록. 부서장·약사위원회 보고용 1쪽 요약(인쇄, 결재란)", "MDC-024", "M", "D", "SCR-02"),
    ("FN-25", "점검", "점검 정확도 측정", "가상 정답 데이터로 규칙별 정탐·오탐·미탐·정밀도·재현율 표(점검 판정과 같은 코드, DB는 안 바뀜)", "MDC-025", "S", "B", "SCR-07"),
    ("FN-26", "바깥 변경", "급여 여부 조회", "심평원 약가기준정보 API로 품목 하나 조회, 실패 시 '확인할 수 없음'", "MDC-026", "S", "A", "SCR-06"),
    ("FN-27", "바깥 변경", "식약처 공급중단·회수 수집", "공급중단·회수 API를 받아 같은 공고는 한 번만 저장하고 원내 품목과 대조해 EXT 검토 대상으로. [지금 수집] 버튼 허용. 직전 수집과 비교(받은 행 증감·새 공지·새로 걸린 품목·해소). 공급중단 품목은 대체 후보 화면(일반명코드 같음·함량만 다름)으로 바로 감", "MDC-027", "M", "A", "SCR-09"),
    ("FN-28", "공통", "데이터 보호·표기", "'일산병원 공개 자료를 모델로 한 가상 병원' 표기, 시연용 데이터 표시, 비밀값 .env·원본 data/raw/ 저장소 제외", "MDC-028", "M", "전원", "전체"),
    ("FN-29", "공통", "코드 보존·원본 불변·기준일", "코드는 문자열(앞자리 0 보존), 공고·표준코드 원본은 고치지 않음, 결과마다 기준 판 기록", "MDC-029", "M", "전원", "전체"),
    ("FN-30", "공통", "화면 공통 틀", "위 띠(가상 병원 표기·사용자·기준일) · 왼쪽 메뉴 · 가운데 목록 · 오른쪽 상세, 상태 색 통일. 로그인 뒤 업무 화면(/app): 위쪽 탭 14개 + 목록·아래 상세, 회색 업무형 스타일. 한글 오류 화면(403·404·4xx·5xx)", "MDC-030", "M", "D", "전체, SCR-12"),
    ("FN-31", "공통", "실행 환경", "./gradlew bootRun 한 줄로 DB(Docker)와 앱 실행, Flyway 자동 적용, GitHub Actions 빌드·시험", "MDC-031", "M", "D", "—"),
]

# ───────────────────────── 화면 (화면설계서) ─────────────────────────
# 각 화면: id, name, roles, funcs, pri, owner, url, menu(왼쪽 메뉴 강조), filters, columns, detail(상세 칸), buttons, notes(번호 설명)
SCREENS = [
    dict(id="SCR-01", name="로그인", roles="전원", funcs="FN-01", pri="M", owner="D", url="GET /login", layout="login",
         notes=["가상 병원 표기와 시스템 이름", "아이디·비밀번호 입력, [로그인]", "실패하면 남은 횟수, 잠기면 남은 시간 안내", "회원가입 없음(관리자가 계정 발급)"]),
    dict(id="SCR-02", name="대시보드", roles="전원", funcs="FN-24", pri="M", owner="D", url="GET /", layout="dashboard", menu="대시보드",
         cards=["원내코드 수", "공식 코드 연결률", "공고 전 상태 변경", "미처리 검토 대상", "승인 대기"],
         notes=["카드 5개: 숫자는 SQL로 직접 센 값", "규칙별 카드: 건수·미처리·우선 검토·처리율, 누르면 점검 결과(SCR-07) 해당 탭", "최근 재점검: 계기·시각·기준일·신규/유지/재발/해소", "식약처 공지에 걸린 품목: 수와 최근 10건(공지 일자·구분·사유·우선 검토)", "문제 건수에서 CHK-012(참고)는 뺌", "[보고용 요약]: 부서장·약사위원회용 1쪽 인쇄"]),
    dict(id="SCR-03", name="표준코드 판 관리", roles="관리자", funcs="FN-03, FN-04", pri="M", owner="A", url="GET /std/versions", menu="표준코드 판 관리",
         filters=["[파일 올리기]", "기준일"], columns=["기준일", "행 수", "건너뛴 행", "현재 판", "적재 시각"],
         detail=["두 판 고르기", "신규 / 제거 / 취소", "양도양수 종료 / 업체명 변경", "변경 비율", "병원 영향 품목 수"], buttons=["비교", "현재 판으로"],
         notes=["CSV 올리기 → 열 이름·개수 확인 → 적재 진행(작업 기록)", "판 목록과 현재 판 표시", "두 판 비교 집계(예: 2025-10-31 → 2026-08-31 15,014개, 4.91%)", "해마다 바뀐 양: 기준일 순으로 이웃한 판끼리, 비교 없으면 [이 두 판 비교]", "같은 기준일을 다시 올리면 거부(409), 엑셀로 망가진 파일은 거부(400, 이유)"]),
    dict(id="SCR-04", name="표준코드 검색", roles="전원", funcs="FN-05", pri="M", owner="D", url="GET /std/search", menu="표준코드 검색",
         filters=["보험코드·표준코드·제품명·업체명"], columns=["표준코드", "제품코드", "제품명", "업체명", "규격"],
         detail=["대표코드", "품목기준코드", "약품규격", "취소일자", "양도양수 일자"], buttons=[],
         notes=["코드 또는 이름 일부로 검색(현재 판)", "결과 목록 100건씩", "선택한 행의 심평원 정보", "결과 없으면 안내 문구"]),
    dict(id="SCR-05", name="입찰 공고 관리", roles="담당자·관리자", funcs="FN-06, FN-07, (FN-09)", pri="M", owner="A", url="GET /bids", menu="입찰 공고 관리",
         filters=["[내역서 올리기]", "연도"], columns=["공고 번호", "게시일", "종류", "행 수", "오류 행"],
         detail=["양식(정기형/수시형)", "오류 행: 행 번호·원인", "병합 결과(원내코드 수)", "공고별 새 원내코드 수"], buttons=["병합", "연도별 비교(S)"],
         notes=["xlsx 올리기 → 양식 자동 판별", "오류 행은 행 번호·원인 표시, 정상 행만 저장", "[병합] → 1,615 + 188 = 1,803", "(Should) 연도별 비교: 이어짐 1,646 · 빠짐 129 · 신규 157"]),
    dict(id="SCR-06", name="품목 마스터", roles="전원(제안은 담당자)", funcs="FN-08, FN-10, FN-12, (FN-11, FN-23, FN-26)", pri="M", owner="임종서(목록·상세), 김형준(연결 탭)", url="GET /items", menu="품목 마스터",
         filters=["원내코드·보험코드·제품명", "점검 결과", "연결 방식", "입찰그룹"], columns=["원내코드", "보험코드", "성분명", "규격", "연결 방식", "검토"],
         detail=["탭: 기본 | 연결 | 점검 | 이력", "병원 입찰 정보 ↔ 심평원 정보", "현재 연결·연결 방식", "이전 연결(폐기) 이력"], buttons=["연결 변경 제안", "CSV(S)", "급여 조회(S)"],
         notes=["검색·거르기 → 목록(100건씩)", "상세 탭 4개: 병원 정보와 심평원 정보를 나란히", "연결 방식(①·②-1·②-2·확인 필요·없음·승인)이 보임", "[연결 변경 제안] → 새 보험코드 + 근거 → 승인함(SCR-08)"]),
    dict(id="SCR-07", name="점검 결과", roles="담당자(처리)·승인자(조회)·관리자", funcs="FN-13 ~ FN-20", pri="M", owner="김형준(규칙), 임종서(처리)", url="GET /checks?rule=", menu="점검 결과",
         filters=["규칙 탭: CHK-001 … EXT-002", "상태", "우선 검토"], columns=["원내코드", "규칙", "원인 값", "우선", "재점검", "상태"],
         detail=["원인 값·기준일", "후속 코드 근거(CHK-004)", "처리: 조치 완료 / 정상(예외)", "근거 메모(필수)"], buttons=["저장", "일괄 처리", "후속 코드로 제안"],
         notes=["규칙별 탭과 거르기", "목록: 신규·유지·재발·해소 표시, 우선 검토는 빨강", "처리 상태 + 근거 메모(필수), 여러 건 일괄 처리", "CHK-005는 그룹 단위, CHK-004는 후속 코드로 바로 제안", "공급중단(EXT-001) 품목 → 대체 후보 화면"]),
    dict(id="SCR-08", name="승인함", roles="승인자·관리자", funcs="FN-12", pri="M", owner="C", url="GET /approvals", menu="승인함",
         filters=["상태: 대기"], columns=["제안자", "원내코드", "이전 코드", "새 코드", "제안 시각"],
         detail=["근거", "승인 전 확인 3가지(통과/실패)", "새 코드의 심평원 정보", "승인 직후 재점검 결과"], buttons=["승인", "반려(사유)"],
         notes=["대기 제안 목록", "승인 전 확인 3가지: 9자리 / 현재 판에 있음 / 취소·종료 아님 + 같은 성분(참고)", "본인 제안은 버튼 없음, 서버도 403", "승인 → 연결 교체·이전 연결 보존·재점검을 한 번에"]),
    dict(id="SCR-09", name="바깥 변경 확인", roles="담당자·관리자(승인자 조회)", funcs="FN-21, FN-27", pri="M", owner="A", url="GET /external", menu="바깥 변경 확인",
         filters=["탭: 제조사 변경 | 식약처", "[안내 파일 올리기]"], columns=["변경 전 코드", "변경 후 코드", "제품명", "병원 목록", "입찰 후보"],
         detail=["마지막 수집 시각", "수집 건수", "원내 품목에 걸린 건", "→ 점검 결과 EXT 탭"], buttons=["지금 수집"],
         notes=["제조사 변경 안내 파일 → 건별 판정(2026 정기입찰 67건)", "판정: 병원 목록에 있음 / 입찰 후보에 있음", "식약처: 마지막 수집 시각, [지금 수집](관리자)", "직전 수집과 비교: 받은 행 증감·새 공지·새로 걸린 품목, 이번에 새로 생긴 공지 목록", "원내 품목에 걸린 건은 점검 결과 EXT-001·002로"]),
    dict(id="SCR-10", name="이력·작업 기록", roles="관리자(전체), 담당자·승인자(조회)", funcs="FN-22", pri="M", owner="D", url="GET /history", menu="이력·작업 기록",
         filters=["사용자", "동작", "기간"], columns=["시각", "사용자", "역할", "동작", "대상", "IP"],
         detail=["근거·바뀐 값", "작업 기록: 시작·끝·건수", "성공 여부"], buttons=["다시 실행(관리자)"],
         notes=["감사 이력: 누가·역할·언제·무엇을·근거", "조회만(수정·삭제 버튼 없음, DB도 거절)", "작업 기록: 적재·병합·연결·재점검·수집", "관리자는 실패한 작업 [다시 실행]"]),
    dict(id="SCR-11", name="설정·계정 (Should)", roles="관리자", funcs="(MDC-002 ④)", pri="S", owner="D", url="GET /settings", menu="설정",
         filters=["설정 | 계정"], columns=["설정 키", "값", "바꾼 사람", "바꾼 시각"],
         detail=["로그인 잠금 횟수·시간", "식약처 수집 시각", "계정 발급·잠금 풀기"], buttons=["저장"],
         notes=["잠금 횟수·시간(기본 5회·10분)", "식약처 수집 시각(기본 06:00)", "계정 발급·잠금 풀기", "바꾼 내용은 감사 이력에"]),
    # 12-07~08 임종서 업무형 화면. 로그인 뒤 첫 화면. SCR-02~11 기능을 탭 하나씩으로 모음(같은 JSON API를 씀)
    dict(id="SCR-12", name="업무 화면(/app)", roles="전원(탭·버튼은 역할별)", funcs="FN-01~FN-27 (SCR-02~11과 같은 기능)", pri="M", owner="임종서", url="GET /app", layout="app", menu="업무 화면",
         tabs=["점검현황", "약품마스터", "표준코드 검색", "보험코드 연결", "점검대상", "승인함", "입찰 공고", "연도별 비교",
               "바깥 변경", "판갱신 비교", "처리이력", "기준판 관리", "설정·계정", "점검 정확도"],
         columns=["원내코드", "보험코드", "성분명", "규칙", "우선", "상태"],
         detail=["상세 양식(선택한 줄)", "상세 탭: 기본 | 연결 | 점검 | 이력", "처리: 조치 완료 / 정상(예외) + 근거", "자주 쓰는 근거"], buttons=["저장(Enter)", "일괄 처리", "연결 변경 제안"],
         notes=["위쪽 탭 14개: 화면 하나에서 탭으로 오감. 역할에 없는 탭·버튼은 숨기고 서버가 다시 막음(403)",
                "점검현황: '오늘 할 일' 띠(우선 검토·그 밖의 미처리·제조사 변경 연결 필요·승인 대기·식약처 수집 실패), 누르면 그 목록",
                "목록(회색 업무형 표): 미처리·우선 검토 많은 규칙부터, 체크해서 한꺼번에 처리, 시연용 데이터 표시",
                "아래 상세 양식: 규칙별 자주 쓰는 근거, Enter 저장 뒤 다음 줄로. 제조사 변경 줄을 두 번 누르면 연결 변경 제안을 채워 엶"]),
]

MENU = [("대시보드", "SPA"), ("품목 마스터", "SPA"), ("점검 결과", "SPA"), ("승인함", "PA"), ("입찰 공고 관리", "SA"),
        ("바깥 변경 확인", "SPA"), ("표준코드 검색", "SPA"), ("표준코드 판 관리", "A"), ("이력·작업 기록", "SPA"), ("설정", "A")]

# ───────────────────────── 테이블 (테이블정의서·ERD) ─────────────────────────
# 열: (이름, 형식, 키, NOT NULL, 기본값, 설명)
PK = lambda n: (n, "BIGINT", "PK", "NOT NULL", "AUTO_INCREMENT", "일련번호")
TABLES = [
    dict(name="app_user", area="사용자·기록", comment="사용자 계정·역할·잠금 (V20261202_0900, 반영됨)", req="MDC-001·002", owner="D", built="V20261202_0900", cols=[
        PK("user_id"),
        ("login_id", "VARCHAR(50)", "UK", "NOT NULL", "", "로그인 아이디"),
        ("display_name", "VARCHAR(50)", "", "NOT NULL", "", "표시 이름(시연 계정은 가명)"),
        ("password_hash", "VARCHAR(100)", "", "NOT NULL", "", "BCrypt 해시"),
        ("role", "VARCHAR(20)", "", "NOT NULL", "", "STAFF 담당자 / APPROVER 승인자 / ADMIN 관리자 (CHECK)"),
        ("enabled", "BOOLEAN", "", "NOT NULL", "TRUE", "사용 여부"),
        ("failed_count", "INT", "", "NOT NULL", "0", "연속 로그인 실패 횟수"),
        ("locked_until", "DATETIME", "", "", "", "잠금 끝 시각"),
        ("created_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "만든 시각")],
         notes="CHECK role IN ('STAFF','APPROVER','ADMIN')"),
    dict(name="audit_log", area="사용자·기록", comment="변경·감사 이력, 추가만 (V20261202_0900, 반영됨)", req="MDC-022", owner="D", built="V20261202_0900", cols=[
        PK("audit_id"),
        ("occurred_at", "DATETIME(3)", "", "NOT NULL", "CURRENT_TIMESTAMP(3)", "발생 시각(밀리초)"),
        ("actor_login", "VARCHAR(50)", "", "", "", "작업한 사람 로그인 아이디"),
        ("actor_role", "VARCHAR(20)", "", "", "", "작업한 사람 역할"),
        ("action", "VARCHAR(50)", "", "NOT NULL", "", "LOGIN_SUCCESS, LOGIN_FAIL, FORBIDDEN, RESULT_HANDLE, PROPOSE, APPROVE, REJECT, LINK_APPLY, RECHECK, STD_LOAD 등"),
        ("target_type", "VARCHAR(50)", "IDX", "", "", "대상 종류"),
        ("target_id", "VARCHAR(100)", "IDX", "", "", "대상 ID"),
        ("detail", "TEXT", "", "", "", "근거·바뀐 값"),
        ("client_ip", "VARCHAR(45)", "", "", "", "요청 IP")],
         notes="IDX ix_audit_target(target_type, target_id), ix_audit_time(occurred_at). 트리거 trg_audit_log_no_update·no_delete가 UPDATE·DELETE 거절"),
    dict(name="std_code_version", area="기준정보", comment="표준코드 판(기준일)", req="MDC-003", owner="A", built="V20261206_0110", cols=[
        PK("version_id"),
        ("base_date", "DATE", "UK", "NOT NULL", "", "기준일(예: 2026-08-31)"),
        ("file_name", "VARCHAR(200)", "", "NOT NULL", "", "원본 파일 이름"),
        ("row_count", "INT", "", "NOT NULL", "0", "적재 행 수"),
        ("skipped_count", "INT", "", "NOT NULL", "0", "건너뛴 행 수"),
        ("is_current", "BOOLEAN", "", "NOT NULL", "FALSE", "현재 판(하나만 TRUE)"),
        ("loaded_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "적재 시각"),
        ("loaded_by", "BIGINT", "FK", "", "", "적재한 사람 → app_user")]),
    dict(name="std_code", area="기준정보", comment="표준코드 포장 행(판별, 원본 불변)", req="MDC-003·005", owner="A", built="V20261206_0110·1130", cols=[
        PK("std_id"),
        ("version_id", "BIGINT", "FK", "NOT NULL", "", "→ std_code_version"),
        ("std_code", "VARCHAR(13)", "IDX", "NOT NULL", "", "표준코드(포장 단위)"),
        ("rep_code", "VARCHAR(13)", "", "", "", "대표코드"),
        ("product_code", "CHAR(9)", "IDX", "", "", "제품코드(개정후), 8자리는 앞에 0"),
        ("std9", "CHAR(9)", "IDX", "", "AS SUBSTRING(std_code,4,9)", "표준코드 4~12번째 자리(DB 계산 열, 넣지 않음)"),
        ("rep9", "CHAR(9)", "IDX", "", "AS SUBSTRING(rep_code,4,9)", "대표코드 4~12번째 자리(DB 계산 열, 넣지 않음)"),
        ("item_seq", "VARCHAR(9)", "IDX", "", "", "품목기준코드(식약처 대조 키)"),
        ("product_name", "VARCHAR(300)", "IDX", "NOT NULL", "", "한글 상품명"),
        ("company", "VARCHAR(100)", "", "", "", "업체명"),
        ("company_norm", "VARCHAR(100)", "", "", "", "업체명 정리값((주)·㈜·주식회사·(유)·띄어쓰기·마침표·쉼표·붙임표 제거, 영문 소문자. V20261206_1900)"),
        ("spec", "VARCHAR(200)", "", "", "", "약품규격"),
        ("special_class", "VARCHAR(20)", "", "", "", "특수관리약품구분(마약 등)"),
        ("cancel_date", "DATE", "", "", "", "취소일자"),
        ("transfer_end_date", "DATE", "", "", "", "양도양수 종료일자(9999-12-31은 NULL)"),
        ("raw_line", "TEXT", "", "NOT NULL", "", "원래 CSV 줄(보존)"),
        ("search_text", "VARCHAR(502)", "IDX", "", "AS CONCAT_WS(' ', product_name, company, company_norm)", "이름 검색용(DB 계산 열, 넣지 않음)"),
        ("is_ended", "BOOLEAN", "IDX", "", "AS (cancel_date IS NOT NULL OR transfer_end_date IS NOT NULL)", "취소·양도양수 종료(DB 계산 열, 목록에서 뒤로)"),
        ("gnl_code", "CHAR(9)", "IDX", "", "AS (raw_line 13번째 칸, 9자리일 때)", "일반명코드(DB 계산 열, 대체 후보 찾기. V20261208_0410)")],
         notes="IDX (version_id, product_code), (version_id, rep9), (version_id, std9), (version_id, item_seq), (version_id, product_name), (version_id, is_ended, search_text), (version_id, std_code, cancel_date, transfer_end_date, company, company_norm), ix_std_gnl (version_id, gnl_code). UK (version_id, std_code). 이름 검색 31만 행 3.7초 → 0.1초(V20261206_1130), 판 비교 13.6초 → 2.4초(V20261206_1500), 대체 후보 3.4초 → 0.1초(V20261208_0410). 제품명의 &nbsp; 등 HTML 문자는 V20261208_1100에서 정리"),
    dict(name="std_compare", area="기준정보", comment="두 판 비교 집계", req="MDC-004", owner="A", built="V20261206_0110·1500", cols=[
        PK("compare_id"),
        ("from_version_id", "BIGINT", "FK", "NOT NULL", "", "이전 판 → std_code_version"),
        ("to_version_id", "BIGINT", "FK", "NOT NULL", "", "새 판 → std_code_version"),
        ("added", "INT", "", "NOT NULL", "0", "신규 등록"),
        ("removed", "INT", "", "NOT NULL", "0", "파일에서 제거"),
        ("cancelled", "INT", "", "NOT NULL", "0", "새로 허가 취소"),
        ("transfer_ended", "INT", "", "NOT NULL", "0", "새로 양도양수 종료"),
        ("company_changed", "INT", "", "NOT NULL", "0", "업체명 표기 변경"),
        ("company_norm_changed", "INT", "", "NOT NULL", "0", "실제 업체 변경"),
        ("changed_total", "INT", "", "NOT NULL", "0", "바뀐 코드(중복 없이)"),
        ("changed_ratio", "DECIMAL(5,2)", "", "NOT NULL", "0", "바뀐 비율(%, 이전 판 행 수 대비)"),
        ("hospital_affected", "INT", "", "NOT NULL", "0", "영향 받은 원내 품목 수"),
        ("created_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "집계 시각(다시 비교하면 덮어씀)")],
         notes="UK (from_version_id, to_version_id). 취소·양도양수 종료·업체명은 두 판에 모두 있는 코드끼리 비교, 바뀐 코드 = 셋 중 하나라도 해당. 실제 업체 변경 = (주)·공백 등 표기 차이를 빼고도 다른 것. 병원 영향 = 지금 연결된 원내 품목 중 연결 코드가 제거·변경된 품목. 2025-10-31 → 2026-08-31: 바뀐 코드 15,014(4.91%), 신규 4,484, 제거 117, 취소 3,019, 양도양수 종료 745, 업체명 11,488(실제 업체 876, 업체명 정리 규칙 보완 I-19 뒤)"),
    dict(name="bid_notice", area="병원 목록", comment="입찰 공고", req="MDC-006", owner="A", built="V20261206_0111", cols=[
        PK("notice_id"),
        ("notice_no", "VARCHAR(10)", "UK", "NOT NULL", "", "게시판 글 번호"),
        ("posted_date", "DATE", "", "NOT NULL", "", "게시일"),
        ("kind", "VARCHAR(10)", "", "NOT NULL", "", "REGULAR 정기 본공고 / EXIT 퇴장방지 / REBID 재입찰 / ADD 추가"),
        ("form_type", "VARCHAR(10)", "", "NOT NULL", "", "REGULAR 정기형 / ADHOC 수시형(양식 판별)"),
        ("bid_year", "SMALLINT", "", "NOT NULL", "", "입찰 연도"),
        ("file_name", "VARCHAR(200)", "", "NOT NULL", "", "원본 파일 이름"),
        ("row_count", "INT", "", "NOT NULL", "0", "행 수"),
        ("error_count", "INT", "", "NOT NULL", "0", "오류 행 수"),
        ("uploaded_by", "BIGINT", "FK", "", "", "올린 사람 → app_user"),
        ("uploaded_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "올린 시각")],
          notes="2026: 정기 본공고 11449(1,615행)·퇴장방지 11450(188행)은 둘 다 2026-04-21 게시. 재입찰 3건·추가 공고 14건 포함 19건"),
    dict(name="bid_item", area="병원 목록", comment="공고의 품목 행(원본 불변)", req="MDC-006·010·017", owner="A", built="V20261206_0111·1700", cols=[
        PK("bid_item_id"),
        ("notice_id", "BIGINT", "FK", "NOT NULL", "", "→ bid_notice"),
        ("row_no", "INT", "", "NOT NULL", "", "엑셀 행 번호(오류 안내용)"),
        ("hosp_code", "VARCHAR(12)", "IDX", "", "", "원내코드"),
        ("ins_code_raw", "VARCHAR(20)", "", "", "", "'표준코드' 열 원본 값"),
        ("ins_code", "CHAR(9)", "IDX", "", "", "9자리로 맞춘 보험코드(아니면 NULL)"),
        ("ingredient", "VARCHAR(300)", "", "", "", "성분명"),
        ("spec", "VARCHAR(200)", "", "", "", "규격"),
        ("form", "VARCHAR(50)", "", "", "", "제형"),
        ("bid_group", "VARCHAR(100)", "", "", "", "입찰그룹명(마약 표시 확인)"),
        ("is_exit_prevent", "BOOLEAN", "", "NOT NULL", "FALSE", "퇴장방지 의약품"),
        ("cand_codes", "VARCHAR(100)", "", "", "", "입찰 후보 제품코드(쉼표로, 최대 5개)"),
        ("company", "VARCHAR(100)", "", "", "", "병원 쪽 업체명(정기형: 후보 1번이 이 코드일 때 입찰선정회사1, 수시형: 제약회사)"),
        ("error_reason", "VARCHAR(200)", "", "", "", "오류 행이면 원인(정상 행만 병합)")],
         notes="UK (notice_id, row_no). 열은 머리글 이름으로 찾음(11868처럼 열이 한 칸 밀린 파일 대비). 11449의 보험코드 17행('없음' 16 등)은 ins_code NULL로 두고 CHK-001이 찾음"),
    dict(name="hospital_item", area="병원 목록", comment="원내코드 기준 병합 품목", req="MDC-007·008·010", owner="A", built="V20261206_0111·1700", cols=[
        PK("item_id"),
        ("hosp_code", "VARCHAR(12)", "UK", "NOT NULL", "", "원내코드"),
        ("first_notice_id", "BIGINT", "FK", "NOT NULL", "", "처음 나온 공고 → bid_notice"),
        ("appear_count", "INT", "", "NOT NULL", "1", "등장 횟수"),
        ("ins_code", "CHAR(9)", "IDX", "", "", "대표 보험코드(게시일이 늦은 공고 값)"),
        ("ingredient", "VARCHAR(300)", "", "", "", "성분명"),
        ("spec", "VARCHAR(200)", "", "", "", "규격"),
        ("form", "VARCHAR(50)", "", "", "", "제형"),
        ("bid_group", "VARCHAR(100)", "", "", "", "입찰그룹명"),
        ("company", "VARCHAR(100)", "", "", "", "병원 쪽 업체명(보험코드와 같은 공고 행 값, ②-2 비교용)"),
        ("is_exit_prevent", "BOOLEAN", "", "NOT NULL", "FALSE", "퇴장방지"),
        ("is_demo", "BOOLEAN", "", "NOT NULL", "FALSE", "가상(시연용) 품목이면 TRUE"),
        ("merged_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "병합 시각")],
          notes="병합 규칙: 공고를 게시일 순으로 읽어 늦은 공고 값을 씀. 그 공고 양식에 없는 값(수시형의 제형 등)은 앞 값을 두고, 퇴장방지는 한 번이라도 있으면 TRUE. 2026 정기 2건 1,803개, 공고 19건 1,859개(추가 공고가 새로 더한 56개)"),
    dict(name="item_link", area="연결", comment="원내 품목 ↔ 표준코드 연결(현재 + 폐기 보존)", req="MDC-010·012", owner="B", built="V20261206_0114", cols=[
        PK("link_id"),
        ("item_id", "BIGINT", "FK", "NOT NULL", "", "→ hospital_item"),
        ("version_id", "BIGINT", "FK", "NOT NULL", "", "판정한 판 → std_code_version"),
        ("ins_code", "CHAR(9)", "", "", "", "연결한 9자리"),
        ("link_method", "VARCHAR(12)", "", "NOT NULL", "", "PRODUCT ① / REP ②-1 / PACK_OK ②-2 업체명 일치 / PACK_CHECK 확인 필요 / NONE ③ / MANUAL 승인"),
        ("rep_code", "VARCHAR(13)", "", "", "", "연결된 대표코드"),
        ("item_seq", "VARCHAR(9)", "", "", "", "연결된 품목기준코드"),
        ("is_current", "BOOLEAN", "", "NOT NULL", "TRUE", "지금 쓰는 연결(품목당 하나)"),
        ("retired_at", "DATETIME", "", "", "", "폐기 시각(승인으로 바뀐 이전 연결)"),
        ("proposal_id", "BIGINT", "FK", "", "", "승인으로 생겼으면 → link_proposal"),
        ("created_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "만든 시각"),
        ("current_item_id", "BIGINT", "UK", "", "AS (CASE WHEN is_current THEN item_id END)", "지금 연결의 품목(DB 계산 열, 품목당 지금 연결 하나를 DB도 막음. V20261208_0400)")],
         notes="IDX (item_id, is_current), UK uk_item_link_current(current_item_id). 자동 연결과 승인은 app_lock('item_link') 행 잠금으로 차례로 돎. 자동 연결을 다시 돌려도 MANUAL은 덮어쓰지 않음. 판정이 같으면 version_id만 새로(행이 늘지 않음), 바뀌면 이전 행을 is_current = FALSE·retired_at으로 남김. 연결률·병원 영향 수는 NONE·PACK_CHECK를 뺌. 2026-08-31판: 1,803개 ① 1,557 · ②-1 66 · ②-2 163(업체명 같음 137 / 다름 12 / 비교 불가 14) · 없음 17, 1,859개 ① 1,602 · ②-1 68 · ②-2 172 · 없음 17"),
    dict(name="link_proposal", area="연결", comment="연결 변경 제안·결재", req="MDC-012", owner="C", built="V20261206_0114", cols=[
        PK("proposal_id"),
        ("item_id", "BIGINT", "FK", "NOT NULL", "", "→ hospital_item"),
        ("old_ins_code", "CHAR(9)", "", "", "", "이전 보험코드"),
        ("new_ins_code", "CHAR(9)", "", "NOT NULL", "", "새 보험코드"),
        ("reason", "VARCHAR(500)", "", "NOT NULL", "", "근거(필수)"),
        ("source_result_id", "BIGINT", "FK", "", "", "출발한 검토 대상 → check_result"),
        ("status", "VARCHAR(10)", "", "NOT NULL", "'PENDING'", "PENDING 대기 / APPROVED 승인 / REJECTED 반려"),
        ("proposed_by", "BIGINT", "FK", "NOT NULL", "", "제안자 → app_user"),
        ("proposed_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "제안 시각"),
        ("decided_by", "BIGINT", "FK", "", "", "결재자 → app_user (제안자와 같으면 서버가 거부)"),
        ("decided_at", "DATETIME", "", "", "", "결재 시각"),
        ("reject_reason", "VARCHAR(500)", "", "", "", "반려 사유(반려 시 필수)"),
        ("precheck_json", "JSON", "", "", "", "승인 전 확인 3가지 결과"),
        ("pending_item_id", "BIGINT", "UK", "", "AS (CASE WHEN status = 'PENDING' THEN item_id END)", "대기 제안의 품목(DB 계산 열, uk_link_proposal_pending으로 품목당 대기 제안 하나. V20261208_0315)")],
         notes="CHECK status IN ('PENDING','APPROVED','REJECTED'), CHECK decided_by <> proposed_by(제안자≠결재자를 DB도 막음). 같은 품목의 PENDING은 하나만: 계산 열 pending_item_id(PENDING일 때만 item_id) + UNIQUE uk_link_proposal_pending(V20261208_0315), 서비스는 409"),
    dict(name="check_rule", area="점검", comment="점검 규칙 목록", req="MDC-013~019·027", owner="B", built="V20261206_0113", cols=[
        ("rule_id", "VARCHAR(10)", "PK", "NOT NULL", "", "CHK-001 … CHK-012, EXT-001, EXT-002"),
        ("name", "VARCHAR(100)", "", "NOT NULL", "", "규칙 이름"),
        ("priority", "CHAR(1)", "", "NOT NULL", "", "M / S"),
        ("counts_in_dashboard", "BOOLEAN", "", "NOT NULL", "TRUE", "대시보드 문제 건수에 넣음(CHK-012만 FALSE)"),
        ("count_by_group", "BOOLEAN", "", "NOT NULL", "FALSE", "그룹 수로 셈(CHK-005만 TRUE)")],
         notes="마이그레이션에서 10행을 넣는다"),
    dict(name="check_run", area="점검", comment="점검 실행(재점검) 한 번", req="MDC-020", owner="C", built="V20261206_0113", cols=[
        PK("run_id"),
        ("trigger_type", "VARCHAR(10)", "", "NOT NULL", "", "LOAD 적재 / APPROVE 승인 / MFDS 수집 / MANUAL"),
        ("version_id", "BIGINT", "FK", "NOT NULL", "", "기준 판 → std_code_version"),
        ("started_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "시작"),
        ("finished_at", "DATETIME", "", "", "", "끝"),
        ("new_cnt", "INT", "", "NOT NULL", "0", "신규"),
        ("keep_cnt", "INT", "", "NOT NULL", "0", "유지"),
        ("reopen_cnt", "INT", "", "NOT NULL", "0", "재발"),
        ("resolved_cnt", "INT", "", "NOT NULL", "0", "해소")]),
    dict(name="check_result", area="점검", comment="검토 대상과 처리 상태", req="MDC-013~020·027", owner="B·C", built="V20261206_0113", cols=[
        PK("result_id"),
        ("rule_id", "VARCHAR(10)", "FK", "NOT NULL", "", "→ check_rule"),
        ("item_id", "BIGINT", "FK", "NOT NULL", "", "→ hospital_item"),
        ("group_key", "VARCHAR(20)", "", "NOT NULL", "''", "CHK-005 그룹(같은 보험코드), 그 밖은 빈 값"),
        ("cause_value", "VARCHAR(500)", "", "NOT NULL", "", "원인 값(재발 판정에 씀)"),
        ("detail_json", "JSON", "", "", "", "후속 코드 후보·근거, 취소일 등"),
        ("priority_flag", "VARCHAR(10)", "", "", "", "URGENT 우선 검토 / SWITCHING 전환 중 / AFTER 공고 후 / INFO 참고"),
        ("first_run_id", "BIGINT", "FK", "NOT NULL", "", "처음 나온 실행 → check_run"),
        ("last_run_id", "BIGINT", "FK", "NOT NULL", "", "마지막 실행 → check_run"),
        ("run_state", "VARCHAR(10)", "", "NOT NULL", "'NEW'", "NEW 신규 / KEEP 유지 / REOPEN 재발 / RESOLVED 해소"),
        ("status", "VARCHAR(10)", "", "NOT NULL", "'OPEN'", "OPEN 미처리 / DONE 조치 완료 / EXCEPT 정상(예외)"),
        ("note", "VARCHAR(500)", "", "", "", "처리 근거(DONE·EXCEPT면 필수)"),
        ("handled_by", "BIGINT", "FK", "", "", "처리자 → app_user"),
        ("handled_at", "DATETIME", "", "", "", "처리 시각"),
        ("mfds_notice_id", "BIGINT", "FK", "", "", "EXT 규칙이면 → mfds_notice"),
        ("is_demo", "BOOLEAN", "", "NOT NULL", "FALSE", "가상 데이터로 만든 건")],
         notes="UK (rule_id, item_id, group_key). 재점검 때 같은 키면 원인 값을 비교해 KEEP/REOPEN, 없어진 키는 RESOLVED"),
    dict(name="maker_change", area="바깥 변경", comment="제조사 변경 안내 행(원본 불변)", req="MDC-021", owner="A", built="V20261206_0112·2100", cols=[
        PK("change_id"),
        ("source_file", "VARCHAR(200)", "", "NOT NULL", "", "안내 파일 이름"),
        ("row_no", "INT", "", "NOT NULL", "", "파일 행 번호"),
        ("hosp_code_old", "VARCHAR(12)", "", "", "", "변경 전 원내코드"),
        ("hosp_code_new", "VARCHAR(12)", "", "", "", "변경 후 원내코드"),
        ("ins_code_old", "CHAR(9)", "", "", "", "변경 전 보험코드"),
        ("ins_code_new", "CHAR(9)", "", "", "", "변경 후 보험코드"),
        ("product_old", "VARCHAR(300)", "", "", "", "변경 전 제품명"),
        ("product_new", "VARCHAR(300)", "", "", "", "변경 후 제품명"),
        ("company_new", "VARCHAR(100)", "", "", "", "변경 후 제약회사(안내 원문)"),
        ("company_old", "VARCHAR(100)", "", "", "", "변경 전 제약회사(안내 원문)"),
        ("in_hospital_list", "BOOLEAN", "", "", "", "변경 전 코드가 병원 목록에 있음"),
        ("in_candidates", "BOOLEAN", "", "", "", "변경 후 코드가 입찰 후보에 있음"),
        ("loaded_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "올린 시각")],
         notes="UK (source_file, row_no)"),
    dict(name="mfds_notice", area="바깥 변경", comment="식약처 공급중단·회수 원문", req="MDC-027", owner="A", built="V20261206_0112·V20261207_1500", cols=[
        PK("notice_id"),
        ("source", "VARCHAR(10)", "", "NOT NULL", "", "SUPPLY 공급중단 / RECALL 회수·판매중지"),
        ("notice_key", "VARCHAR(50)", "", "NOT NULL", "", "원문 고유 값"),
        ("item_seq", "VARCHAR(9)", "IDX", "", "", "품목기준코드"),
        ("std_code", "VARCHAR(13)", "IDX", "", "", "표준코드(있으면)"),
        ("product_name", "VARCHAR(300)", "", "", "", "제품명"),
        ("company", "VARCHAR(100)", "", "", "", "업체명"),
        ("reason", "VARCHAR(500)", "", "", "", "사유"),
        ("report_date", "DATE", "", "", "", "보고·공고일"),
        ("raw_json", "JSON", "", "NOT NULL", "", "원문"),
        ("fetched_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "수집 시각"),
        ("first_fetch_id", "BIGINT", "FK", "", "", "처음 저장한 수집 → mfds_fetch(직전 수집과 비교)")],
         notes="UK (source, notice_key) → 같은 공고는 한 번만 저장. 2026-12-07 실제 수집: 공급중단 1,361행 → 1,360건, 회수 960행 → 955건"),
    dict(name="mfds_fetch", area="바깥 변경", comment="식약처 수집 기록(실패 포함)", req="MDC-027", owner="A", built="V20261207_1000", cols=[
        PK("fetch_id"),
        ("trigger_type", "VARCHAR(10)", "", "NOT NULL", "", "SCHEDULE 정한 시각 / MANUAL 지금 수집"),
        ("started_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "시작"),
        ("finished_at", "DATETIME", "", "", "", "끝"),
        ("success", "BOOLEAN", "IDX", "NOT NULL", "FALSE", "성공 여부(마지막 성공 시각을 여기서 찾음)"),
        ("supply_total", "INT", "", "", "", "받은 공급중단 행 수"),
        ("recall_total", "INT", "", "", "", "받은 회수·판매중지 행 수"),
        ("inserted", "INT", "", "", "", "처음 저장한 공지 수"),
        ("matched_items", "INT", "", "", "", "공지에 걸린 원내 품목 수"),
        ("run_id", "BIGINT", "FK", "", "", "대조 결과를 적은 점검 실행 → check_run"),
        ("message", "VARCHAR(500)", "", "", "", "실패 까닭(키·요청 주소는 넣지 않음)"),
        ("requested_by", "VARCHAR(50)", "", "", "", "[지금 수집]을 누른 로그인 ID")],
         notes="실패해도 한 줄 남김 → 화면에 마지막 성공 시각·실패 까닭"),
    dict(name="year_list", area="병원 목록", comment="연도별 정기입찰 목록 (Should)", req="MDC-009", owner="A", built="V20261206_0111", cols=[
        ("bid_year", "SMALLINT", "PK", "NOT NULL", "", "입찰 연도"),
        ("hosp_code", "VARCHAR(12)", "PK", "NOT NULL", "", "원내코드"),
        ("ins_code", "CHAR(9)", "", "", "", "그해 보험코드")],
         notes="테이블만 있고 지금 코드는 쓰지 않음: 연도별 비교는 bid_item에서 그때그때 셈(YearCompareService). 지울지는 팀 확인"),
    dict(name="app_setting", area="사용자·기록", comment="설정 (Should)", req="MDC-002", owner="D", built="V20261206_0115", cols=[
        ("setting_key", "VARCHAR(50)", "PK", "NOT NULL", "", "login.max_fail, login.lock_minutes, mfds.cron"),
        ("setting_value", "VARCHAR(200)", "", "NOT NULL", "", "값"),
        ("updated_by", "BIGINT", "FK", "", "", "바꾼 사람 → app_user"),
        ("updated_at", "DATETIME", "", "NOT NULL", "CURRENT_TIMESTAMP", "바꾼 시각")]),
    dict(name="app_lock", area="사용자·기록", comment="동시 실행 순서 잡기용 잠금 행", req="MDC-010·012·020", owner="B·C", built="V20261208_0900·1000", cols=[
        ("name", "VARCHAR(40)", "PK", "NOT NULL", "", "잠금 이름: item_link(자동 연결·승인), check_run(점검 실행·식약처 대조)")],
         notes="마이그레이션에서 2행을 넣는다. SELECT … FOR UPDATE로 잡고 트랜잭션이 끝나면 풀림 → 자동 연결과 승인이 겹쳐도 500·전체 롤백 없이 차례로 돎"),
]

# FK 관계 (자식, 부모, 라벨) — ERD 선
RELS = [
    ("std_code", "std_code_version", "판"), ("std_compare", "std_code_version", "비교"),
    ("std_code_version", "app_user", "적재자"),
    ("bid_item", "bid_notice", "공고 행"), ("hospital_item", "bid_notice", "처음 공고"), ("bid_notice", "app_user", "올린 사람"),
    ("item_link", "hospital_item", "연결"), ("item_link", "std_code_version", "판정 판"), ("item_link", "link_proposal", "승인 반영"),
    ("link_proposal", "hospital_item", "제안 대상"), ("link_proposal", "app_user", "제안·결재"), ("link_proposal", "check_result", "출발 검토"),
    ("check_result", "check_rule", "규칙"), ("check_result", "hospital_item", "대상 품목"), ("check_result", "check_run", "실행"),
    ("check_result", "mfds_notice", "EXT 원문"), ("check_result", "app_user", "처리자"),
    ("check_run", "std_code_version", "기준 판"), ("app_setting", "app_user", "바꾼 사람"),
    ("mfds_fetch", "check_run", "대조 실행"), ("mfds_notice", "mfds_fetch", "처음 저장한 수집"),
]
AREAS = ["사용자·기록", "기준정보", "병원 목록", "연결", "점검", "바깥 변경"]

# ───────────────────────── API (API 명세서) ─────────────────────────
# (구분 ID, 화면 ID, 기능명, URL, 방식, 입력, 처리 로직, 응답, 설명, 비고(역할·요구사항))
API = [
    ("AUTH-001", "SCR-01", "로그인 화면", "/login", "GET", "error(선택)", "PageController.login()", "login.html", "로그인 화면. 실패·잠금 안내 표시", "모두 · MDC-001"),
    ("AUTH-002", "SCR-01", "로그인 처리", "/login", "POST", "username, password, _csrf", "Spring Security formLogin → AppUserDetailsService · SecurityConfig(성공·실패 처리)", "성공: redirect:/app(업무 화면) / 실패: redirect:/login?error=bad|locked", "세션 ID 바꿈, 실패 횟수·잠금, 감사 기록", "모두 · MDC-001 (반영됨)"),
    ("AUTH-003", "공통", "로그아웃", "/logout", "POST", "_csrf", "Spring Security logout", "redirect:/login?logout", "세션 삭제", "로그인 · MDC-001 (반영됨)"),
    ("AUTH-004", "공통", "내 정보", "/api/me", "GET", "-", "(따로 만들지 않음)", "-", "화면 위 띠는 서버가 화면을 그릴 때 넣고, 업무 화면은 APP-002 /app/me를 씀", "로그인 · MDC-001"),
    ("DASH-001", "SCR-02", "대시보드 화면", "/", "GET", "-", "DashboardController.page() → DashboardService", "dashboard.html", "카드 5개·규칙별 카드(누르면 /checks?rule=)·최근 재점검·식약처 공지에 걸린 품목(최근 10건)·현재 판과 최근 비교", "S,P,A · MDC-024·027 (반영됨)"),
    ("DASH-002", "SCR-02", "대시보드 집계", "/api/dashboard", "GET", "-", "DashboardController.summary() → DashboardService", "JSON cards·problemCount·rules(10)·latestRun·std·mfdsItems·mfdsAlerts", "한 번에 집계, 숫자는 SQL로 센 값. 해소(RESOLVED)는 빼고, CHK-005는 그룹 수, CHK-012는 문제 건수 제외", "S,P,A · MDC-024 (반영됨)"),
    ('DASH-003', 'SCR-02', '보고용 1쪽 요약(인쇄)', '/reports/summary', 'GET', '-', 'ReportController.summary() → DashboardService', 'reports/summary.html', '부서장·약사위원회 보고용. 대시보드 숫자 + 이번 주 처리·승인 건수 + 오래 걸린 우선 검토. 인쇄하면 결재란 머리가 붙음(지승현, 12-08)', 'S,P,A · MDC-024 (반영됨)'),
    ("STD-001", "SCR-03", "표준코드 판 관리 화면", "/std/versions", "GET", "-", "StdVersionController.page() → StdLoadService", "stdcode/versions.html", "판 목록·올리기·작업 상태·해마다 바뀐 양(이웃한 판끼리, #years). 올리기 폼은 POST /std/versions, 현재 판은 POST /std/versions/{id}/current", "A · MDC-003 (반영됨)"),
    ("STD-002", "SCR-03", "표준코드 적재", "/api/std/versions", "POST", "multipart: file(CSV), baseDate(비우면 파일 이름의 날짜)", "StdVersionController.uploadApi() → StdLoadService → StdLoadJob(Spring Batch)", "202 {versionId} / 400 열 불일치·cp949 아님·표준코드 뒤 7자리 0이 절반 넘음(엑셀로 저장한 파일) / 409 같은 기준일·적재 중", "cp949 22열·코드 값 확인 후 1,000행씩 배경 적재(2026-08-31판 309,889행 약 30초)", "A · MDC-003 (반영됨)"),
    ("STD-003", "SCR-03", "판 목록", "/api/std/versions", "GET", "-", "StdVersionController.versions() → StdLoadService", "JSON 기준일·행 수·건너뛴 행·현재 판·작업 상태", "", "A · MDC-003 (반영됨)"),
    ("STD-004", "SCR-03", "현재 판 바꾸기", "/api/std/versions/{id}/current", "POST", "id", "StdVersionController.makeCurrentApi() → StdLoadService", "200 / 409 적재 안 끝남", "StdVersionActivatedEvent 발행(재연결·재점검이 받아 시작)", "A · MDC-003 (반영됨)"),
    ("STD-005", "SCR-03", "두 판 비교", "/api/std/compare", "POST", "{fromId, toId}", "StdVersionController.compareApi() → StdCompareService", "200 JSON 종류별 건수·비율·병원 영향 수 / 400 같은 판 / 404 없는 판 / 409 적재 안 끝남", "기준일이 이른 판을 이전 판으로. 적재가 끝나면 바로 앞 판과 자동 비교. 화면 폼은 POST /std/versions/compare, 목록은 GET /api/std/compare", "A · MDC-004 (반영됨)"),
    ('STD-011', 'SCR-03', '표준코드 적재(화면)', '/std/versions', 'POST', 'file(CSV), baseDate, _csrf', 'StdVersionController.upload() → StdLoadService(사전 확인) → JobOperator', 'redirect:/std/versions (적재 시작 안내·오류)', 'STD-002와 같음. 깨진 줄·글자 하나로 500 나지 않고, 사전 확인에서 막힌 파일은 지움', 'A · MDC-003 (반영됨)'),
    ('STD-012', 'SCR-03', '현재 판 바꾸기(화면)', '/std/versions/{id}/current', 'POST', 'id, _csrf', 'StdVersionController.makeCurrent() → StdLoadService.makeCurrent()', 'redirect:/std/versions (안내)', 'STD-004와 같음. 한 번 더 묻고 바꿈. 커밋 직후 자동 연결·재점검·식약처 대조가 같은 요청 안에서 끝남', 'A · MDC-003 (반영됨)'),
    ('STD-013', 'SCR-03', '두 판 비교(화면)', '/std/versions/compare', 'POST', 'fromId, toId, _csrf', 'StdVersionController.compare() → StdCompareService', 'redirect:/std/versions#compare (바뀐 코드 수·비율 안내)', 'STD-005와 같음. 기준일이 이른 판을 이전 판으로 놓음', 'A · MDC-004 (반영됨)'),
    ('STD-014', 'SCR-03', '비교 결과 목록', '/api/std/compare', 'GET', '-', 'StdVersionController.compares() → StdCompareService.list()', '200 [{compareId, fromBaseDate, toBaseDate, changedTotal, changedRatio, …}]', '지금까지 비교한 결과', 'A · MDC-004 (반영됨)'),
    ("STD-006", "SCR-04", "표준코드 검색 화면", "/std/search", "GET", "q, page, id", "StdSearchController.page() → StdSearchService", "stdcode/search.html", "id를 주면 오른쪽 상세를 채움", "S,P,A · MDC-005 (반영됨)"),
    ("STD-007", "SCR-04", "표준코드 검색", "/api/std/search", "GET", "q, page", "StdSearchController.search() → StdSearchService", "JSON 목록(100건씩)·전체 건수·기준일", "현재 판 대상. 숫자만이면 코드 앞자리, 아니면 제품명·업체명 일부", "S,P,A · MDC-005 (반영됨)"),
    ("STD-008", "SCR-04", "표준코드 상세", "/api/std/codes/{id}", "GET", "id", "StdSearchController.detail() → StdSearchService", "JSON 심평원 정보 / 404", "대표코드·품목기준코드·규격·취소일자·양도양수 일자", "S,P,A · MDC-005 (반영됨)"),
    ("BID-001", "SCR-05", "입찰 공고 관리 화면", "/bids", "GET", "year", "BidPageController.page() → BidUploadService", "item/bids.html", "올리기 폼은 POST /bids, 병합은 POST /bids/merge. 연도별 공고 목록과 지금 원내 품목 수", "S,A · MDC-006 (반영됨)"),
    ("BID-002", "SCR-05", "내역서 올리기", "/api/bids", "POST", "multipart: file(xlsx 또는 csv), noticeNo, postedDate, kind(비우면 파일 이름으로 짐작)", "BidController.upload() → BidUploadService → BidExcelReader(POI) / BidCsvReader(Commons CSV)", "201 {rowCount, errorCount, missingInsCode, errors:[{rowNo, hospCode, reason}]} / 400 파일 종류(.xlsx·.csv 아님)·양식 다름·값 없음·모든 행 오류 / 409 같은 글 번호", "머리글 이름으로 열을 찾아 정기형·수시형 판별, 코드는 글자로(8자리 보험코드는 앞에 0). 오류 행도 원인과 함께 저장하고 병합에서 뺌", "S,A · MDC-006 (반영됨)"),
    ("BID-003", "SCR-05", "공고 목록", "/api/bids", "GET", "year", "BidController.list() → BidUploadService", "JSON 공고 목록(게시일 순)", "", "S,A · MDC-006 (반영됨)"),
    ("BID-004", "SCR-05", "공고 병합", "/api/bids/merge", "POST", "{year}", "BidController.merge() → BidMergeService", "200 {total, inserted, updated, byNotice:[{rows, newCodes, alreadyIn}]} / 400 그 해 공고 없음", "원내코드 기준, 값이 다르면 게시일이 늦은 공고 값. 품목 번호는 그대로 두고 값만 고침. 2026 정기 2건 1,803, 공고 19건 1,859", "S,A · MDC-007 (반영됨)"),
    ('BID-007', 'SCR-05', '공고 병합(화면)', '/bids/merge', 'POST', 'year, _csrf', 'BidPageController.merge() → BidMergeService', 'redirect:/bids?year= (병합 결과)', 'BID-004와 같음. 겹쳐 눌러도 차례로(동시 수정은 다시 하기)', 'S,A · MDC-007 (반영됨)'),
    ('BID-008', 'SCR-05', '내역서 올리기(화면)', '/bids', 'POST', 'file(xlsx), _csrf', 'BidPageController.upload() → BidUploadService', 'redirect:/bids (올린 결과·오류)', 'BID-002와 같음', 'S,A · MDC-006 (반영됨)'),
    ("BID-005", "SCR-05", "연도별 목록 비교 (Should)", "/api/bids/year-diff", "GET", "from, to(비우면 가장 최근 두 해)", "BidController.yearDiff() → YearCompareService", "200 {counts{fromTotal, toTotal, kept, keptCodeChanged, gone, added}, kept, gone, added} / 400 같은 해 / 404 그 해 정기 공고 없음", "그 해 정기 본공고·퇴장방지 내역서의 오류 없는 행을 원내코드 하나당 한 줄로(같은 해 두 공고면 게시일이 늦은 공고 값). 순서를 거꾸로 줘도 이른 해가 이전. 실제 2025→2026 이어짐 1,646(보험코드 바뀜 90)·빠짐 129·신규 157", "S,A · MDC-009 (반영됨)"),
    ("BID-006", "SCR-05", "연도별 목록 비교 화면 (Should)", "/bids/years", "GET", "from, to, tab(changed·kept·gone·added)", "YearComparePage.page() → YearCompareService", "item/years.html", "두 해 고르기, 카드(두 해 목록 수·이어짐·빠짐·신규), 탭(보험코드 바뀜·이어짐 전체·빠짐·신규). 원내코드를 누르면 품목 마스터. 지난해 공고는 비교만 하고 병합은 막음(POST /api/bids/merge 409)", "S,A · MDC-009 (반영됨)"),
    ("ITEM-001", "SCR-06", "품목 마스터 화면", "/items", "GET", "q, check, linkMethod, bidGroup, exitPrevent, page, id, tab", "ItemPageController.list() → ItemService", "item/items.html", "가운데 목록 100개씩 · 오른쪽 상세(id). 상세 탭 basic 병원 ↔ 심평원 나란히 · link 현재·이전 연결 · check 검토 대상 · history 공고·제안. 점검 결과 화면의 원내코드에서 들어옴", "S,P,A · MDC-008 (반영됨)"),
    ("ITEM-002", "SCR-06", "품목 목록", "/api/items", "GET", "q, check(규칙 번호·ANY·NONE), linkMethod(연결 방식·UNLINKED), bidGroup, exitPrevent, page", "ItemController.list() → ItemService", "JSON {filter, page, size, total, rows, baseDate, bidGroups}", "100개씩 고정. q는 원내코드·보험코드 앞자리, 성분명·제품명(현재 판) 일부. 보험코드는 지금 연결 코드(연결 없음이면 내역서 값). 1,803개 0.1초 안", "S,P,A · MDC-008 (반영됨)"),
    ("ITEM-003", "SCR-06", "품목 상세", "/api/items/{id}", "GET", "id", "ItemController.detail() → ItemService", "200 JSON {item, baseDate, std, currentLink, pastLinks, checks, proposals, notices, audits(처리 기록 최근 50건)} / 404", "심평원 행은 점검 엔진과 같은 순서(제품코드 → 대표코드 → 포장코드)로 고름", "S,P,A · MDC-008 (반영됨)"),
    ("ITEM-004", "SCR-06", "품목 CSV 내보내기 (Should)", "/export/items.csv", "GET", "q, check, linkMethod, bidGroup, exitPrevent(목록과 같은 조건)", "ExportController.items() → ItemService", "text/csv UTF-8(BOM)", "코드 열은 =\"코드\"로 써서 엑셀에서도 앞자리 0 보존. = + - @로 시작하는 글자 값은 앞에 '를 붙여 수식 실행을 막음. 내려받기는 감사 CSV_EXPORT", "S,P,A · MDC-023 (반영됨)"),
    ("ITEM-005", "SCR-06", "급여 여부 조회 (Should)", "/api/items/{id}/reimbursement", "GET", "id", "ReimbursementController.api() → ReimbursementService → HiraClient(RestClient)", "200 {ok, message, rows} / 404 품목 없음", "심평원 약가기준정보(15054445)를 지금 보험코드(연결 코드, 없으면 내역서 값)로 한 번 조회, 성공 결과 10분 다시 씀. 키 없음·9자리 코드 없음·API 오류는 '확인할 수 없음'과 까닭만(키·요청 주소는 안 남김). 화면은 품목 상세 기본 탭 [급여 여부 조회](GET /items/{id}/reimbursement)", "S,P,A · MDC-026 (반영됨)"),
    ('ITEM-006', 'SCR-06', '급여 여부 조회(화면)', '/items/{id}/reimbursement', 'GET', 'id, ret', 'ReimbursementController.page() → ReimbursementService', 'redirect:/items?…(보던 거르기·쪽 그대로, 결과는 안내 띠)', 'ITEM-005와 같음. 조회 뒤 보던 목록 자리로 돌아감', 'S,P,A · MDC-026 (반영됨)'),
    ("LINK-001", "SCR-06", "자동 연결 실행", "/api/link/auto", "POST", "-", "LinkController.run() → LinkAutoService", "200 {total, product, rep, packOk, packMismatch, packUncomparable, none, manualKept, changed, unchanged} / 409 현재 판 없음", "현재 판으로 ①→②-1→②-2(업체명 같을 때만)→③. MANUAL은 그대로, 판정이 같으면 행을 늘리지 않음. 현재 판이 바뀌면 LinkAutoListener가 저절로 돌림. 1,859개 약 0.2초", "S,A · MDC-010 (반영됨)"),
    ("LINK-002", "SCR-06", "미연결 후보 제시 (Should)", "/api/items/{id}/candidates", "GET", "id", "LinkController.candidates() → CandidateService", "200 {item, terms, candidates(상위 5개)} / 404 품목 없음", "연결 없음 품목만. 영문 성분명 → 한글 성분명 사전, 규격·농도로 점수. 품목 상세 연결 탭과 자동 연결 현황의 연결 없음 표에 보이고, [이 코드로 제안]은 제안 폼에 코드·근거만 채움(자동 연결 안 함)", "S,P,A · MDC-011 (반영됨)"),
    ('LINK-006', 'SCR-06', '자동 연결 실행(화면)', '/links/auto', 'POST', '_csrf', 'LinkPageController.run() → LinkAutoService', 'redirect:/links (연결 결과)', "LINK-001과 같음. 승인과 겹치면 app_lock('item_link')로 차례로", 'S,A · MDC-010 (반영됨)'),
    ('LINK-007', 'SCR-07', '대체 후보 화면', '/links/alternatives', 'GET', 'item(품목 번호)', 'AlternativeController.page() → AlternativeService', 'link/alternatives.html / 404 품목 없음', '공급중단(EXT-001) 품목의 대체 후보: 1순위 일반명코드 9자리 같음(성분·함량·제형), 2순위 함량만 다름. 같은 제품의 다른 포장·취소·양도양수 종료는 뺌. 원내 사용 중·공급중단 공지 있음 표시. 보기만 하고 연결은 바꾸지 않음(지승현, 12-08)', 'S,P,A · MDC-027 (반영됨)'),
    ("LINK-003", "SCR-06", "자동 연결 현황 화면", "/links", "GET", "-", "LinkPageController.page() → LinkAutoService", "link/links.html", "방식별 품목 수, 확인 필요(업체명 다름·비교 불가) 목록, 연결 없음 목록. [자동 연결]은 POST /links/auto(담당자·관리자). 대시보드 연결률 카드에서 들어옴", "S,P,A · MDC-010 (반영됨)"),
    ("LINK-004", "SCR-06", "자동 연결 현황", "/api/links", "GET", "-", "LinkController.summary() → LinkAutoService", "JSON 현재 판·연결에 쓴 판·방식별 품목 수·아직 연결 안 한 품목 수", "", "S,P,A · MDC-010 (반영됨)"),
    ("REVIEW-001", "SCR-06", "연결 변경 제안", "/api/proposals", "POST", "{itemId, newInsCode, reason, sourceResultId?}", "ProposalController.create() → ProposalService", "201 {id, status:PENDING} / 400 9자리 아님·지금 코드와 같음·근거 없음·다른 품목의 검토 대상 / 404 품목 없음 / 409 대기 제안 있음", "붙임표·공백은 지움. 이전 코드는 지금 연결 코드(연결 없음이면 내역서 값). 화면은 품목 상세 연결 탭의 폼(POST /proposals). 점검 결과 CHK-004의 [후속 코드로 제안]이 새 코드·출발한 검토 대상을 미리 채움", "S,A · MDC-012 (반영됨)"),
    ('REVIEW-008', 'SCR-06', '연결 변경 제안(화면)', '/proposals', 'POST', 'itemId, newInsCode, reason, sourceResultId, back, ret, _csrf', 'ReviewPageController.create() → ProposalService.create()', 'redirect: 그 품목 연결 탭(또는 보던 점검 규칙)', 'REVIEW-001과 같음', 'S,A · MDC-012 (반영됨)'),
    ("REVIEW-002", "SCR-08", "승인함 화면", "/approvals", "GET", "status(PENDING 기본·APPROVED·REJECTED·ALL), id", "ReviewPageController.approvals() → ProposalService", "review/approvals.html", "왼쪽 제안 목록 · 오른쪽 상세(근거, 승인 전 확인 3가지 통과/실패, 새 코드·지금 코드의 심평원 행). [승인] POST /approvals/{id}/approve(확인 실패면 막힘), [반려] POST /approvals/{id}/reject(사유). 본인 제안은 버튼 없음. 승인 뒤 재점검 결과를 보여 줌", "P,A · MDC-012 (반영됨)"),
    ("REVIEW-003", "SCR-08", "제안 목록", "/api/proposals", "GET", "status", "ProposalController.list() → ProposalService", "JSON 목록(제안자·결재자 이름, 출발한 규칙)", "담당자는 내가 낸 제안만, 승인자·관리자는 모두. status 없으면 모든 상태. 대기는 오래된 것부터", "S,P,A · MDC-012 (반영됨)"),
    ("REVIEW-004", "SCR-08", "제안 상세", "/api/proposals/{id}", "GET", "id", "ProposalController.detail() → ProposalService.precheck()", "JSON {proposal, precheck{baseDate, checks[FORMAT·IN_VERSION·ACTIVE]}, newStd, oldStd, mine} / 403 / 404", "확인 3가지: 9자리 숫자 / 현재 판에 있음(제품코드 → 대표코드 → 포장코드) / 맞는 포장이 모두 취소·양도양수 종료는 아님(CHK-003·004와 같은 기준). 지금 현재 판으로 다시 봄", "P,A,제안자 · MDC-012 (반영됨)"),
    ("REVIEW-005", "SCR-08", "승인", "/api/proposals/{id}/approve", "POST", "id", "ProposalController.approve() → ProposalService.approve() @Transactional", "200 {proposalId, hospCode, oldInsCode, newInsCode, run, remainingRules} / 403 본인 제안 / 404 / 409 이미 결재(동시 결재 포함) / 422 확인 실패(precheck 포함)", "한 트랜잭션: 이전 연결 is_current=FALSE·retired_at → 새 연결 MANUAL(proposal_id) → 감사 → 재점검(APPROVE, 전체). 본인 결재 시도는 ACCESS_DENIED 기록, 확인 실패는 precheck_json 저장(되돌리지 않음). 실제 1,803개 0.7초", "P,A · MDC-012 (반영됨)"),
    ("REVIEW-006", "SCR-08", "반려", "/api/proposals/{id}/reject", "POST", "{reason}", "ProposalController.reject() → ProposalService", "200 / 400 사유 없음(500자 넘음) / 403 본인 / 404 / 409 이미 결재", "연결은 그대로. 반려 뒤에는 같은 품목을 다시 제안할 수 있음", "P,A · MDC-012 (반영됨)"),
    ('REVIEW-009', 'SCR-08', '승인(화면)', '/approvals/{id}/approve', 'POST', 'id, status, _csrf', 'ReviewPageController.approve() → ProposalService.approve()', 'redirect:/approvals (결과·오류 안내)', 'REVIEW-005와 같음. 한 번 더 묻고 승인', 'P,A · MDC-012 (반영됨)'),
    ('REVIEW-010', 'SCR-08', '반려(화면)', '/approvals/{id}/reject', 'POST', 'id, reason, status, _csrf', 'ReviewPageController.reject() → ProposalService.reject()', 'redirect:/approvals (오류면 쓴 사유 그대로)', 'REVIEW-006과 같음', 'P,A · MDC-012 (반영됨)'),
    ("REVIEW-007", "SCR-08", "연결 변경 CSV (Should)", "/export/changes.csv", "GET", "status(APPROVED 기본·PENDING·REJECTED·ALL)", "ExportController.changes() → ProposalService.exportRows()", "text/csv UTF-8(BOM)", "열: 제안 번호·상태·원내코드·성분명·규격·이전/새 보험코드·근거·출발 규칙·제안자·제안 시각·결재자·결재 시각·반려 사유·승인 기준 판·시연용 데이터. 승인함 화면에 링크", "P,A · MDC-023 (반영됨)"),
    ("CHECK-001", "SCR-07", "점검 결과 화면", "/checks", "GET", "rule, all, status, urgent", "CheckPageController.page() → CheckService", "check/checks.html", "규칙 탭(검토 대상·미처리·우선 검토), 규칙별 표. 거르기: 처리 상태(미처리·조치 완료·정상 예외)·우선 검토만·해소 포함. CHK-004는 후속 제품·새 보험코드와 근거(제품코드/입찰 후보/확인 필요), CHK-005는 보험코드별로 묶음. [다시 점검]은 POST /checks/run(담당자·관리자). 담당자·관리자는 고르기 칸 + [처리](POST /checks/handle, 조치 완료·정상 예외 + 근거 메모). CHK-005는 그룹 머리에 고르기 칸 하나", "S,P,A · MDC-013~020 (반영됨)"),
    ("CHECK-002", "SCR-07", "규칙별 요약", "/api/checks/summary", "GET", "-", "CheckController.summary() → CheckService", "JSON 규칙별 active·openCount·urgent·countByGroup", "해소 제외, CHK-005는 그룹 수", "S,P,A · MDC-020 (반영됨)"),
    ("CHECK-003", "SCR-07", "검토 대상 목록", "/api/checks", "GET", "rule, all, status(OPEN·DONE·EXCEPT), urgent", "CheckController.list() → CheckService", "JSON [{row, detail}] 원인 값·우선 표시·재점검·처리 상태·근거·처리자·처리 시각·기준일, detail에 취소일·종료일·후속 코드 근거", "정렬: 우선 검토 → 전환 중 → 공고 후, CHK-005는 그룹 순. 모르는 status는 거르지 않음. 규칙 하나 최대 1,000건(실제 가장 많은 규칙 31건)이라 쪽 나누기는 두지 않음", "S,P,A · MDC-013~020 (반영됨)"),
    ("CHECK-004", "SCR-07", "검토 대상 상세", "/api/checks/{id}", "GET", "id", "(따로 만들지 않음)", "-", "원인 값·기준일·후속 코드 근거는 CHECK-003 목록의 detail에 함께 내려 줘서 따로 두지 않음", "S,P,A · MDC-015"),
    ("CHECK-005", "SCR-07", "처리", "/api/checks/{id}", "PUT", "{status: DONE|EXCEPT, note}", "ReviewController.handle() → HandleService", "200 {status, handled, skipped, handledIds} / 400 처리 값·근거 없음(500자 넘음) / 404 없음 / 409 이미 처리·해소", "미처리이고 해소되지 않은 대상만. CHK-005는 그룹의 미처리 대상을 함께 처리. 처리자·처리 시각을 남기고 건마다 감사 기록(CHECK_HANDLE). 재점검에서 유지면 처리 상태 그대로, 재발이면 미처리로", "S,A · MDC-020 (반영됨)"),
    ("CHECK-006", "SCR-07", "일괄 처리", "/api/checks/bulk", "PUT", "{ids, status, note}", "ReviewController.handleBulk() → HandleService", "200 {status, handled, skipped, handledIds} / 400 고른 대상·처리 값·근거 없음", "한 번에 1,000건까지. 이미 처리·해소·없는 번호는 건너뛰고 skipped로 셈. 건마다 감사 기록", "S,A · MDC-020 (반영됨)"),
    ("CHECK-007", "SCR-07", "전체 재점검", "/api/checks/run", "POST", "-", "CheckController.run() → CheckService", "200 {runId, byRule, byFlag, chk005Groups, successorBasis, 신규·유지·재발·해소} / 409 현재 판 없음", "동기 실행(1,803개 1초 안). 저절로 도는 때: 현재 판이 바뀜·공고 병합 뒤(CheckListener, 자동 연결 다음에 LOAD), 연결 변경 승인(APPROVE, 같은 트랜잭션). CHK-001~005 결과만 건드림", "S,A · MDC-020 (반영됨)"),
    ('CHECK-012', 'SCR-07', '처리(화면, 한 건·여러 건)', '/checks/handle', 'POST', 'ids, status, note, rule, filterStatus, urgent, all, oldest, page, q, _csrf', 'HandlePageController.handle() → HandleService.handleBulk()', 'redirect:/checks?…(보던 거르기·쪽 그대로)', 'CHECK-005·006과 같음', 'S,A · MDC-020 (반영됨)'),
    ('CHECK-013', 'SCR-07', '전체 재점검(화면)', '/checks/run', 'POST', 'rule, _csrf', 'CheckPageController.run() → CheckService.run(MANUAL)', 'redirect:/checks (실행 결과)', "CHECK-007과 같음. 점검 실행·식약처 대조는 app_lock('check_run')로 차례로", 'S,A · MDC-020 (반영됨)'),
    ('CHECK-014', 'SCR-12', '처리 되돌리기', '/api/checks/{id}/reopen', 'PUT', '{reason}', 'ReviewController.reopen() → HandleService.reopen()', '200 {status, handled, handledIds} / 400 사유 없음·500자 넘음 / 404 / 409 미처리·해소된 대상', '관리자만. 잘못 처리한 대상을 미처리로(그룹 규칙은 그룹 함께). 처리 때 기록은 그대로 두고 감사 CHECK_REOPEN을 더함(12-08 실무 QA)', 'A · MDC-020 (반영됨)'),
    ("CHECK-008", "SCR-02", "최근 재점검", "/api/checks/runs/latest", "GET", "-", "CheckController.latestRun() → CheckService", "200 JSON 계기·시각·기준일·신규/유지/재발/해소 / 204 아직 없음", "", "S,P,A · MDC-020 (반영됨)"),
    ("CHECK-009", "SCR-07", "점검 정확도 화면 (Should)", "/checks/accuracy", "GET", "-", "AccuracyPageController.page() → AccuracyService", "check/accuracy.html", "정답을 심은 가상 품목(ZDEMO-xx)을 현재 판의 실제 코드로 만들어 점검 판정(CheckService.evaluate)에 넣고 규칙별 정탐·오탐·미탐·정상, 정밀도·재현율. 메모리에서만 계산(DB 안 바뀜). 실제 판 16/16 일치", "S,P,A · MDC-025 (반영됨)"),
    ("CHECK-010", "SCR-07", "점검 정확도", "/api/checks/accuracy", "GET", "-", "AccuracyPageController.api() → AccuracyService", "200 JSON {version, measuredAt, rules, items} / 204 현재 판 없음", "", "S,P,A · MDC-025 (반영됨)"),
    ("CHECK-011", "SCR-07", "점검 결과 CSV (Should)", "/export/checks.csv", "GET", "rule, all, status, urgent(점검 결과 화면과 같은 조건)", "ExportController.checks() → CheckService", "text/csv UTF-8(BOM)", "ITEM-004와 같은 방식(앞자리 0 보존·수식 막기·감사 CSV_EXPORT)", "S,P,A · MDC-023 (반영됨)"),
    ("EXT-001", "SCR-09", "바깥 변경 화면", "/external", "GET", "tab(maker·mfds), file, state(TODO·PENDING·APPLIED·NOT_IN_LIST)", "ExternalPageController.view() → MakerChangeService", "external/index.html", "탭: 제조사 변경 | 식약처 공지. 제조사 변경: 안내 파일 고르기, 요약(병원 목록에 있음·입찰 후보에 있음·둘 다, 지금 연결 변경 필요·제안 대기·새 코드로 연결됨), 변경 전 → 후 표. 담당자·관리자는 [올리고 대조](POST /external/maker-changes)·[다시 판정](POST /external/maker-changes/judge)과 행마다 [연결 변경 제안](품목 연결 탭에 새 코드·근거를 채움). 식약처 공지(state=EXT-001·EXT-002로 거름): 수집 시각·마지막 성공·마지막 실패 까닭, 저장된 공지 수, 걸린 원내 품목 수, 가장 최근 공지(일자·제품·업체·사유) 표, 직전 수집과 비교(받은 행 증감·새 공지·새로 걸린 품목·해소, 이번에 새로 생긴 공지 20건), 최근 수집 기록(직전 성공과 차이)", "S,P,A · MDC-021·027 (반영됨)"),
    ("EXT-002", "SCR-09", "제조사 변경 올리기", "/api/maker-changes", "POST", "multipart: file(xlsx)", "MakerChangeController.upload() → MakerChangeService", "201 {sourceFile, total, inserted, alreadyIn, inHospitalList, inCandidates, both, problems} / 400 엑셀 아님·머리글 없음·저장할 행 없음(problems)", "첫 시트 위 10줄에서 '보험코드'가 두 번 나오는 머리글을 찾고 그 위 줄 '변경 후'·'변경 전'으로 묶음을 정함. 8자리 코드는 앞에 0. 9자리가 아닌 행은 건너뛰고 까닭. 같은 파일·행은 한 번만 저장(UK). 판정: 변경 전 코드가 원내 품목에 있음 / 변경 후 코드가 입찰 내역서 제품코드1~5에 있음. 감사 MAKER_CHANGE_UPLOAD", "S,A · MDC-021 (반영됨)"),
    ("EXT-003", "SCR-09", "제조사 변경 목록", "/api/maker-changes", "GET", "file", "MakerChangeController.list() → MakerChangeService", "JSON 판정 목록(변경 전·후 코드·제품·업체, 판정 2가지, 원내코드, 지금 연결 코드, 대기 제안 번호)", "지금 상태는 볼 때 계산: 새 코드로 연결됨 / 제안 대기 / 연결 변경 필요 / 병원 목록에 없음", "S,P,A · MDC-021 (반영됨)"),
    ('EXT-012', 'SCR-09', '제조사 변경 올리기(화면)', '/external/maker-changes', 'POST', 'file(xlsx), _csrf', 'ExternalPageController.upload() → MakerChangeService', 'redirect:/external?file= (결과·오류)', 'EXT-002와 같음', 'S,A · MDC-021 (반영됨)'),
    ('EXT-013', 'SCR-09', '제조사 변경 다시 판정(화면)', '/external/maker-changes/judge', 'POST', '_csrf', 'ExternalPageController.rejudge() → MakerChangeService.rejudge()', 'redirect:/external', 'EXT-010과 같음', 'S,A · MDC-021 (반영됨)'),
    ("EXT-004", "SCR-09", "식약처 지금 수집", "/api/mfds/collect", "POST", "-", "MfdsController.collect() → MfdsService → MfdsClient(RestClient)", "200 {fetchId, supplyTotal, recallTotal, inserted, matchedItems, runId, newCnt, keepCnt, reopenCnt, resolvedCnt} / 503 인증 키 없음 / 502 {message, lastSuccessAt}", "두 API를 500행씩 끝까지 받음(약 10초). (종류, 고유 값)으로 한 번만 저장 → 원내 품목 대조 → 점검 결과 EXT-001·002(점검 실행 MFDS). 실패해도 수집 기록에 까닭만 남기고 이전 결과는 그대로. 키·요청 주소는 로그·메시지에 안 남김. 감사 MFDS_COLLECT / MFDS_COLLECT_FAIL", "A · MDC-027 (반영됨)"),
    ("EXT-005", "SCR-09", "식약처 수집 상태", "/api/mfds/status", "GET", "-", "MfdsController.status() → MfdsService", "JSON {enabled, schedule, lastSuccess, lastFetch, supplyCount, recallCount, supplyItems, recallItems}", "마지막 성공·마지막 시도는 mfds_fetch, 걸린 원내 품목은 해소 안 된 EXT-001·002", "S,P,A · MDC-027 (반영됨)"),
    ("EXT-006", "SCR-09", "식약처 지금 수집(화면)", "/external/mfds/collect", "POST", "_csrf", "ExternalPageController.collect() → MfdsService", "redirect:/external?tab=mfds (결과·실패 까닭 안내)", "EXT-004와 같음. 매일 정한 시각(medicode.mfds.cron, 기본 06:00)에는 MfdsScheduler가 같은 일을 함", "A · MDC-027 (반영됨)"),
    ("EXT-007", "SCR-09", "식약처 다시 대조", "/external/mfds/match", "POST", "_csrf", "ExternalPageController.rematch() → MfdsService.rematch()", "redirect:/external?tab=mfds", "API를 부르지 않고 저장된 공지로만 다시 대조. 판 바뀜·공고 병합 뒤에는 MfdsListener가 자동(순서 3). 감사 MFDS_MATCH", "S,A · MDC-027 (반영됨)"),
    ("HIST-001", "SCR-10", "이력·작업 기록 화면", "/history", "GET", "user, action, from, to, target, page", "AuditPageController.history() → AuditQueryService", "audit/history.html", "처리자·작업·기간·대상으로 골라 100건씩, 실패·거부 강조. 관리자는 아래 작업 기록(표준코드 적재·점검 실행·식약처 수집)과 실패·중단된 작업의 [다시 실행]·[다시 수집]", "S,P,A · MDC-022 (반영됨)"),
    ("HIST-002", "SCR-10", "감사 이력 조회", "/api/audit", "GET", "user, action, from, to, target, page", "AuditController.list() → AuditQueryService", "JSON {filter, rows, total, page, size}", "수정·삭제 API 없음(DB 트리거도 거절). 로그인한 사람의 권한 거부(403)는 ACCESS_DENIED로, 화면 요청 IP도 남김", "S,P,A · MDC-022 (반영됨)"),
    ("HIST-003", "SCR-10", "작업 기록", "/api/jobs", "GET", "-", "AuditController.jobs() → AuditQueryService (BATCH_JOB_EXECUTION·check_run·mfds_fetch)", "JSON [{kind, detail, startedAt, finishedAt, ok, actor, rerunRef}]", "앱이 꺼져 멈춘 표준코드 적재는 '중단됨'으로 보임", "A · MDC-003·020·027 (반영됨)"),
    ("HIST-004", "SCR-10", "표준코드 적재 다시 실행", "/api/std/versions/{id}/rerun", "POST", "id(판 번호)", "StdVersionController.rerunApi() → StdLoadService.prepareRerun() → JobOperator.start(같은 versionId)", "202 {versionId, baseDate} / 404 판 없음 / 409 적재 중·이미 완료·작업 기록 없는 판·올린 파일 없음", "실패·중단된 적재를 마지막으로 저장된 1,000행 묶음 다음부터 이어서 적재. 앱이 꺼져 STARTED로 남은 기록은 먼저 정리(recover). 화면은 판 관리·이력 화면의 [다시 실행](POST /std/versions/{id}/rerun). 감사 STD_LOAD_RERUN", "A · MDC-003 (반영됨)"),
    ('HIST-006', 'SCR-10', '표준코드 적재 다시 실행(화면)', '/std/versions/{id}/rerun', 'POST', 'id, from, _csrf', 'StdVersionController.rerun() → StdLoadService.prepareRerun()', 'redirect:/std/versions (from=history면 /history#jobs)', 'HIST-004와 같음. 판 관리·이력 화면의 [다시 실행]', 'A · MDC-003 (반영됨)'),
    ("HIST-005", "SCR-12", "작업 종류 목록", "/api/audit/actions", "GET", "-", "AuditController.actions() → AuditQueryService · AuditViews", "JSON [{code, label}]", "이력에 실제로 남은 작업 종류와 화면 이름(업무 화면 처리이력의 작업 고르기)", "S,P,A · MDC-022 (반영됨)"),
    ("APP-001", "SCR-12", "업무 화면", "/app", "GET", "-", "AppShellController.app()", "redirect:/app/index.html (static/app: index.html·app.js·app.css)", "로그인 뒤 첫 화면. 위쪽 탭 14개, 데이터는 fetch로 아래 JSON API에서 받음. 역할에 없는 탭·버튼은 숨기고 서버가 다시 막음", "S,P,A · MDC-030 (반영됨)"),
    ("APP-002", "SCR-12", "업무 화면 사용자 정보", "/app/me", "GET", "-", "AppShellController.me()", "JSON {name, roles, hospital, csrfParam, csrfHeader, csrfToken}", "가상 병원 표기(MDC-028)와 fetch에 붙일 CSRF 토큰", "S,P,A · MDC-030 (반영됨)"),
    ("STD-009", "SCR-12", "해마다 바뀐 양", "/api/std/year-steps", "GET", "-", "AppApiController.yearSteps() → StdCompareService", "JSON [이웃한 두 판마다 행 수 증감·비교 결과(비교 전이면 null)]", "업무 화면 판갱신 비교 탭", "A · MDC-003 (반영됨)"),
    ("STD-010", "SCR-12", "비교의 병원 영향 품목", "/api/std/compare/{id}/affected", "GET", "id(비교 번호)", "AppApiController.affected() → StdCompareService.affected()", "200 JSON 영향 품목(빠짐·취소·양도양수 종료·업체 바뀜 먼저, 업체명 표기만 바뀐 것은 뒤로) / 404", "지금 연결 기준. 판 관리 화면의 '병원 영향 품목' 숫자와 같은 목록", "A · MDC-004 (반영됨)"),
    ("LINK-005", "SCR-12", "연결 확인 필요·연결 없음 목록", "/api/links/details", "GET", "-", "AppApiController.linkDetails() → LinkAutoService", "JSON {확인 필요(업체명 다름·비교 불가), 연결 없음}", "업무 화면 보험코드 연결 탭(모든 역할)", "S,P,A · MDC-010 (반영됨)"),
    ("EXT-008", "SCR-12", "식약처 수집별 비교", "/api/mfds/steps", "GET", "-", "AppApiController.mfdsSteps() → MfdsService.recentSteps()", "JSON 최근 수집마다 바로 앞 성공 수집과 비교(공지 증감, 새로 걸린·해소된 품목)", "업무 화면 바깥 변경 탭", "S,P,A · MDC-027 (반영됨)"),
    ("EXT-009", "SCR-12", "수집의 새 공지", "/api/mfds/fetches/{id}/new-notices", "GET", "id, limit(기본 50)", "AppApiController.newNotices() → MfdsService.newNotices()", "JSON 그 수집에서 처음 저장한 공지(원내 품목에 걸린 것 먼저)", "", "S,P,A · MDC-027 (반영됨)"),
    ("EXT-010", "SCR-12", "제조사 변경 다시 판정", "/api/maker-changes/judge", "POST", "-", "AppApiController.rejudge() → MakerChangeService.rejudge()", "JSON {judged}", "지금 병원 목록·입찰 후보와 다시 맞춰 봄(화면 POST /external/maker-changes/judge와 같음)", "S,A · MDC-021 (반영됨)"),
    ("EXT-011", "SCR-12", "식약처 다시 대조", "/api/mfds/match", "POST", "-", "AppApiController.rematch() → MfdsService.rematch()", "200 대조 결과 / 400 {message}", "EXT-007의 JSON 판", "S,A · MDC-027 (반영됨)"),
    ("SET-004", "SCR-12", "계정 목록", "/api/accounts", "GET", "-", "AppApiController.accounts() → SettingService", "JSON [계정·역할·잠금 여부]", "업무 화면 설정·계정 탭", "A · MDC-002 (반영됨)"),
    ("SET-005", "SCR-12", "계정 잠금 풀기", "/api/accounts/{loginId}/unlock", "POST", "loginId", "AppApiController.unlock() → SettingService", "200 {loginId} / 404 없는 계정", "SET-003의 JSON 판, 감사 ACCOUNT_UNLOCK", "A · MDC-002 (반영됨)"),
    ("ADMIN-001", "공통", "관리자 화면 (권한 시험용)", "/admin/audit", "GET", "-", "(따로 만들지 않음)", "/admin/** 은 SecurityConfig에서 관리자만", "역할 차단은 설정(/settings)·식약처 지금 수집 등 관리자 주소와 LoginTests·SettingsTests로 확인", "A · MDC-002"),
    ("SET-001", "SCR-11", "설정·계정 화면 (Should)", "/settings", "GET", "-", "SettingPageController.view() → SettingService", "user/settings.html", "로그인 실패 허용 횟수(3~10, 기본 5)·잠금 시간(1~120분, 기본 10) 바꾸기(POST /settings), 계정 목록과 [잠금 풀기], 식약처 수집 상태(읽기), 점검 규칙 표", "A · MDC-002 (반영됨)"),
    ("SET-002", "SCR-11", "설정 저장 (Should)", "/api/settings", "PUT", "{key, value}", "SettingController.update() → SettingService", "200 바뀐 설정 / 400 모르는 키·범위 밖", "감사 SETTING_CHANGE", "A · MDC-002 (반영됨)"),
    ("SET-003", "SCR-11", "계정 잠금 풀기 (Should)", "/settings/accounts/{loginId}/unlock", "POST", "loginId, _csrf", "SettingPageController.unlock() → UserMapper.resetFailures()", "redirect:/settings", "실패 횟수·잠금 시각을 지움. 감사 ACCOUNT_UNLOCK", "A · MDC-002 (반영됨)"),
    ('SET-006', 'SCR-11', '설정 목록 (Should)', '/api/settings', 'GET', '-', 'SettingController.list() → SettingService.items()', '200 [{key, value, …}]', 'SET-002로 바꿀 수 있는 값', 'A · MDC-002 (반영됨)'),
    ('SET-007', 'SCR-11', '설정 저장(화면) (Should)', '/settings', 'POST', '설정 값들, _csrf', 'SettingPageController.save() → SettingService', 'redirect:/settings', 'SET-002와 같음. 감사 SETTING_CHANGE', 'A · MDC-002 (반영됨)'),
]

EXTERNAL_API = [
    ("식약처 의약품 공급중단", "https://apis.data.go.kr/1471000/MdcinPrdctnIncmeSuplyService2/getMdcinPrdctnIncmeSuplyList", "MDC-027", "코드로 검색할 수 없어 전체를 받아 대조"),
    ("식약처 의약품 회수·판매중지", "https://apis.data.go.kr/1471000/MdcinRtrvlSleStpgeInfoService05/getMdcinRtrvlSleStpgelList05", "MDC-027", "품목기준코드·표준코드, 상세에 제조번호"),
    ("심평원 약가기준정보 (Should)", "공공데이터포털 15054445", "MDC-026", "품목 하나씩 조회"),
]

# ───────────────────────── 요구사항 추적 (화면·테이블·API·시험) ─────────────────────────
TRACE = {  # 요구사항 → (테이블, 시험)
    "MDC-001": ("app_user, audit_log", "T-01 · LoginTests"), "MDC-002": ("app_user, app_setting, audit_log", "T-02, T-03 · LoginTests(403), ProposalTests(본인 제안), SettingsTests"),
    "MDC-003": ("std_code_version, std_code, std_compare", "T-04~07 · StdLoadTests(다시 실행·엑셀 파일 거절 포함), StdCsvFormatTests, StdCompareTests(해마다 바뀐 양)"), "MDC-004": ("std_compare", "T-08 · StdCompareTests"), "MDC-005": ("std_code", "T-09 · StdSearchTests"),
    "MDC-006": ("bid_notice, bid_item", "T-10 · BidTests, BidCsvReaderTests, BidCsvUploadTests"), "MDC-007": ("hospital_item", "T-11 · BidTests"), "MDC-008": ("hospital_item, item_link", "T-12 · ItemTests"),
    "MDC-009": ("bid_notice, bid_item", "YearCompareTests"), "MDC-010": ("item_link", "T-13, T-14 · LinkTests"), "MDC-011": ("std_code, item_link", "CandidateTests"),
    "MDC-012": ("link_proposal, item_link", "T-03, T-15~17 · ProposalTests, ProposalRaceTests(동시 제안), ConcurrencyTests, IngredientCompareTests, LinkApproveRaceTests"), "MDC-013": ("check_result", "T-18 · CheckTests, HandleTests(코드 대상 아님 고르기)"), "MDC-014": ("check_result", "T-19 · CheckTests"),
    "MDC-015": ("check_result", "T-20 · CheckTests"), "MDC-016": ("check_result", "T-21 · CheckTests"), "MDC-017": ("bid_item, check_result", "CheckShouldRulesTests"),
    "MDC-018": ("std_code, check_result", "CheckShouldRulesTests"), "MDC-019": ("check_result", "CheckShouldRulesTests, SpecAmountTests"), "MDC-020": ("check_run, check_result", "T-07 · MergeEventTests, T-22·23 · HandleTests, T-24 · CheckTests, CheckAgingTests, CheckRunLockTests"),
    "MDC-021": ("maker_change", "T-25 · MakerChangeTests"), "MDC-022": ("audit_log", "T-26, T-27 · AuditLogProtectionTests, HistoryTests, HandleTests(품목 처리 기록)"), "MDC-023": ("hospital_item, check_result, link_proposal", "ExportTests, ProposalTests(changesCsv)"),
    "MDC-024": ("hospital_item, item_link, check_result, check_run, link_proposal, mfds_notice", "T-28 · DashboardTests, ReportTests"), "MDC-025": ("std_code(메모리 계산)", "AccuracyTests"), "MDC-026": ("—", "ReimbursementTests"),
    "MDC-027": ("mfds_notice, mfds_fetch, check_result, check_run", "T-29, T-30 · MfdsTests(직전 수집과 비교 포함), MfdsParseTests, DashboardTests, AlternativeTests"), "MDC-028": ("—", "T-31 · ScreenFrameTests, SeedDataTests"), "MDC-029": ("전체", "T-33"),
    "MDC-030": ("—", "T-32 · ScreenFrameTests, AppShellTests, AppApiTests, AppPageConsistencyTests, TextFormatTests"), "MDC-031": ("flyway_schema_history", "T-34 · MedicodeApplicationTests · CI"),
}
# 12-08 기준 구현 상태 (feature/ui-practical 0a91632 = develop b155896 + 업무 화면 /app·QA 수정)
STATUS = {"MDC-001": "구현(로그인·5회 실패 10분 잠금·세션 ID 바꿈, LoginTests. 잠금 값은 설정 화면에서 바꿈)", "MDC-002": "구현(역할·403, 본인 제안 승인·반려 거부 + 감사 기록, DB CHECK도 막음)", "MDC-022": "구현(기록 부품·DB 보호·이력 화면·조회 API·작업 기록, HistoryTests. 품목 상세 이력 탭에 처리 기록, HandleTests. 실데이터 복사본에서 제안·승인·반려·처리·권한 거부 기록 확인, 앱 계정 UPDATE·DELETE는 DB가 거부(12-07 통합테스트 T-26·27))",
          "MDC-024": "구현(카드·규칙별·최근 재점검·식약처 공지에 걸린 품목, DashboardTests. 실제 공고 전 상태 변경 21 · 미처리 검토 대상 209(시연용 21 포함, 실데이터 188 = 점검 65 + 식약처 123) · 식약처 공지 품목 122. 1440px 넘침 없음, 카드 = SQL(T-28). 역할별 오늘 할 일, 부서장·약사위원회 보고용 1쪽 요약 /reports/summary(ReportTests, 지승현 12-08))",
          "MDC-003": "구현(적재 작업·판 관리·적재 뒤 자동 재점검. 실패·중단된 적재는 [다시 실행]으로 마지막 1,000행 묶음 다음부터 이어 적재, StdLoadTests. 실제 31만 행 다시 실행은 1,500행 시험으로만 확인. 해마다 바뀐 양: 실제 2025-10-31 → 2026-08-31 15,014(4.91%), 지난 판을 나중에 올려도 뒤 판과 자동 비교, StdCompareTests. 엑셀로 망가진 파일은 적재 전 거절, StdLoadTests. 2024-10-14 판은 공식 파일부터 코드가 망가져 넣지 못함(I-23))", "MDC-004": "구현(집계·자동 비교, StdCompareTests. 실제 15,014)",
"MDC-005": "구현(검색 화면·API, StdSearchTests. 실데이터 이름 검색 0.1초 안팎, 코드 검색 0.02초(BUG-03 고친 뒤))",
          "MDC-008": "구현(검색·거르기·상세 4탭, ItemTests. 실제 1,803개, 거르기 건수가 연결·점검 결과와 같음, 0.1초 안. CSV·급여 조회는 MDC-023·026)",
          "MDC-006": "구현(정기형·수시형 xlsx + 병원 약 목록 CSV 올리기, BidTests·BidCsvReaderTests·BidCsvUploadTests. 실제 1,615 + 188행. 파일 종류부터 확인(U-17))", "MDC-007": "구현(원내코드 병합, BidTests. 실제 1,803, 공고 19건 1,859)",
          "MDC-010": "구현(자동 연결·현황 화면, LinkTests. 실제 ① 1,557 · ②-1 66 · ②-2 163(일치 137 · 다름 12 · 비교 불가 14) · 없음 17로 정답표와 같음)",
          "MDC-012": "구현(제안·승인함·승인 전 확인 3가지·반려, ProposalTests. 승인은 연결 교체·이전 연결 보존·감사·재점검을 한 트랜잭션, 실제 0.7초. 같은 품목 동시 제안은 한 건만·동시 결재는 409(견고성 QA, ProposalRaceTests). 12-08 승인 전 확인에 '같은 성분(참고)' 4번째 줄: 이전·새 코드의 일반명코드를 견줘 같음·주의·확인 불가, 승인은 막지 않음(IngredientCompareTests))",
          "MDC-013": "구현(CHK-001·002, CheckTests. 실제 CHK-001 17 · CHK-002 0. CHK-001 [코드 대상 아님 고르기]는 보험코드 없는 16개만 고름, HandleTests)", "MDC-014": "구현(CheckTests. 실제 7, 우선 검토 6 · 공고 후 1)",
          "MDC-015": "구현(후속 코드 근거 포함, CheckTests. 실제 31 = 우선 검토 15 · 전환 중 14 · 공고 후 2, 새 코드 제품코드 14 · 입찰 후보 2 · 확인 필요 15)",
          "MDC-016": "구현(그룹, CheckTests. 실제 9그룹 21개)", "MDC-020": "구현(처리·일괄 처리·그룹 단위 처리, HandleTests. 처리 뒤 재점검에서 유지면 처리 그대로·재발이면 미처리. 판이 바뀌면 자동 재점검. 승인 뒤 자동 재점검(APPROVE, ProposalTests), 공고 병합 뒤 자동 연결 → 재점검(MergeEventTests, 실제 1,803개 신규 76). 식약처 수집 뒤 EXT 결과도 같은 방식(MFDS, MfdsTests). 12-08 관리자 '미처리로 되돌리기'(사유 필수, 감사 CHECK_REOPEN), 경과 일수·오래 걸린 것부터(CheckAgingTests), 점검 실행이 겹치면 차례로(CheckRunLockTests))",
          "MDC-027": "구현(매일 06:00 + [지금 수집]·[다시 대조], MfdsTests. 실제 12-07: 공급중단 1,361행·회수 960행 → 공지 2,315건 저장, 다시 받아도 0건. 원내 1,859개 중 공급중단 96 · 회수 27(품목 122), 우선 검토 47 · 참고 76. 대조 근거 품목기준코드 93 · 제품명·업체명 3 · 표준코드 27. 대시보드·품목 상세에 사유·일자 표시. 직전 수집과 비교(MfdsTests): 12-07 네 번째 실제 수집 6.5초·새 공지 0건. 날짜가 다른 실제 수집은 아직 없어 0이 아닌 차이는 시험 데이터로만 확인). 공급중단 품목의 대체 후보 화면 /links/alternatives: 일반명코드 같음·함량만 다름(AlternativeTests, 지승현 12-08))",
          "MDC-021": "구현(안내 파일 올리기·판정·지금 상태·연결 변경 제안으로 이어짐, MakerChangeTests. 실제 2026 정기입찰 67건 = 병원 목록에 있음 67 · 입찰 후보에 있음 67)",
          "MDC-030": "구현(13개 화면이 같은 위 띠(표준코드 기준일)·메뉴·아래 띠, 탭·거르기·상태 색(빨강 우선 검토·실패, 초록 전환 중·끝남, 회색 참고·대기)을 app.css 하나로, ScreenFrameTests. 로그인 뒤 업무 화면(/app) 탭 14개: 오늘 할 일·일괄 처리·자주 쓰는 근거·Enter 저장, AppShellTests·AppApiTests. 한글 오류 화면. 12-08 전 기능 QA로 표시·권한 12가지 고침)", "MDC-031": "구현(실행·CI)", "MDC-028": "구현(가상 병원 표기, 시연용 품목·공고에 '시연용 데이터' 표시, .env·.gitignore·data/raw, ScreenFrameTests)", "MDC-029": "구현(코드 열 문자열·앞자리 0, 연결·점검·제안·비교 결과에 기준 판 기록, CSV도 앞자리 0)",
          "MDC-009": "구현(연도별 목록 비교 화면·API, YearCompareTests. 실제 2025 목록 1,775 → 2026 1,803: 이어짐 1,646(보험코드 바뀜 90) · 빠짐 129 · 신규 157)",
          "MDC-011": "구현(연결 없음 품목 후보 상위 5개, 유력·참고·이름만 비슷 표시, 제안 폼에 채우기만, CandidateTests. 상태가 같으면 지난 계산을 다시 써 연결 탭 3.6초 → 0.17초)",
          "MDC-017": "구현(CHK-006, CheckShouldRulesTests. 실제 1. 가장 늦은 해 공고만 봄(BUG-01))",
          "MDC-018": "구현(CHK-010, CheckShouldRulesTests. 실제 0 → 시험 데이터로 확인)",
          "MDC-019": "구현(CHK-012 참고, 단위 맞춰 비교, CheckShouldRulesTests·SpecAmountTests. 실제 61)",
          "MDC-023": "구현(품목·점검 결과·연결 변경 CSV, 앞자리 0·수식 막기·감사 기록, ExportTests·ProposalTests. 실데이터 복사본 승인 1건 CSV에서 앞자리 0(076100100) 그대로, 시각은 2026-12-07 15:06:42 모양(BUG-02))",
          "MDC-025": "구현(정확도 화면·API, AccuracyTests. 실제 판 16/16 일치. 업무 화면은 앞서 잰 결과를 보이고 [다시 재기]를 누를 때만 잼(12-08))",
          "MDC-026": "구현(급여 여부 조회, 실패 시 '확인할 수 없음', ReimbursementTests. 실제 호출 12-07: 활용 신청 뒤 급여 구분·상한금액이 나옴, 없는 코드는 '목록에 없음', 다시 조회 0.06초(T-36, I-24 해결))"}


def funcs_of(req_no):
    return [f for f in FUNCS if f[4] == req_no]


def apis_of(req_no):
    n = req_no.split("-")[1]
    out = []
    for a in API:
        tag = a[9]
        if a[6].startswith("(따로 만들지 않음"):   # 만들지 않은 주소는 추적하지 않음
            continue
        if req_no in tag or ("MDC-" + n) in tag:
            out.append(a[0])
        else:   # 'MDC-013~020' 같은 범위
            import re
            for m in re.finditer(r"MDC-(\d{3})~(\d{3})", tag):
                if int(m.group(1)) <= int(n) <= int(m.group(2)):
                    out.append(a[0])
            for m in re.finditer(r"MDC-(\d{3})((?:·\d{3})+)", tag):
                nums = [m.group(1)] + m.group(2).split("·")[1:]
                if n in nums and a[0] not in out:
                    out.append(a[0])
    return out


# ───────────────────────── WBS ─────────────────────────
# (WBS ID, 수준, 이름, 담당, 계획 시작, 계획 끝, 실제 시작, 실제 끝, 상태, 산출물·확인, 가중치)
# 상태: 완료 / 진행 / 예정 / 지연.  12-06 재계획: 12-04 중간 점검을 못 해 개발을 12-07~12-09로 다시 잡음. 책임자는 팀원 이름(12-17)
WBS = [
    ("1", 1, "착수·분석", "", "", "", "", "", "", "", 0),
    ("1.1", 2, "주제 조사·선정, 모델 병원·데이터 조사", "전원", "11-23", "11-30", "11-23", "11-30", "완료", "주제조사 결과, 일산병원 데이터 조사", 4),
    ("1.2", 2, "개발환경 선정(보완 v2)", "김형준·김태경", "11-30", "11-30", "11-30", "11-30", "완료", "개발환경 선정안 보완 v2", 1),
    ("1.3", 2, "요구사항 명세서 v1.0.0 · v1.1.0 보완안", "김형준·김태경·임종서", "12-01", "12-01", "12-01", "12-01", "완료", "2.요구사항명세서", 3),
    ("1.4", 2, "역할 분담 확정", "임종서", "12-01", "12-02", "12-01", "12-07", "완료", "WBS 책임자 칸(12-07 회의)", 1),
    ("2", 1, "설계", "", "", "", "", "", "", "", 0),
    ("2.1", 2, "기능정의서·화면설계·ERD·API·아키텍처 v1.0(md)", "김태경", "12-02", "12-02", "12-02", "12-02", "완료", "설계 초안(BL-1)", 3),
    ("2.2", 2, "학원 양식 산출물(1단계 12종)", "김태경·임종서", "12-06", "12-07", "12-06", "", "진행", "0~8, 11번 산출물", 3),
    ("2.3", 2, "Flyway V2: 나머지 테이블 15개 + 점검 규칙 10행", "김태경", "12-07", "12-07", "12-06", "12-06", "완료", "6.1 테이블정의서와 같게", 3),
    ("3", 1, "구현 — 공통·화면", "", "", "", "", "", "", "", 0),
    ("3.1", 2, "저장소·브랜치·PR 규칙, CI", "김태경", "12-02", "12-02", "12-02", "12-02", "완료", "CONTRIBUTING, ci.yml", 2),
    ("3.2", 2, "프로젝트 뼈대·DB 계정 분리·.env", "김태경", "12-02", "12-02", "12-02", "12-02", "완료", "MedicodeApplicationTests", 3),
    ("3.3", 2, "로그인·잠금·역할(MDC-001·002)", "지승현", "12-02", "12-02", "12-02", "12-02", "완료", "LoginTests", 3),
    ("3.4", 2, "감사 이력 부품 + DB 보호(MDC-022)", "지승현", "12-02", "12-02", "12-02", "12-02", "완료", "AuditLogProtectionTests", 2),
    ("3.5", 2, "화면 공통 틀(MDC-030)", "임종서", "12-02", "12-07", "12-02", "12-07", "완료", "layout.html, app.css · T-32 · ScreenFrameTests", 2),
    ("3.6", 2, "표준코드 검색(MDC-005)", "지승현", "12-08", "12-08", "12-06", "12-06", "완료", "T-09", 2),
    ("3.7", 2, "대시보드(MDC-024)", "지승현", "12-08", "12-09", "12-06", "12-06", "완료", "T-28 · DashboardTests", 3),
    ("3.8", 2, "이력·작업 기록, 설정·계정 화면(MDC-022·002, Should)", "김형준", "12-07", "12-07", "12-07", "12-07", "완료", "HistoryTests, SettingsTests · 김형준 버전 합침", 2),
    ("3.9", 2, "대시보드 식약처 공지 품목·품목 처리 기록(MDC-027 ③·022 ③)", "지승현", "12-07", "12-07", "12-07", "12-07", "완료", "DashboardTests, HandleTests · PR #31", 1),
    ("3.10", 2, "업무 화면(/app) 위쪽 탭 14개·회색 업무형 스타일(MDC-030)", "임종서", "12-07", "12-08", "12-07", "12-08", "완료", "SCR-12 · AppShellTests·AppApiTests · feature/ui-practical에 합침", 3),
    ("3.11", 2, "실무 UX: 오늘 할 일·일괄 처리·자주 쓰는 근거·Enter 저장(MDC-020·024·030)", "임종서·김태경", "12-08", "12-08", "12-08", "12-08", "완료", "a418b9b · AppShellTests", 1),
    ("3.12", 2, "대체 후보 화면·보고용 1쪽 요약·점검 경과 일수·보안 점검(MDC-024·027·002)", "지승현", "12-08", "12-08", "12-08", "12-08", "완료", "AlternativeTests·ReportTests·CheckAgingTests·HardeningTests · PR #44로 합침", 2),
    ('3.13', 2, "/app 실무 QA: 되돌리기 어려운 처리 막기·관리자 처리 되돌리기·내 제안, 승인 전 확인 '같은 성분(참고)'(MDC-012·020·030)", '김태경', '12-08', '12-08', '12-08', '12-08', '완료', 'PR #48·#50 · IngredientCompareTests·HandleTests', 1),
    ("4", 1, "구현 — 데이터 들여오기", "", "", "", "", "", "", "", 0),
    ("4.1", 2, "발판 데이터(품목 20개·표준코드 일부·0건 규칙 가상)", "김태경", "12-07", "12-07", "12-06", "12-06", "완료", "db/seed R__local_demo_flow · SeedDataTests", 2),
    ("4.2", 2, "표준코드 적재 Spring Batch(MDC-003)", "김태경", "12-07", "12-08", "12-06", "12-06", "완료", "T-04~06", 5),
    ("4.3", 2, "입찰 내역서 업로드·병합 → 1,803(MDC-006·007)", "김태경·임종서", "12-07", "12-08", "12-06", "12-06", "완료", "T-10·11 · BidTests", 5),
    ("4.4", 2, "두 판 비교 집계(MDC-004)", "김태경", "12-08", "12-08", "12-06", "12-06", "완료", "T-08", 2),
    ("4.5", 2, "제조사 변경 확인(MDC-021)", "지승현", "12-08", "12-09", "12-06", "12-06", "완료", "T-25 · MakerChangeTests", 2),
    ("4.6", 2, "식약처 수집 — 버튼 먼저(MDC-027)", "임종서", "12-08", "12-09", "12-07", "12-07", "완료", "T-29·30 · MfdsTests", 3),
    ("4.7", 2, "연도별 목록 비교(MDC-009, Should)", "임종서", "12-07", "12-07", "12-07", "12-07", "완료", "YearCompareTests · 2025 공고는 일산병원 누리집에서 받음", 2),
    ("4.8", 2, "표준코드 적재 다시 실행(HIST-004)", "지승현", "12-07", "12-07", "12-07", "12-07", "완료", "StdLoadTests", 1),
    ("4.9", 2, "급여 여부 조회(MDC-026, Should)", "김형준", "12-07", "12-07", "12-07", "12-07", "완료", "ReimbursementTests · 실제 호출 T-36", 1),
    ("4.10", 2, "표준코드 해마다 바뀐 양·엑셀로 망가진 파일 거절(MDC-003 ⑤)", "김형준", "12-07", "12-07", "12-07", "12-07", "완료", "StdCompareTests, StdLoadTests · PR #32 · 2024 판은 I-23", 1),
    ("4.11", 2, "식약처 직전 수집과 비교(MDC-027 ①)", "임종서", "12-07", "12-07", "12-07", "12-07", "완료", "MfdsTests · PR #33", 1),
    ("4.12", 2, "병원 약 목록 CSV 올리기(MDC-006)", "임종서", "12-07", "12-07", "12-07", "12-07", "완료", "BidCsvReaderTests·BidCsvUploadTests", 1),
    ("5", 1, "구현 — 연결·점검", "", "", "", "", "", "", "", 0),
    ("5.1", 2, "자동 연결 ①·②-1·②-2(MDC-010)", "김형준", "12-07", "12-08", "12-06", "12-06", "완료", "T-13·14 · LinkTests", 5),
    ("5.2", 2, "CHK-001(MDC-013)", "김형준", "12-08", "12-08", "12-06", "12-06", "완료", "T-18 · CheckTests", 1),
    ("5.3", 2, "CHK-003 허가 취소(MDC-014)", "김형준", "12-08", "12-08", "12-06", "12-06", "완료", "T-19 · CheckTests", 2),
    ("5.4", 2, "CHK-004 양도양수·후속 코드(MDC-015)", "김형준", "12-08", "12-09", "12-06", "12-06", "완료", "T-20 · CheckTests", 3),
    ("5.5", 2, "CHK-005 중복(그룹)(MDC-016)", "김형준", "12-09", "12-09", "12-06", "12-06", "완료", "T-21 · CheckTests", 2),
    ("5.6", 2, "Should 점검 CHK-006·010·012, 미연결 후보(MDC-011·017~019)", "김형준", "12-07", "12-07", "12-07", "12-07", "완료", "CheckShouldRulesTests, SpecAmountTests, CandidateTests · 김형준 버전 합침", 2),
    ("5.7", 2, "CHK-001 코드 대상 아님 고르기(MDC-013 ③)", "김형준", "12-07", "12-07", "12-07", "12-07", "완료", "HandleTests · PR #31", 1),
    ("6", 1, "구현 — 처리·승인", "", "", "", "", "", "", "", 0),
    ("6.1", 2, "품목 마스터 목록·상세(MDC-008)", "임종서", "12-07", "12-07", "12-06", "12-06", "완료", "T-12 · ItemTests", 3),
    ("6.2", 2, "점검 결과 처리·일괄 처리(MDC-020)", "임종서", "12-07", "12-08", "12-06", "12-06", "완료", "T-22·23 · HandleTests", 3),
    ("6.3", 2, "연결 변경 제안·승인함·승인 후 반영(MDC-012)", "임종서·지승현", "12-08", "12-09", "12-06", "12-06", "완료", "T-03·15~17 · ProposalTests", 5),
    ("6.4", 2, "자동 재점검(신규·유지·재발·해소)(MDC-020)", "지승현", "12-08", "12-09", "12-06", "12-06", "완료", "T-07·24 · 판 바뀜·공고 병합·승인·식약처 수집 뒤 자동", 3),
    ("6.5", 2, "CSV 내보내기(MDC-023, Should)", "김형준", "12-07", "12-07", "12-07", "12-07", "완료", "ExportTests, ProposalTests", 1),
    ("7", 1, "시험·통합", "", "", "", "", "", "", "", 0),
    ("7.1", 2, "중간 점검 — 발판 데이터로 흐름 한 번(M2)", "전원", "12-04", "12-07", "12-06", "12-06", "완료", "12-04 미달 → 발판 데이터 흐름 PR #12(12-06)", 1),
    ("7.2", 2, "실제 데이터 적재·통합, 기능 동결(M4)", "전원", "12-09", "12-09", "12-07", "", "진행", "실데이터 적재·통합 12-07 끝. 팀원 최신본 통합(PR #44) 뒤 develop → main 합침(12-08, #45~#55). 기능 동결·v1.0.0-rc는 12-09", 3),
    ("7.3", 2, "쿼리 테스트(6.3)", "김태경·김형준", "12-09", "12-10", "12-07", "12-07", "완료", "6.3.쿼리테스트 Q01~Q23, 실데이터 복사본", 2),
    ("7.4", 2, "통합테스트 실행·결함 수정(12)", "전원", "12-09", "12-10", "12-07", "12-07", "완료", "12.통합테스트결과 T-01~T-36 통과 35·부분 1(팀원 PC), 결함 4건(BUG-01~04) 수정(PR #34 · #35)", 4),
    ("7.5", 2, "정확도 측정(MDC-025, Should 1순위)", "김형준", "12-10", "12-10", "12-07", "12-07", "완료", "AccuracyTests · /checks/accuracy, 실제 판 16/16", 1),
    ("7.6", 2, "업무 흐름 점검 U-01~17(점검 → 제안 → 승인, 공고·후보·검색·CSV·설정)", "김태경", "12-07", "12-07", "12-07", "12-07", "완료", "PR #37~40, 메인 DB 복사본에서 밟아 봄", 2),
    ("7.7", 2, "전 기능 QA(업무 화면 탭·역할별)·견고성 QA(동시성·바깥 API 장애·대용량·보안 입력)", "김태경·지승현", "12-08", "12-08", "12-08", "12-08", "완료", "표시·권한 12 + 견고성 6 고침(결함 BUG-08 · BUG-09~12, 나머지 2는 안내 보강), 시험 157개 통과(744babd)", 2),
    ("8", 1, "종료", "", "", "", "", "", "", "", 0),
    ("8.1", 2, "산출물 현행화(화면 캡처·테이블·API를 실제 코드로)", "김태경·임종서", "12-10", "12-10", "12-08", "", "진행", "12-08: API 95행(코드 주소 90개 모두)·테이블 19개·시험 204개로 맞춤. 화면 캡처는 남음", 2),
    ("8.2", 2, "결과보고서·업무 흐름 QA 결과 정리", "임종서·김태경", "12-10", "12-11", "12-07", "", "진행", "13.결과보고서 v0.5 · 13.1 발표 v1.2(12-08). 멘토·점수·느낀 점은 각자", 3),
    ("8.3", 2, "개발소스·형상관리보고서·기준선 목록", "지승현", "12-10", "12-11", "", "", "예정", "15·16·17", 2),
    ("8.4", 2, "최종 QA·제출(BL-4)", "전원", "12-11", "12-11", "", "", "예정", "main v1.0.0", 1),
    ("9", 1, "관리(매일)", "", "", "", "", "", "", "", 0),
    ("9.1", 2, "일일보고서", "임종서", "11-24", "12-11", "11-24", "", "진행", "9.일일보고서(Drive)", 1),
    ("9.2", 2, "이슈·리스크 관리대장 갱신", "임종서", "12-02", "12-11", "12-02", "", "진행", "11.이슈리스크", 1),
]
MILESTONES = [
    ("12-02", "M1 뼈대 · BL-1 설계", "완료", "4명 PC에서 로그인 화면, V1(사용자·감사), CI 통과"),
    ("12-04", "M2 중간 점검 · BL-2", "지연 → 12-07 저녁", "발판 데이터로 연결 → 점검 → 처리 → 제안 → 승인 → 재점검 한 번"),
    ("12-08", "M3 Must 완성", "완료(12-07)", "Must 23개가 화면에서 돈다(Should 8개도 구현)"),
    ("12-09 정오", "M4 기능 동결 · BL-3", "예정", "실제 데이터(1,803)로 전체 흐름, develop → main, v1.0.0-rc"),
    ("12-10", "M5 시험 완료", "예정", "통합테스트 판정, 결함 정리, 산출물 현행화"),
    ("12-11", "M6 제출 · BL-4", "예정", "최종 QA, 제출, main v1.0.0"),
]
WBS_BASE = "12-08"   # 기준일

# ───────────────────────── 이슈·리스크 ─────────────────────────
# 이슈: (ID, 날짜, 내용, 영향, 담당, 기한, 상태, 조치, 근거)
ISSUES = [
    ("I-01", "12-01", "산출물 두 갈래: 11-26 설계(v0.1, 약 변경 관리)와 12-01 요구사항(MDC, 정합성 점검) 범위가 다름", "설계·개발 어긋남", "김태경", "12-02", "해결", "설계 산출물을 MDC 기준 v1.0으로 다시 씀, v0.1은 이전판", "CR-01"),
    ("I-02", "12-01", "역할 분담 미정", "개발 시작·브랜치 이름·WBS 담당 칸", "임종서", "12-02", "해결", "12-07 회의에서 확정, WBS·추적표 담당 칸을 이름으로 채움", "Slack #기타 12-01 개발 계획"),
    ("I-03", "12-01", "정답표 기준: 명세서 점검 숫자(취소 7, 양도양수 31, 중복 9그룹 등)가 1,859개 기준으로 보이는데 Must는 1,803개", "시험 기대 값", "B", "12-08", "해결", "12-07 실데이터로 1,803개만 다시 셈: CHK-001 17 · CHK-003 7(공고 전 6) · CHK-004 31(우선 15·전환 중 14·공고 후 2) · CHK-005 9그룹 21개 · CHK-006 1로 1,859개와 같음. CHK-012만 59(1,859개는 61, I-21)", "6.3.쿼리테스트 Q15, 12.통합테스트결과 T-18~21"),
    ("I-04", "12-01", "로그인 잠금 횟수·시간 미정(MDC-001 전제조건)", "구현", "D", "12-02", "해결", "5회 실패 시 10분 잠금으로 구현(시연 계정 설정값), LoginTests", "develop 4c45fe2"),
    ("I-05", "12-01", "같은 원내코드 값이 공고마다 다를 때 우선순위(MDC-007 전제조건)", "병합 결과", "A", "12-07", "열림", "제안: 게시일이 늦은 공고 값", "기능정의서 FN-07"),
    ("I-06", "12-01", "식약처 API 실제 응답(품목기준코드 포함 여부) 미확인(MDC-027 전제조건)", "대조 순서", "A", "12-08", "해결", "12-07 실제 호출로 확인: 두 API 모두 품목기준코드(ITEM_SEQ 9자리)와 표준코드(여럿, 쉼표)가 있음. 공급중단은 보고 번호가 고유 값, 회수는 고유 값이 없어 값들을 이은 SHA-1. type=json, 500행씩", "공공데이터포털 15057899·15059114 · MfdsParseTests · 임종서 12-07 직접 호출 메모(전체 1,361 · 960건, 같음)"),
    ("I-07", "12-02", "기능정의서·시연 v0.1 숫자가 747개 기준", "혼동", "김태경", "12-02", "해결", "v1.0은 1,803개 기준", ""),
    ("I-08", "12-02", "Maven Central 429(요청 너무 많음)로 CI 빌드 한 번 실패", "PR 확인 지연", "김태경", "12-02", "해결", "일시적 오류 → Re-run failed jobs로 통과. 가이드 '자주 막히는 곳'에 기록", "PR #1"),
    ("I-09", "12-02", "무료 조직에서 비공개 저장소는 브랜치 보호 규칙을 쓸 수 없음(403)", "main·develop 보호", "김태경", "12-02", "해결", "저장소를 공개로 바꾸고 규칙 적용(원본 데이터·비밀값은 저장소 밖)", "형상관리 가이드 v1.1"),
    ("I-10", "12-06", "팀원 3명의 저장소 권한이 '읽기'라 브랜치 push·PR 불가", "팀원 개발 시작 불가", "김태경", "12-06", "해결", "3명을 쓰기(write)로 올림. develop·main 보호 규칙은 그대로", "GitHub collaborators"),
    ('I-11', '12-06', '12-04 중간 점검(M2) 미달: 기능 코드가 뼈대뿐', '기능 동결까지 3일', 'C(PM)', '12-08', '해결', '기능 31개 + 업무 화면(/app)을 12-06~12-08에 구현하고 develop → main까지 합침(PR #44~#55). 늦어진 점검은 12-07 실데이터 통합으로 대신함', '4.WBS 7.1·7.2'),
    ("I-12", "12-06", "12-02 이후 Slack에 저장소·규칙 안내가 없음, 팀원 반응 없음", "팀원이 시작 방법을 모름", "C(PM)", "12-07", "열림", "README·DEVELOPMENT 링크와 역할 확정 요청 공지, 베이스라인 진행 정리(docs/베이스라인_진행정리.md) 공유", "12-06 임종서 요구사항 공식본 v0.2.0 게시(반영함). 저장소 안내는 아직"),
    ("I-13", "12-06", "심평원 2026-08-31판에 없는 날짜 5행(양도양수종료일자 '20111131' 등)", "그대로면 5행이 빠져 309,884행", "D", "12-06", "해결", "그 달 마지막 날로 맞춰 적재(원본은 raw_line 보존) → 309,889행 전부 적재", "StdCsvFormatTests"),
    ("I-14", "12-06", "표준코드 이름 검색이 31만 행에서 3.7초", "화면 응답 느림", "D", "12-06", "해결", "계산 열 search_text·is_ended + 인덱스, 먼저 100건 id만 고르기 → 0.1~0.5초. 880처럼 너무 짧은 코드는 안내만", "V20261206_1130"),
    ("I-15", "12-06", "판 비교 15,014개의 정의가 문서에 없고, 비율 4.92%가 15,014 / 305,522 = 4.914%와 맞지 않음", "시연·통합테스트(T-08) 기대값이 흔들림", "D", "12-06", "해결", "실제 두 판으로 정의를 찾음: 두 판에 모두 있는 코드 중 새로 취소·새로 양도양수 종료·업체명 표기 변경(중복 없이) = 15,014. 비율은 이전 판 대비 4.91%로 표시. 업체명 11,488건 중 표기만 바뀐 것을 빼면 876건(12-06 첫 계산 1,222건, 업체명 정리 규칙 보완 I-19 뒤 876)이라 따로 보여 줌. 요구사항 원문 4.92%는 4.91%로 고침", "StdCompareTests, V20261206_1500"),
    ("I-16", "12-06", "대시보드 '공고 전 상태 변경' 카드의 세는 기준이 문서에 없음", "카드 숫자가 점검 기능과 어긋날 수 있음", "B", "12-08", "해결", "CHK-003·004 중 우선 검토(priority_flag URGENT)이고 미처리인 품목 수로 구현. 점검 엔진이 공고 전 취소(CHK-003)와 공고 전 종료·입찰 후보 없음(CHK-004)에 URGENT를 넣음 → 실제 6 + 15 = 21", "DashboardMapper.xml, CheckRules, CheckTests"),
    ("I-17", "12-06", "공고 병합에서 값이 다를 때의 규칙이 문서에 '게시일이 늦은 공고 값'뿐", "수시형 공고엔 제형·퇴장방지 열이 없어 앞 값이 지워질 수 있음", "A", "12-08", "열림", "늦은 공고 값을 쓰되 그 공고 양식에 없는 값(NULL)은 앞 값을 두고, 보험코드는 늦은 행 값 그대로(없음이면 비움), 퇴장방지는 한 번이라도 있으면 표시로 구현. A 확인 필요", "BidMergeService, BidTests"),
    ("I-18", "12-06", "추가 공고 2026-07-24_11868은 '그룹' 열이 없어 열이 한 칸 밀림. 재입찰 공고는 파일 이름만으로 추가 공고와 구분 안 됨", "열 위치로 읽으면 값이 엉뚱한 칸에 들어감", "D", "12-06", "해결", "머리글 이름으로 열을 찾음. 이름에 날짜만 있으면 정기형 양식은 재입찰, 수시형은 추가 공고로 짐작(화면에서 바꿀 수 있음)", "BidExcelReader, BidTests"),
    ("I-19", "12-06", "②-2 업체명 비교의 정답표(일치 137 / 불일치 12 / 비교 불가 14)를 다시 만들 수 없음. 병원 쪽 업체명을 어디서 가져오는지 문서에 없음", "T-13 기대값이 흔들림", "B", "12-08", "해결", "팀 대조 스크립트 규칙으로 맞춤 → 실제 일치 137 / 다름 12 / 비교 불가 14(정답표와 같음). ① 병원 쪽 업체명은 입찰 후보 1번의 제품코드가 보험코드와 같을 때만 그 입찰선정회사1(수시형은 제약회사), 아니면 비교 불가 ② 업체명 정리에 쉼표·붙임표(-) 지우기와 영문 소문자를 더함(사노피-아벤티스 7건이 같음으로) ③ 정리한 두 값 중 한쪽이 다른 쪽을 포함하면 같음. 이미 적재한 판의 정리 값은 V20261206_1900이 고침. 앞 구현(후보 중 같은 코드의 회사, 붙임표 그대로)은 135 / 19 / 9였음. 남은 다름 12 = 이름 바뀐 회사 7(한국희귀의약품센터 → 한국희귀필수의약품센터) + 실제로 다른 회사 5", "CompanyNames, BidExcelReader, LinkAutoService, V20261206_1900"),
    ("I-20", "12-06", "②-2 업체명 비교의 '한쪽이 다른 쪽을 포함하면 같음' 규칙은 짧은 이름이 긴 이름 안에 들어가면 다른 회사도 같다고 봄(예: '시연제약'과 '다른시연제약')", "다른 회사 포장에 자동 연결될 수 있음", "B", "12-08", "열림", "팀 대조 규칙 그대로 구현(I-19). 실제 1,803개에선 포함 판정을 빼도 137 / 12 / 14로 같아 지금은 영향 없음. 발판 데이터는 겹치지 않는 이름으로 피함. 포함 판정을 둘지(정답표 근거) 같을 때만으로 좁힐지 B·팀 확인 필요", "CompanyNames.same, R__local_demo_flow"),
    ("I-21", "12-07", "MDC-019(CHK-012) 완료 확인 값이 261건인데, 단위만 다른 값(0.2MG = 200마이크로그램)과 농도·포장 부피를 숫자만 보고 잡은 오탐이 대부분", "시험 기대 값·발표 숫자", "B", "12-09", "해결", "함량을 mg·ml·IU·농도로 바꿔 같은 종류끼리만 비교 → 실제 61건. 요구사항 명세서 확인 값을 61로 바꿈(0.8.0, 12-17)", "CheckRules, SpecAmountTests, PR #24"),
    ("I-22", "12-07", "year_list 테이블(V20261206_0111)을 만들어 두었지만 연도별 비교는 bid_item에서 그때그때 세서 쓰지 않음", "테이블정의서와 코드가 어긋나 보임", "A", "12-09", "열림", "테이블정의서 비고에 '쓰지 않음' 표시. 지울지(새 마이그레이션) 둘지 팀 확인 필요", "YearCompareService, PR #28"),
    ("I-23", "12-07", "공공데이터포털 표준코드 2024-10-14 판 공식 파일부터 표준코드 298,183개가 모두 뒤 7자리 0(13자리가 숫자로 바뀐 모양, 서로 다른 값 103개)", "2024 → 2025 해마다 바뀐 양을 보일 수 없음. 그대로 올리면 중복 키로 적재가 중간에 실패", "A", "12-09", "열림", "적재 전 검사를 넣어 판을 만들지 않고 이유를 알려 줌. 해마다 바뀐 양은 2025-10-31 → 2026-08-31 한 구간으로 시연. 심평원에 원본을 문의할지 팀 확인 필요", "공공데이터포털 15067462 2024-10-14 판, StdCsvFormat.checkCodes, PR #32"),
    ("I-24", "12-07", "급여 여부 조회(MDC-026) 실제 호출에서 '인증 키가 이 API에 등록되지 않음'. 공공데이터포털 키는 식약처 API만 활용 신청됨", "실데이터로 급여 여부를 못 보여 줌(화면은 '확인할 수 없음'과 신청 안내)", "A", "12-09", "해결", "12-07 키 주인이 공공데이터포털에서 활용 신청 → 코드 수정 없이 실제 호출 성공(급여 구분·상한금액 표시, 없는 코드는 '목록에 없음', 앞자리 0 코드도 찾음)", "12.통합테스트결과 T-36, 품목 상세 급여 여부"),
    ("I-25", "12-07", "현재 판을 지난 판으로 바꿨다가 되돌리면, 지난 판에서 해소된 결과가 '재발'로 돌아와 처리 상태가 미처리로 바뀜", "시연 ④에서 판을 오가면 처리한 건이 다시 미처리로 보임", "C", "12-09", "열림", "규칙대로 동작(원인이 다시 생기면 재발 → 미처리, MDC-020). 시연은 2025-10-31 → 2026-08-31 한 번만 바꾸고, 처리 시연은 바꾼 뒤에 함", "실데이터 검증 12-07(재발 15건)"),
]
ISSUES += [
    ("I-26", "12-08", "화면이 두 갈래: 메뉴 화면(Thymeleaf, SCR-02~11)과 업무 화면(/app, SCR-12, 임종서). 같은 JSON API를 써서 기능은 같음", "제출·QA 기준 화면, 화면설계서 캡처 대상이 흔들림", "D", "12-09", "열림", "로그인 뒤 첫 화면은 /app. 메뉴 화면은 그대로 둠. 어느 쪽을 제출 기준으로 할지 팀 확인 필요", "AppShellController, SecurityConfig(로그인 뒤 /app)"),
    ('I-27', '12-08', '팀원 브랜치가 따로 감: 지승현 PR #42(대체 후보 /links/alternatives, 보고용 요약 /reports/summary, 오늘 할 일, 보안·잠금 수정 등 20커밋)가 develop·feature/ui-practical에 없음. 업무 화면은 PR #41(feature/ui-jongseo)로 develop에 아직 안 들어감', '기능·문서가 브랜치마다 다름', 'C(PM)', '12-08', '해결', '12-08 팀원 최신본(지승현 PR #42 20커밋, 김형준 fa31d7c, 임종서 업무 화면)을 TKKIM에 합쳐 PR #44로 develop, 이어 main에 넣음. 전체 시험 통과(CI)', 'PR #44·#45'),
    ("I-28", "12-08", "common 패키지에 새 파일 2개(Concurrency·ErrorAdvice, 동시 수정 409·다시 하기)", "공용 파일 규칙(AGENTS.md 3절 6)", "D", "12-08", "열림", "슬랙에 알림 필요", "744babd"),
    ('I-29', '12-08', '표준코드 제품명 HTML 문자 정리 마이그레이션의 원래 이름 V20261207_1600이 지승현 님 V20261208_* 보다 앞이라, 그것을 이미 적용한 DB에서 Flyway 순서 오류', '팀원 DB 기동 실패', 'D', '12-08', '해결', '파일 이름을 V20261208_1100으로 뒤로 옮겨 합침(develop에 들어가기 전이라 규칙 위반 아님)', '3c877d2'),
    ('I-30', '12-08', "API 명세서에 코드에 없는 주소 2개(/api/me, /admin/audit)가 '반영됨'으로 남고, 화면 폼 제출·새 화면 16개가 빠져 있었음", '산출물과 코드가 어긋남', 'D', '12-08', '해결', '코드의 매핑 90개와 하나하나 맞춤 → 95행(로그인·로그아웃 2 + 만들지 않음 3 포함)', '7.api명세서'),
]
# 리스크: (ID, 내용, 가능성, 영향, 등급, 대응, 징후, 담당, 상태)
RISKS = [
    ("R-01", "일정 넘침(남은 개발일 2.5일)", "상", "상", "높음", "Must만, WBS 줄이는 순서(화면 얇게 → 수집 버튼만 → 비교 집계만 → 후속 코드 후보 표시만)", "12-07 저녁 M2 미달", "C(PM)", "진행"),
    ("R-02", "자동 연결(B)이 늦어 점검·처리(C)가 멈춤", "중", "상", "높음", "발판 데이터로 따로 개발, 테이블로만 주고받기", "12-08 오전까지 item_link 비어 있음", "B, C", "열림"),
    ("R-03", "표준코드 31만 행 적재가 느림", "중", "중", "중간", "청크 적재, 인덱스는 적재 뒤. 시연은 전날 적재", "1판 적재 5분 넘음", "A", "열림"),
    ("R-04", "일산 자료 저작권", "하", "상", "중간", "원본은 저장소·발표에 안 올림, '가상 병원' 표기, 집계 숫자만", "원본 파일이 git status에 보임", "전원", "열림"),
    ("R-05", "비밀값(DB 비밀번호·API 키) 저장소 유출", "중", "상", "높음", ".env 한 곳 + .gitignore, PR 점검표, 공개 저장소라 더 주의", "커밋에 .env·키 모양 문자열", "전원", "열림"),
    ("R-06", "식약처 API 장애·변경", "중", "중", "중간", "[지금 수집] 버튼, 원문 보관(raw_json), 실패해도 수집 기록·마지막 성공 시각 표시, 저장된 공지로 [다시 대조]", "502·빈 응답·XML 오류 응답", "A", "대응함"),
    ("R-07", "Flyway 파일 이름 충돌(여러 명이 동시에 추가)", "하", "중", "낮음", "파일 이름을 만든 시각(V날짜_시각)으로, 합친 파일은 안 고침, CI가 순서 검사", "checksum mismatch", "D", "대응함"),
    ("R-08", "승인 단계의 실무 근거가 약함", "중", "중", "중간", "'설계상 안전장치'로 설명. 결정 기구는 약사위원회", "발표 질문", "C", "열림"),
    ("R-09", "Spring Boot 4.1 자료가 적음", "중", "중", "중간", "공식 문서·생성기 결과 기준, 뼈대·시험으로 먼저 확인", "빌드 오류", "D", "대응함"),
    ("R-10", "팀원 개발 환경 준비 지연(Docker·Git)", "중", "중", "중간", "DEVELOPMENT.md 1절대로, JDK 설치 불필요, 막히면 Slack", "12-07 오전 bootRun 실패", "전원", "열림"),
    ("R-11", "공개 저장소라 팀 밖에서 코드·문서가 보임", "중", "하", "낮음", "병원 원본·직원 이름·비밀값은 넣지 않음(AGENTS.md 3절)", "", "전원", "수용"),
]
CHANGES = [
    ("CR-01", "12-01", "범위를 정합성 점검 중심으로, 역할을 담당자·승인자·관리자로", "승인(팀)", "요구사항 v1.0.0, 설계 v1.0"),
    ("CR-02", "12-01", "제안자 ≠ 승인자 Should → Must", "승인(팀)", "MDC-002·012"),
    ("CR-03", "12-01", "원내 약 목록 747 → 1,803(Must) / 1,859(Should)", "승인(보완안)", "MDC-006·007"),
    ("CR-04", "12-02", "PR 리뷰 1명 → 본인이 확인하고 직접 합침, CI는 실패해도 알림만", "승인(사용자)", "CONTRIBUTING, 형상관리 가이드 v1.1"),
    ("CR-05", "12-02", "audit_log 보호: 테이블별 권한 → 트리거 + 계정 분리(MariaDB 11.8 DENY 없음)", "반영", "MDC-022, 테이블정의서"),
    ("CR-06", "12-06", "산출물을 학원 양식으로 만들어 GitHub(docs/산출물)에 둠, Drive 업로드는 하지 않음", "승인(사용자)", "산출물 전체"),
    ("CR-07", "12-06", "기본 흐름이 먼저 도는 베이스라인부터 올리고(WBS 4~6), 맡은 사람이 이어받아 다듬고 시험·발표를 맡음", "승인(사용자)", "WBS, README 현재 상태"),
    ("CR-08", "12-06", "요구사항 정본을 팀 공식본 v0.2.0(12-06 #산출물, v1.0.0 + v1.1.0 보완 합본)으로. 구현과 다른 점은 '구현 메모'로 표시", "반영", "2.요구사항명세서, src/requirements_v0.2.0.json"),
]
CHANGES += [
    ("CR-09", "12-07", "화면을 업무형(로그인 뒤 /app, 위쪽 탭 14개·회색 스타일)으로. 기존 메뉴 화면은 그대로 둠", "반영(feature/ui-practical)", "MDC-030, 화면설계서 SCR-12, API APP-001·002"),
    ('CR-10', '12-08', '팀원 브랜치를 사람마다 하나로(김태경 = TKKIM), 각자 끝까지 만든 뒤 통합본을 develop → main으로 합침', '승인(사용자)', 'CONTRIBUTING, PR #44·#45'),
    ('CR-11', '12-08', "관리자 '처리 되돌리기'(사유 필수, 감사 CHECK_REOPEN)와 승인 전 확인 '같은 성분(참고)' 추가. 승인은 막지 않고 안내만", '반영', 'MDC-012·020, API CHECK-014, PR #48·#50'),
]
# 결함: (ID, 발견 시험, 내용, 심각도, 담당, 상태)
DEFECTS = [
    ("BUG-01", "T-15·T-24", "지난해(2025) 공고를 연도별 비교용으로 올린 뒤 재점검하면 CHK-006이 해가 바뀌며 코드가 바뀐 약 90건까지 '공고마다 다른 보험코드'로 잡음(1 → 92). 병합처럼 가장 늦은 해 공고만 보게 고침(제조사 변경 판정도)", "높음", "B", "해결(PR #35)"),
    ("BUG-02", "T-33", "CSV 시각이 2026-12-07T15:06:42 모양(가운데 T). 2026-12-07 15:06:42로 고침", "낮음", "C", "해결(PR #35)"),
    ("BUG-03", "T-09", "표준코드 이름 일부 검색이 드문 이름에서 0.9~1.1초(건수 세기와 목록 읽기가 31만 행 인덱스를 두 번 훑음). 첫 쪽이 100건보다 적으면 건수를 따로 세지 않게 고침 → 0.1초 안팎", "중간", "D", "해결(PR #35)"),
    ("BUG-04", "MDC-030", "1440px 화면에서 품목·점검·표준코드 검색 표가 가로로 넘침(원본 제품명의 &nbsp; 글자, 본문 칸이 표 너비만큼 늘어남)", "중간", "D", "해결(PR #34)"),
    ("BUG-05", "업무 흐름 점검(12-07)", "연결 후보(MDC-011) 계산이 현재 판 30만 행 LIKE 검색이라 연결 현황·품목 연결 탭이 3.6초. 상태가 같으면 지난 결과를 다시 쓰게 고침 → 0.17초", "중간", "B", "해결(PR #39)"),
    ("BUG-06", "업무 흐름 점검(12-07)", "권한 없는 화면이 영문 Whitelabel Error Page. 한글 오류 화면(403·404·4xx·5xx)으로", "낮음", "D", "해결(PR #39)"),
    ("BUG-07", "업무 흐름 점검(12-07)", "판을 바꾼 직후 '최근 점검'이 식약처 대조(EXT만) 결과를 보여 줌. CHK 점검을 보여 주고 계기를 말로", "낮음", "C", "해결(PR #39)"),
    ("BUG-08", "전 기능 QA(12-08)", "업무 화면(/app) 표시·권한 12가지: 시연용 데이터 표시 빠짐, 식약처 수집 상태 '[object Object]', 점검 근거 JSON 그대로, 승인자에게 처리 저장 버튼 보임 등", "중간", "임종서", "해결(5cfe9ef)"),
    ("BUG-09", "견고성 QA(12-08)", "같은 품목에 동시에 제안하면 대기 제안이 여러 건 생김. 제안 받을 때 품목 행을 먼저 잠금", "높음", "C", "해결(744babd)"),
    ("BUG-10", "견고성 QA(12-08)", "동시 수정 때 MariaDB 1020(스냅샷 격리)이 500으로 나감. 결재는 409 '이미 결재됨', 그 밖은 공통 409 안내", "중간", "D", "해결(744babd)"),
    ("BUG-11", "견고성 QA(12-08)", "재점검이 겹치면 늦은 쪽이 실패. 승인·다시 점검·처리·병합·자동 재점검·식약처 대조를 처음 포함 3번까지 실행(다시 2번)", "중간", "C", "해결(744babd)"),
    ("BUG-12", "견고성 QA(12-08)", "로그인 아이디가 50자를 넘으면 이력 기록 실패·500. AuditService가 열 길이에 맞춰 자름", "낮음", "D", "해결(744babd)"),
    ('BUG-13', '팀원 최신본 통합(12-08)', '업무 화면 글자 바꾸기(esc)가 작은따옴표를 바꾸지 않아 속성 값 안에서 깨질 수 있음', '중간', '지승현', '해결(6f79401)'),
    ('BUG-14', '팀원 최신본 통합(12-08)', '표준코드 제품명에 &nbsp; 등 HTML 문자가 그대로 보임. 앞으로 적재하는 판은 실제 글자로, 이미 적재한 판은 V20261208_1100으로 정리(raw_line은 그대로)', '낮음', '김형준·김태경', '해결(3c877d2)'),
    ('BUG-15', '통합 뒤 확인(12-08)', "점검 결과 검색어를 LIKE용으로 바꾼 값이 화면 모델에 들어가 다음 쪽·처리 뒤·CSV 링크에서 한 번 더 바뀜('5%' 검색이 2쪽부터 0건). CHK-005 CSV를 '오래 걸린 순'으로 놓으면 같은 그룹이 흩어짐", '중간', '김태경', '해결(0c831af)'),
    ('BUG-16', '실무 QA(12-08)', "업무 화면 처리 저장이 Enter 한 번으로 확정, 확인 창 기본 단추가 '예'라 Enter 연타로 승인·판 전환이 확정됨, '미처리' 목록에 해소된 줄이 섞여 대시보드 건수와 다름", '높음', '김태경', '해결(PR #48)'),
    ('BUG-17', '실무 QA(12-08)', '페이지형 화면 위쪽 메뉴 탭이 170px 높이로 늘어남(왼쪽 세로 막대용 flex-basis가 남음)', '낮음', '김태경', '해결(PR #54)'),
]


# 6.3 쿼리 테스트(12-07, 검증용 DB = 실데이터 복사본). (ID, 테이블, 컬럼, 쿼리, 설명, 예상, 실제, 초, 계정, 종류)
# 쓰기 시험은 트랜잭션 안에서 하고 되돌림. 스크립트: 개인 작업 폴더 qtest.py
QTEST_DATE = "2026-12-07"
QTEST = [
 [
  "Q01",
  "std_code_version",
  "base_date, row_count",
  "SELECT row_count FROM std_code_version WHERE base_date='2026-08-31'",
  "2026-08-31 판 적재 행 수",
  "309,889행",
  "309,889",
  0.001,
  "root",
  "read"
 ],
 [
  "Q02",
  "std_code",
  "version_id, std_code",
  "INSERT INTO std_code (version_id, std_code, product_name, raw_line) SELECT version_id, std_code, product_name, raw_line FROM std_code WHERE version_id=2 LIMIT 1",
  "같은 판에 같은 표준코드 다시 넣기(UNIQUE uk_std_code)",
  "중복 키 오류",
  "1062 Duplicate entry '2-8800500000102' for key 'uk_std_code'",
  0.004,
  "root",
  "error"
 ],
 [
  "Q03",
  "std_code",
  "product_code",
  "SELECT COUNT(*) FROM std_code WHERE version_id=2 AND product_code LIKE '0%' AND CHAR_LENGTH(product_code)=9",
  "앞자리 0인 제품코드가 문자열 그대로 남음(MDC-029)",
  "0으로 시작하는 9자리 코드가 있음",
  "3,389",
  0.005,
  "root",
  "read"
 ],
 [
  "Q04",
  "std_code",
  "search_text, is_ended",
  "SELECT std_id FROM std_code WHERE version_id=2 AND is_ended=0 AND search_text LIKE '%타이레놀%' LIMIT 100",
  "이름 검색(계산 열 인덱스 ix_std_search), 처음 100건",
  "0.5초 안",
  "28행",
  0.399,
  "root",
  "read"
 ],
 [
  "Q05",
  "std_code",
  "std_code, cancel_date, transfer_end_date, company",
  "SELECT COUNT(*) FROM std_code a JOIN std_code b ON b.version_id=2 AND b.std_code=a.std_code WHERE a.version_id=3 AND ((a.cancel_date IS NULL AND b.cancel_date IS NOT NULL) OR (a.transfer_end_date IS NULL AND b.transfer_end_date IS NOT NULL) OR NOT (a.company <=> b.company))",
  "두 판 비교(2025-10-31 → 2026-08-31) 바뀐 코드 수",
  "15,014개",
  "15,014",
  1.385,
  "root",
  "read"
 ],
 [
  "Q06",
  "hospital_item",
  "hosp_code",
  "INSERT INTO hospital_item (hosp_code, first_notice_id) SELECT hosp_code, first_notice_id FROM hospital_item LIMIT 1",
  "같은 원내코드 두 번 넣기(UNIQUE uk_hospital_item_hosp_code)",
  "중복 키 오류",
  "1062 Duplicate entry 'DEMO01' for key 'uk_hospital_item_hosp_code'",
  0.003,
  "root",
  "error"
 ],
 [
  "Q07",
  "hospital_item, bid_item",
  "hosp_code",
  "SELECT COUNT(*) FROM (SELECT DISTINCT h.item_id FROM hospital_item h JOIN bid_item b ON b.hosp_code = h.hosp_code JOIN bid_notice n ON n.notice_id = b.notice_id WHERE n.notice_no IN ('11449','11450') AND b.error_reason IS NULL) x\nSELECT COUNT(*) FROM hospital_item WHERE is_demo=0",
  "병합 원내코드 수: Must(본공고+퇴장방지) / 전체 공고 19건",
  "1,803 / 1,859",
  "1,803 / 1,859",
  0.008,
  "root",
  "read"
 ],
 [
  "Q08",
  "item_link",
  "link_method, is_current",
  "SELECT link_method, COUNT(*) FROM item_link l JOIN hospital_item h USING(item_id) WHERE l.is_current AND h.is_demo=0 GROUP BY link_method ORDER BY link_method",
  "자동 연결 결과(1,859개, 현재 연결)",
  "① 1,602 · ②-1+②-2 240 · 없음 17",
  "MANUAL 1, NONE 17, PACK_CHECK 26, PACK_OK 146, PRODUCT 1602, REP 67",
  0.003,
  "root",
  "read"
 ],
 [
  "Q09",
  "item_link",
  "link_method, is_current",
  "SELECT link_method, COUNT(*) FROM item_link l WHERE l.is_current AND l.item_id IN (SELECT DISTINCT h.item_id FROM hospital_item h JOIN bid_item b ON b.hosp_code = h.hosp_code JOIN bid_notice n ON n.notice_id = b.notice_id WHERE n.notice_no IN ('11449','11450') AND b.error_reason IS NULL) GROUP BY link_method ORDER BY link_method",
  "자동 연결 결과(Must 1,803개)",
  "① 1,557 · ②-1 66 · ②-2 163(일치 137·다름 12·비교 불가 14) · 없음 17",
  "MANUAL 1, NONE 17, PACK_CHECK 26, PACK_OK 137, PRODUCT 1557, REP 65",
  0.011,
  "root",
  "read"
 ],
 [
  "Q10",
  "item_link",
  "link_method",
  "UPDATE item_link SET link_method='AUTO' WHERE link_id=(SELECT MIN(link_id) FROM (SELECT link_id FROM item_link) t)",
  "허용하지 않은 연결 방식 넣기(CHECK ck_item_link_method)",
  "CHECK 오류",
  "4025 CONSTRAINT `ck_item_link_method` failed for `medicode_verify`.`item_link`",
  0.001,
  "root",
  "error"
 ],
 [
  "Q11",
  "link_proposal",
  "proposed_by, decided_by",
  "UPDATE link_proposal SET decided_by=proposed_by WHERE proposal_id=1",
  "제안한 사람이 결재(CHECK ck_link_proposal_two_person, MDC-002)",
  "CHECK 오류",
  "4025 CONSTRAINT `ck_link_proposal_two_person` failed for `medicode_verify`.`link_proposal`",
  0.001,
  "root",
  "error"
 ],
 [
  "Q12",
  "check_result",
  "rule_id",
  "INSERT INTO check_result (rule_id, item_id, group_key, cause_value, first_run_id, last_run_id, run_state, status) SELECT 'CHK-099', item_id, '', cause_value, first_run_id, last_run_id, 'NEW', 'OPEN' FROM check_result LIMIT 1",
  "없는 규칙 번호로 결과 넣기(FK fk_check_result_rule)",
  "FK 오류",
  "1452 Cannot add or update a child row: a foreign key constraint fails (`medicode_verify`.`check_result`, CONSTRAINT `fk_check_result_rule` FOREIGN KEY (`rule_id`) REFERENCES `check_rule` (`rule_id`))",
  0.003,
  "root",
  "error"
 ],
 [
  "Q13",
  "check_result",
  "rule_id, item_id, group_key",
  "INSERT INTO check_result (rule_id, item_id, group_key, cause_value, first_run_id, last_run_id, run_state, status) SELECT rule_id, item_id, group_key, cause_value, first_run_id, last_run_id, 'NEW', 'OPEN' FROM check_result LIMIT 1",
  "같은 규칙·품목 결과 두 번(UNIQUE uk_check_result)",
  "중복 키 오류",
  "1062 Duplicate entry 'CHK-001-12-' for key 'uk_check_result'",
  0.003,
  "root",
  "error"
 ],
 [
  "Q14",
  "check_result",
  "rule_id, run_state, priority_flag",
  "SELECT r.rule_id, COUNT(*) items, COUNT(DISTINCT NULLIF(r.group_key,'')) grp FROM check_result r JOIN hospital_item h USING(item_id) WHERE h.is_demo=0 AND r.run_state <> 'RESOLVED' GROUP BY r.rule_id ORDER BY r.rule_id",
  "점검 결과(1,859개, 해소 아닌 것): 규칙별",
  "CHK-003 7 · CHK-004 31 · CHK-005 9그룹 21개 · CHK-006 1",
  "CHK-001 17 · CHK-003 7 · CHK-004 30 · CHK-005 9그룹 21개 · CHK-006 1 · CHK-012 61 · EXT-001 96 · EXT-002 27",
  0.002,
  "root",
  "read"
 ],
 [
  "Q15",
  "check_result",
  "rule_id, run_state, priority_flag",
  "SELECT r.rule_id, r.priority_flag, COUNT(*) items, COUNT(DISTINCT NULLIF(r.group_key,'')) grp FROM check_result r WHERE r.item_id IN (SELECT DISTINCT h.item_id FROM hospital_item h JOIN bid_item b ON b.hosp_code = h.hosp_code JOIN bid_notice n ON n.notice_id = b.notice_id WHERE n.notice_no IN ('11449','11450') AND b.error_reason IS NULL) AND r.run_state <> 'RESOLVED' GROUP BY r.rule_id, r.priority_flag ORDER BY r.rule_id, r.priority_flag",
  "점검 결과(Must 1,803개): 규칙별, 우선 표시별(이슈 I-03)",
  "명세서 값(1,859개 기준)과 비교",
  "CHK-001 17 · CHK-003 7(공고 전 6 · 공고 후 1) · CHK-004 30(우선 15 · 전환 중 13 · 공고 후 2) · CHK-005 9그룹 21개 · CHK-006 1 · CHK-012 59 · EXT-001 96 · EXT-002 27",
  0.005,
  "root",
  "read"
 ],
 [
  "Q16",
  "check_result",
  "status, run_state",
  "UPDATE check_result SET status='CLOSED' WHERE result_id=(SELECT MIN(result_id) FROM (SELECT result_id FROM check_result) t)",
  "허용하지 않은 처리 상태(CHECK ck_check_result_status)",
  "CHECK 오류",
  "4025 CONSTRAINT `ck_check_result_status` failed for `medicode_verify`.`check_result`",
  0.002,
  "root",
  "error"
 ],
 [
  "Q17",
  "mfds_notice",
  "source, notice_key",
  "INSERT IGNORE INTO mfds_notice (source, notice_key, raw_json, fetched_at) SELECT source, notice_key, raw_json, fetched_at FROM mfds_notice LIMIT 1",
  "같은 식약처 공지 다시 넣기(UNIQUE uk_mfds_notice + INSERT IGNORE)",
  "0행 추가",
  "0행 영향",
  0.003,
  "root",
  "write"
 ],
 [
  "Q18",
  "mfds_notice, check_result",
  "item_seq, std_code",
  "SELECT rule_id, COUNT(*) FROM check_result r JOIN hospital_item h USING(item_id) WHERE h.is_demo=0 AND rule_id LIKE 'EXT%' AND r.run_state <> 'RESOLVED' GROUP BY rule_id\nSELECT COUNT(DISTINCT item_id) FROM check_result r JOIN hospital_item h USING(item_id) WHERE h.is_demo=0 AND rule_id LIKE 'EXT%' AND r.run_state <> 'RESOLVED'",
  "식약처 공지에 걸린 원내 품목(해소 아닌 EXT 결과)",
  "공급중단 96 · 회수 27, 품목 122",
  "EXT-001 96, EXT-002 27 / 122",
  0.003,
  "root",
  "read"
 ],
 [
  "Q19",
  "audit_log",
  "detail",
  "UPDATE audit_log SET detail='x' WHERE audit_id=(SELECT MIN(audit_id) FROM (SELECT audit_id FROM audit_log) t)",
  "앱 계정으로 감사 이력 고치기(트리거 trg_audit_log_no_update)",
  "거부",
  "1644 audit_log is append-only: UPDATE is not allowed",
  0.002,
  "medicode_app",
  "error"
 ],
 [
  "Q20",
  "audit_log",
  "-",
  "DELETE FROM audit_log WHERE audit_id=(SELECT MIN(audit_id) FROM (SELECT audit_id FROM audit_log) t)",
  "앱 계정으로 감사 이력 지우기(트리거 trg_audit_log_no_delete)",
  "거부",
  "1644 audit_log is append-only: DELETE is not allowed",
  0.001,
  "medicode_app",
  "error"
 ],
 [
  "Q21",
  "audit_log",
  "-",
  "ALTER TABLE audit_log ADD COLUMN x INT",
  "앱 계정으로 테이블 구조 바꾸기(권한: 읽기·쓰기만)",
  "권한 오류",
  "1142 ALTER command denied to user 'medicode_app'@'172.19.0.1' for table `medicode_verify`.`audit_log`",
  0.001,
  "medicode_app",
  "error"
 ],
 [
  "Q22",
  "bid_item, bid_notice",
  "hosp_code, ins_code, bid_year",
  "WITH y AS (SELECT n.bid_year, b.hosp_code FROM bid_item b JOIN bid_notice n USING(notice_id) WHERE n.kind IN ('REGULAR','EXIT') AND b.error_reason IS NULL AND b.hosp_code IS NOT NULL GROUP BY n.bid_year, b.hosp_code) SELECT SUM(a.hosp_code IS NOT NULL AND c.hosp_code IS NOT NULL) kept, SUM(c.hosp_code IS NULL) dropped, SUM(a.hosp_code IS NULL) added FROM (SELECT hosp_code FROM y WHERE bid_year=2025 UNION SELECT hosp_code FROM y WHERE bid_year=2026) u LEFT JOIN y a ON a.bid_year=2025 AND a.hosp_code=u.hosp_code LEFT JOIN y c ON c.bid_year=2026 AND c.hosp_code=u.hosp_code",
  "연도별 정기입찰 목록 비교(2025 → 2026)",
  "이어짐 1,646 · 빠짐 129 · 신규 157",
  "1646 129 157",
  0.023,
  "root",
  "read"
 ],
 [
  "Q23",
  "hospital_item, item_link, check_result",
  "-",
  "SELECT h.item_id, h.hosp_code, l.ins_code, l.link_method, (SELECT COUNT(*) FROM check_result r WHERE r.item_id=h.item_id AND r.run_state <> 'RESOLVED' AND r.status='OPEN') open_cnt FROM hospital_item h LEFT JOIN item_link l ON l.item_id=h.item_id AND l.is_current ORDER BY h.hosp_code LIMIT 100",
  "품목 목록 첫 화면(연결·점검 건수 붙여 100건)",
  "0.1초 안",
  "100행",
  0.002,
  "root",
  "read"
 ]
]

# 12 통합테스트 결과(12-07, 검증용 DB = 실데이터 복사본, 앱 localhost). (ID, 시험, 기대, 실제, 판정, 메모)
ITEST_DATE = "2026-12-07"
ITEST = [
 [
  "T-01",
  "로그인 성공·실패·잠금",
  "잠금 안내, 성공 시 세션 ID 바뀜",
  "성공 로그인 세션 ID 바뀜=True, 5회 실패 뒤 맞는 비밀번호도 거부=True, DB 실패 5회·잠금=True, 안내='잠시 잠겼습니다. 10분 뒤 다시 시도하세요.', 관리자 잠금 풀기 → 풀림=True",
  "통과",
  ""
 ],
 [
  "T-02",
  "역할 제한",
  "403, audit_log 기록",
  "담당자 → /std/versions 403, 승인자 → PUT /api/checks 403, 권한 거부 기록 +2",
  "통과",
  ""
 ],
 [
  "T-03",
  "본인 제안 결재 금지",
  "403",
  "관리자 본인 승인 403('본인이 낸 제안은 승인하거나 반려할 수 없습니다. 다른…'), 담당자 승인 403",
  "통과",
  "정리를 위해 승인자1이 반려"
 ],
 [
  "T-04",
  "표준코드 적재",
  "309,889행, 앞자리 0 그대로",
  "309,889행, 건너뛴 행 0, 앞자리 0 제품코드 3,389개",
  "통과",
  "12-07 적재(2026-12-07 09:52:06). 원본 날짜 오류 5행은 그 달 마지막 날로 맞춤(I-13)"
 ],
 [
  "T-05",
  "같은 판 다시 적재",
  "409, 행 수 변화 없음",
  "409 '기준일 2026-08-31 판은 이미 적재되어 있습니다. 같은 판은 다시 올릴 수 없습니다', 행 수 309,889",
  "통과",
  ""
 ],
 [
  "T-06",
  "형식 다른 CSV",
  "적재 중단, 원인 안내",
  "400 '열 이름·개수가 기존 형식과 달라 적재하지 않았습니다.' 원인 ['열 개수가 21개입니다(기존 형식 22개).', \"2번째 열이 '약품규격'입니다(기존 형식 '업체명').\", \"3번째 열이 '제품총수량'입니다(기존 형식 '약품규격').\", \"4번째 열이 '제형구분'입니다(기존 형식 '제품총수량').\", \"5번째 열이 '포장형태'입니다(기존 형식 '제형구분').\", '그 밖에 16건 더 다릅니다. 글자 형식(cp949)이 맞는지도 확인하세요.'], 판 생김 0",
  "통과",
  ""
 ],
 [
  "T-07",
  "적재 후 자동 재점검",
  "check_run(LOAD) 생김",
  "계기별 재점검 {'APPROVE': 1, 'LOAD': 4, 'MANUAL': 8, 'MFDS': 4}",
  "통과",
  "실제 판 적재·공고 병합 때 LOAD, 승인 때 APPROVE, 식약처 수집 때 MFDS"
 ],
 [
  "T-08",
  "두 판 비교",
  "15,014개, 4.91%",
  "15,014개, 4.91% (신규 4,484 · 제거 117 · 취소 3,019 · 양도양수 종료 745 · 업체명 11,488(실제 업체 876) · 병원 영향 130)",
  "통과",
  "비율은 이전 판 305,522행 대비 4.914% → 4.91%(I-15)"
 ],
 [
  "T-09",
  "표준코드 검색",
  "휴메트린정 행, 없는 값 안내",
  "670608640 → 1건 '휴메트린정(메틸에르고메트린말레산염)' 0.06초, '휴메트린' 3건 0.13초, 없는 값 0건 '에 맞는 표준코드가 이 판에 없습니다.'",
  "통과",
  ""
 ],
 [
  "T-10",
  "입찰 내역서 업로드",
  "1,615·188행, 오류 행은 행 번호·원인",
  "{'11449': 1615, '11450': 188}, 2026 공고 오류 행 0건 [(6, '원내코드(약품코드)가 비어 있습니다.')]",
  "통과",
  "실제 공고에는 오류 행이 없어 오류 행 표시는 BidTests(가짜 파일)로 확인"
 ],
 [
  "T-11",
  "공고 병합",
  "hospital_item 1,803",
  "본공고+퇴장방지 1,803개, 2026 공고 19건 전체 1,859개",
  "통과",
  ""
 ],
 [
  "T-12",
  "품목 조회",
  "병원·심평원 정보 나란히, 100건씩",
  "원내코드 검색 0.09초, 퇴장방지 거르기 219개(SQL 219) 0.05초, 상세에 '병원 입찰 정보'·'심평원 정보' True",
  "통과",
  ""
 ],
 [
  "T-13",
  "자동 연결",
  "① 1,557 · ②-1 66 · ②-2 163(137/12/14) · 없음 17",
  "① 1557 · ②-1 66(승인으로 바꾼 1 포함) · ②-2 163(일치 137 / 확인 필요 26) · 없음 17",
  "통과",
  "확인 필요 26 = 업체명 다름 12 + 비교 불가 14"
 ],
 [
  "T-14",
  "자동 연결 재실행",
  "MANUAL 그대로, 행 수 늘지 않음",
  "200, 연결 행 1880 → 1880, 승인 품목 XMGTM16 = MANUAL 076100100",
  "통과",
  ""
 ],
 [
  "T-15",
  "연결 변경 승인",
  "연결 교체, 이전 연결 보존, bid_item 그대로, 해소",
  "연결 [('646902540', 'REP', 0, 1), ('076100100', 'MANUAL', 1, 0)], 내역서 코드 ['646902540'], 그 품목 CHK-004 결과 RESOLVED, 승인 처리 2.2초(재점검 포함)",
  "통과",
  ""
 ],
 [
  "T-16",
  "승인 전 확인 실패",
  "422, 승인 막힘",
  "{'8자리(제안 단계)': (400, '새 보험코드는 9자리 숫자로 적어 주세요.'), '표준코드에 없음': (201, 422, '승인 전 확인을 통과하지 못했습니다.'), '취소된 코드': (201, 422, '승인 전 확인을 통과하지 못했습니다.')}",
  "통과",
  "9자리가 아니면 제안부터 400, 나머지는 제안은 받고 승인 때 422"
 ],
 [
  "T-17",
  "반려",
  "사유 없으면 400 → 사유 넣으면 반려",
  "제안 201, 사유 없이 400 '반려 사유를 적어 주세요.', 사유 넣고 200 REJECTED",
  "통과",
  ""
 ],
 [
  "T-18",
  "CHK-001",
  "17건",
  "17건",
  "통과",
  "'코드 대상 아님' 고르기는 HandleTests"
 ],
 [
  "T-19",
  "CHK-003",
  "7(공고 전 6)",
  "7건 {'URGENT': 6, 'AFTER': 1}",
  "통과",
  "첫 실행 값. 같은 스크립트를 다시 돌리면 T-24가 일부러 취소일 하나를 지운 뒤라 6건이 됨"
 ],
 [
  "T-20",
  "CHK-004",
  "31(우선 15 · 전환 중 14 · 공고 후 2)",
  "31건 {'AFTER': 2, 'SWITCHING': 14, 'URGENT': 15}",
  "통과",
  "승인으로 해소된 1건(XMGTM16, 전환 중) 포함해 셈"
 ],
 [
  "T-21",
  "CHK-005",
  "9그룹 21개, 그룹 단위 처리",
  "9그룹 21개, 그룹 하나 처리 → 2건 함께 정상(예외)",
  "통과",
  ""
 ],
 [
  "T-22",
  "처리 근거 필수",
  "400, 저장 안 됨",
  "400 '근거 메모를 적어 주세요. 처리에는 근거가 꼭 있어야 합니다.', 상태 DONE",
  "통과",
  ""
 ],
 [
  "T-23",
  "일괄 처리",
  "5건 모두 바뀌고 audit_log 5행",
  "상태 ['EXCEPT', 'EXCEPT', 'EXCEPT', 'EXCEPT', 'EXCEPT'], 감사 기록 5행",
  "통과",
  ""
 ],
 [
  "T-24",
  "재점검 구분",
  "① 유지(처리 그대로) ② 재발(미처리로) ③ 해소",
  "① ('KEEP', 'DONE') ② ('REOPEN', 'OPEN') ③ ('RESOLVED', 'OPEN')",
  "통과",
  "검증용 DB에서 표준코드 취소일을 바꿔 원인 값 변화를 만듦(운영 DB는 그대로)"
 ],
 [
  "T-25",
  "제조사 변경",
  "67건 모두 판정, 변경 전 코드 병원 목록에 있음",
  "201, 67건 · 병원 목록에 있음 67 · 입찰 후보에 있음 67",
  "통과",
  ""
 ],
 [
  "T-26",
  "감사 이력 보호",
  "DB가 거부",
  "UPDATE → 1644 audit_log is append-only: UPDATE is not allowed / DELETE → 1644 audit_log is append-only: DELETE is not allowed",
  "통과",
  ""
 ],
 [
  "T-27",
  "감사 이력 내용",
  "제안·승인·재점검이 처리자·시각·근거와 함께",
  "이력 화면에 ['연결 변경 제안', '제안 승인'], 품목 상세 이력 탭에 처리 기록 2행(담당자1 제안, 승인자1 승인)",
  "통과",
  ""
 ],
 [
  "T-28",
  "대시보드",
  "카드 숫자 = SQL 직접 셈, CHK-012 빠짐, CHK-005 그룹 수",
  "카드 ['1,879', '96.6%', '19', '205', '0'], SQL 미처리 검토 대상 205",
  "통과",
  ""
 ],
 [
  "T-29",
  "식약처 수집",
  "같은 공고는 한 번만 저장",
  "성공 수집 [(1, 2315), (2, 0), (3, 0), (4, 0)] (번호, 새로 저장)",
  "통과",
  "날짜가 다른 수집에서 차이가 생기는지는 매일 06:00 자동 수집 뒤 확인"
 ],
 [
  "T-30",
  "식약처 실패",
  "502 안내, 마지막 성공 시각",
  "MfdsTests(잘못된 응답·키 오류 흉내)로 확인",
  "통과",
  "실제 키를 바꾸지 않음"
 ],
 [
  "T-31",
  "비밀값",
  "없음",
  "develop에서 .env 값 5개 검색 → 0건, 원본 데이터·.env 파일 []",
  "통과",
  ""
 ],
 [
  "T-32",
  "표기",
  "'가상 병원', '시연용 데이터', '검토 대상'",
  "13개 화면 공통 틀 ScreenFrameTests + 1440px 브라우저 확인(대시보드 포함)",
  "통과",
  ""
 ],
 [
  "T-33",
  "코드 보존",
  "0이 사라지지 않음",
  "승인 변경 CSV에 076100100 그대로=True",
  "통과",
  ""
 ],
 [
  "T-34",
  "실행 환경",
  "4명 PC에서 bootRun",
  "내 PC bootRun·Flyway, GitHub Actions 빌드(PR #34·#35) 통과",
  "부분",
  "팀원 PC 3대는 팀 확인 필요"
 ],
 [
  "T-35",
  "시연 흐름 전체",
  "끊김 없이 끝까지",
  "② 공고·병합 1,803 → ③ 연결 거르기 → ④ 현재 판 2025-10-31 ↔ 2026-08-31 바꾸기(각 2.1초·1.6초, 자동 재점검·식약처 다시 대조) → ⑤ CHK-004 제안 → ⑥ 승인(해소) → ⑦ 본인 승인 403 → ⑧ 제조사 변경 67건·식약처 [지금 수집] 6.5초 → ⑨ 이력",
  "통과",
  "API로 순서대로 실행. 발표 리허설(사람이 화면으로)은 따로"
 ],
 [
  "T-36",
  "급여 여부 조회(MDC-026)",
  "심평원 급여 구분·상한금액 표시, 목록에 없는 코드는 '목록에 없음', 9자리 보험코드 없으면 부르지 않음, 다시 조회는 저장한 결과",
  "옵디보주100mg(050400011) 급여·상한금액 1117646원·적용 20260601, 펜타닐 주사 3개 '임의불가'(원문 payTpNm 그대로) 1.3~2.0초, 050000031 원문 0건 → '목록에 없음', 보험코드 없는 품목 → '조회할 수 없습니다(비급여·원료 약품 등)', 같은 코드 다시 조회 0.06초(10분 저장)",
  "통과",
  "공공데이터포털 활용 신청 뒤 12-07 메인 DB 앱에서 실행(I-24 해결). 앞자리 0 코드도 찾음"
 ]
]

# 쿼리 테스트 비고(예상과 다른 이유 등). 없으면 '예상과 같음'
QNOTE = {
    "Q02": "중복 키 오류로 막힘(정상)", "Q06": "중복 키 오류로 막힘(정상)", "Q10": "CHECK 오류로 막힘(정상)",
    "Q11": "CHECK 오류로 막힘(정상). 앱도 403으로 먼저 막음", "Q12": "FK 오류로 막힘(정상)", "Q13": "중복 키 오류로 막힘(정상)",
    "Q16": "CHECK 오류로 막힘(정상)", "Q17": "0행(정상). 다시 수집해도 같은 공지는 한 번만",
    "Q19": "트리거가 거부(정상)", "Q20": "트리거가 거부(정상)", "Q21": "권한 오류(정상). 구조 변경은 Flyway 관리 계정만",
    "Q04": "BUG-03 고친 뒤 앱 검색은 0.1초 안팎(건수 세기 생략)",
    "Q08": "REP 67 + 승인으로 바꾼 MANUAL 1 + PACK 172 = 240",
    "Q09": "②-1 = REP 65 + MANUAL 1(원래 REP) = 66, ②-2 = 137 + 확인 필요 26(다름 12 + 비교 불가 14) = 163",
    "Q14": "CHK-004 30 = 31 중 통합테스트 T-15에서 승인으로 해소된 1건 뺀 값",
    "Q15": "1,803개 기준도 1,859개 기준과 같음(CHK-004는 T-15 승인 1건 포함 31, CHK-012만 59 vs 61) → I-03 해결",
}


# ───────────────────────── 담당 이름 (12-17) ─────────────────────────
# 요구사항·기능·화면 담당은 WBS에서 그 기능을 맡은 사람으로, 이슈·리스크·결함 담당은 맡은 영역 사람으로
_REQ_OWNER = {"MDC-009": "임종서", "MDC-021": "지승현", "MDC-023": "김형준", "MDC-026": "김형준",
              "MDC-027": "임종서", "MDC-030": "임종서", "MDC-031": "김태경"}
_SCR_OWNER = {"SCR-09": "지승현", "SCR-10": "김형준", "SCR-11": "김형준"}


def _name(code):
    code = code.replace("C(PM)", "C").replace("B, C", "B·C")
    return "·".join(OWNER_NAME.get(c.strip(), c.strip()) for c in code.split("·"))


REQ_V110 = {k: (v[0], _REQ_OWNER.get(k, _name(v[1])), v[2]) for k, v in REQ_V110.items()}
FUNCS = [fn[:6] + (REQ_V110[fn[4][:7]][1] if fn[4][:7] in REQ_V110 else _name(fn[6]),) + fn[7:] for fn in FUNCS]
for _s in SCREENS:
    _s["owner"] = _SCR_OWNER.get(_s["id"], _name(_s["owner"]) if _s["owner"] in OWNER_NAME else _s["owner"])
ISSUES = [i[:4] + (_name(i[4]),) + i[5:] for i in ISSUES]
RISKS = [r[:7] + (_name(r[7]),) + r[8:] for r in RISKS]
DEFECTS = [d[:4] + (_name(d[4]),) + d[5:] for d in DEFECTS]

# 통합테스트 실행자 · 쿼리테스트 작성자(12-17, 맡은 영역대로)
ITEST_BY = {**{k: "지승현" for k in ("T-01", "T-02", "T-03", "T-09", "T-24", "T-25", "T-26", "T-27", "T-28")},
            **{k: "김태경" for k in ("T-04", "T-05", "T-06", "T-07", "T-08", "T-11", "T-31", "T-32", "T-33", "T-34")},
            **{k: "임종서" for k in ("T-10", "T-12", "T-15", "T-16", "T-17", "T-22", "T-23", "T-29", "T-30")},
            **{k: "김형준" for k in ("T-13", "T-14", "T-18", "T-19", "T-20", "T-21", "T-36")}, "T-35": "전원"}
QTEST_BY = "김태경 · 김형준"
