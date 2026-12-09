"""그림(Mermaid → PNG): ERD·아키텍처·시퀀스·유즈케이스·정보구조도
사용: python build_diagrams.py   (mmdc 필요: npm install -g @mermaid-js/mermaid-cli@12.0.0, Chrome 경로는 puppeteer.json)
결과: ../_build/<이름>.mmd + .png"""
import os
import shutil
import subprocess
import sys

import data as D

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(os.path.dirname(HERE), "_build")
os.makedirs(OUT, exist_ok=True)

AREA_COLOR = {"사용자·기록": "#DDEBF7", "기준정보": "#E2EFDA", "병원 목록": "#FFF2CC", "연결": "#FCE4D6", "점검": "#EDE7F6", "바깥 변경": "#E0F7FA"}
TBL = {t["name"]: t for t in D.TABLES}


def ent(t, cols=True):
    if not cols:
        pk = next((c for c in t["cols"] if c[2] == "PK"), t["cols"][0])
        cmt = t["comment"].split(" (V")[0].replace('"', "'")[:28]
        typ = pk[1].split("(")[0]
        return f'    {t["name"]} {{\n        {typ} {pk[0]} PK "{cmt}"\n    }}'
    lines = [f"    {t['name']} {{"]
    for name, typ, key, nn, dflt, cmt in t["cols"]:
        k = key if key in ("PK", "FK", "UK") else ""
        typ2 = typ.replace(",", "_").replace(" ", "")
        c = cmt.split("(")[0].split("/")[0].replace('"', "'")[:22]
        lines.append(f'        {typ2} {name} {k} "{c}"'.replace("  \"", " \""))
    lines.append("    }")
    return "\n".join(lines)


def rel_line(child, parent, label):
    return f'    {parent} ||--o{{ {child} : "{label}"'


def erd(name, tables, full_cols, extra=()):
    names = {t["name"] for t in tables}
    body = ["erDiagram"]
    for t in tables:
        body.append(ent(t, full_cols))
    for e in extra:
        pk = next(c for c in TBL[e]["cols"] if c[2] == "PK")
        body.append(f'    {e} {{\n        {pk[1].split("(")[0]} {pk[0]} PK "다른 영역: {TBL[e]["area"]}"\n    }}')
        body.append(f"    style {e} fill:#F2F2F2,stroke:#BFBFBF")
    for c, p, lab in D.RELS:
        if c in names | set(extra) and p in names | set(extra) and (c in names or p in names):
            body.append(rel_line(c, p, lab))
    # 색
    for t in tables:
        body.append(f"    style {t['name']} fill:{AREA_COLOR[t['area']]},stroke:#7F7F7F")
    return "\n".join(body)


def diagrams():
    g = {}
    # ERD 전체 개요(이름만)
    g["erd_overview"] = erd("overview", D.TABLES, False)
    for i, area in enumerate(D.AREAS, 1):
        ts = [t for t in D.TABLES if t["area"] == area]
        names = {t["name"] for t in ts}
        extra = sorted({p for c, p, _ in D.RELS if c in names and p not in names} | {c for c, p, _ in D.RELS if p in names and c not in names})
        g[f"erd_area{i}"] = erd(area, ts, True, extra)

    g["arch_context"] = """flowchart LR
    U["사용자 브라우저<br/>담당자 · 승인자 · 관리자"]
    subgraph APP["Spring Boot 4.1.3 앱 (Java 17, 내장 Tomcat)"]
        direction TB
        SEC["Spring Security<br/>세션 로그인 · 역할 · CSRF · 제안자≠승인자"]
        WEB["Controller<br/>업무 화면 /app(정적 HTML·JS, fetch) · Thymeleaf 메뉴 화면 · JSON API(/api)"]
        SVC["Service<br/>연결 · 점검 · 재점검 · 승인 규칙<br/>@Transactional · AuditService"]
        MAP["MyBatis Mapper<br/>SQL(XML)"]
        JOB["Spring Batch 작업<br/>STD_LOAD · BID_MERGE · LINK_AUTO<br/>RECHECK · MFDS_COLLECT"]
        RC["RestClient"]
        SEC --> WEB --> SVC --> MAP
        SVC --> JOB --> MAP
        JOB --> RC
    end
    DB[("MariaDB 11.8 (Docker)<br/>업무 테이블 19 · BATCH_* · Flyway 이력<br/>앱 계정 medicode_app: 데이터만<br/>audit_log 수정·삭제는 트리거가 거절")]
    EXT["공공데이터포털<br/>식약처 공급중단 · 회수 API<br/>(심평원 약가기준 · Should)"]
    F["파일 입력(화면에서 올림)<br/>표준코드 CSV(cp949) · 입찰 내역서 xlsx · 제조사 변경 xlsx<br/>원본은 각자 PC data/raw (저장소 제외)"]
    U -- "HTTP 세션 쿠키" --> SEC
    F -. "업로드" .-> WEB
    MAP -- "JDBC" --> DB
    RC -- "HTTPS" --> EXT
    style DB fill:#DDEBF7,stroke:#2F5597
    style EXT fill:#FFF2CC,stroke:#BF9000
    style F fill:#F2F2F2,stroke:#7F7F7F"""

    g["arch_request"] = """flowchart TB
    B["브라우저: [승인] 버튼"] -->|"POST /api/proposals/7/approve + X-CSRF-TOKEN"| F1
    F1["Security Filter Chain<br/>세션 확인 · CSRF 확인 · URL 역할(APPROVER·ADMIN)"] --> C1
    C1["ProposalController.approve()<br/>@PreAuthorize · 입력 확인(@Valid)"] --> S1
    S1["ProposalService.approve() @Transactional<br/>① 제안자 = 결재자면 403<br/>② 승인 전 확인 3가지 실패면 422"] --> S2
    S2["같은 트랜잭션<br/>item_link 현재 연결 교체 · 이전 연결 폐기 보존<br/>link_proposal 상태 APPROVED<br/>AuditService.record(APPROVE · LINK_APPLY)<br/>그 품목 재점검(RecheckService)"] --> M1
    M1["MyBatis Mapper(XML SQL)"] --> DB[("MariaDB")]
    S2 --> R["JSON 응답: 재점검 결과(예: CHK-004 해소)"] --> B
    F1 -.->|"권한 없음 → 403 + 감사 기록(FORBIDDEN)"| B
    style DB fill:#DDEBF7,stroke:#2F5597"""

    g["arch_deploy"] = """flowchart LR
    subgraph PC["개발 PC (4명 각자)"]
        direction TB
        IJ["IntelliJ IDEA<br/>./gradlew bootRun"]
        GW["Gradle Wrapper<br/>Java 17 자동 받기(Toolchain)"]
        ENV[".env (비밀값, 저장소 제외)"]
        DK["Docker Desktop<br/>MariaDB 11.8 · 127.0.0.1:3309<br/>앱이 compose.yaml로 자동 실행"]
        IJ --- GW
        ENV -.-> IJ
        ENV -.-> DK
    end
    subgraph GH["GitHub hk-hospital-team2/medicode (공개)"]
        direction TB
        BR["feature/담당-기능 브랜치"]
        PR["Pull Request → develop<br/>본인 확인 후 Squash 합치기"]
        CI["GitHub Actions CI<br/>충돌 표시 검사 · ./gradlew build<br/>JUnit 5 + Testcontainers(MariaDB 11.8)"]
        MAIN["main · 기준선 태그<br/>v1.0.0-rc(12-09) · v1.0.0(12-11)"]
        BR --> PR --> CI
        PR --> MAIN
    end
    subgraph DEMO["시연 PC (발표)"]
        JAR["Spring Boot JAR 1개"]
        DB2[("MariaDB (Docker)<br/>전날 적재")]
        JAR --> DB2
    end
    IJ -- "git push" --> BR
    MAIN -- "태그 받아 빌드" --> JAR
    style CI fill:#E2EFDA,stroke:#548235
    style ENV fill:#FCE4D6,stroke:#C55A11"""

    g["seq_login"] = """sequenceDiagram
    autonumber
    actor U as 사용자
    participant S as Spring Security
    participant L as AppUserDetailsService
    participant DB as MariaDB(app_user)
    participant A as AuditService
    U->>S: POST /login (아이디, 비밀번호, CSRF)
    S->>L: 아이디로 사용자 찾기
    L->>DB: SELECT app_user
    alt 잠금 중(locked_until > 지금)
        S-->>U: /login?error=locked (남은 시간)
    else 비밀번호 맞음(BCrypt)
        S->>DB: failed_count = 0
        S->>A: LOGIN_SUCCESS 기록
        S-->>U: 세션 ID 바꿈 → / (대시보드)
    else 틀림
        S->>DB: failed_count + 1 (5번이면 10분 잠금)
        S->>A: LOGIN_FAIL 기록
        S-->>U: /login?error=bad (남은 횟수)
    end"""

    g["seq_approve"] = """sequenceDiagram
    autonumber
    actor ST as 담당자
    actor AP as 승인자
    participant C as ProposalController
    participant P as ProposalService
    participant R as RecheckService
    participant DB as MariaDB
    participant A as AuditService
    ST->>C: POST /api/proposals (품목, 새 보험코드, 근거)
    C->>P: create()
    P->>DB: INSERT link_proposal(PENDING)
    P->>A: PROPOSE 기록
    AP->>C: POST /api/proposals/{id}/approve
    C->>P: approve()
    alt 제안자 = 승인자
        P-->>AP: 403 (+ FORBIDDEN 기록)
    else 승인 전 확인 실패(9자리·현재 판·취소/종료)
        P-->>AP: 422 PRECHECK_FAILED
    else 통과
        Note over P,DB: 한 트랜잭션
        P->>DB: item_link 현재 연결 교체, 이전 연결 retired_at
        P->>DB: link_proposal APPROVED
        P->>A: APPROVE · LINK_APPLY 기록
        P->>R: 그 품목만 재점검
        R->>DB: check_result 갱신(해소 등), check_run
        P-->>AP: 200 재점검 결과
    end"""

    g["seq_stdload"] = """sequenceDiagram
    autonumber
    actor AD as 관리자
    participant C as StdCodeController
    participant J as StdCodeLoadJob (Spring Batch)
    participant DB as MariaDB
    participant L as LinkAutoJob
    participant R as RecheckJob
    AD->>C: POST /api/std/versions (CSV, 기준일)
    C->>C: 열 이름·개수 확인(22열, cp949)
    alt 형식 다름
        C-->>AD: 400 원인 안내
    else 같은 기준일 있음
        C-->>AD: 409
    else 정상
        C->>J: 작업 시작 → 202 {jobId}
        loop 청크(예: 1,000행)
            J->>DB: INSERT std_code (코드는 문자열, 8자리 제품코드는 앞에 0)
        end
        J->>DB: std_code_version 등록(행 수·건너뛴 행), BATCH_* 실행 기록
        J->>L: 현재 판이면 자동 연결(MANUAL 제외)
        L->>R: 전체 재점검 → 신규·유지·재발·해소
    end"""

    g["usecase"] = """flowchart LR
    ST(["👤 담당자<br/>STAFF"])
    AP(["👤 승인자<br/>APPROVER"])
    AD(["👤 관리자<br/>ADMIN"])
    EX[["외부 시스템<br/>공공데이터포털"]]
    subgraph SYS["MediCode"]
        direction TB
        UC1(["로그인·로그아웃"])
        UC2(["대시보드 보기"])
        UC3(["표준코드 검색"])
        UC4(["품목 마스터 조회"])
        UC5(["점검 결과 처리·일괄 처리"])
        UC6(["연결 변경 제안"])
        UC7(["제안 승인·반려"])
        UC8(["입찰 내역서 업로드·병합"])
        UC9(["제조사 변경 확인"])
        UC10(["표준코드 판 적재·비교"])
        UC11(["식약처 수집(지금 수집)"])
        UC12(["감사 이력·작업 기록 보기"])
        UC13(["자동 연결·재점검(시스템)"])
    end
    ST --- UC1 & UC2 & UC3 & UC4 & UC5 & UC6 & UC8 & UC9
    AP --- UC1 & UC2 & UC4 & UC7 & UC12
    AD --- UC10 & UC11 & UC12 & UC7
    UC11 --- EX
    UC6 -. "«include» 승인함으로" .-> UC7
    UC7 -. "«include»" .-> UC13
    UC10 -. "«include»" .-> UC13
    style SYS fill:#FAFAFA,stroke:#7F7F7F"""

    ia = ["flowchart LR", '    L["SCR-01 로그인"] -- "로그인 뒤" --> SCR12["SCR-12 업무 화면(/app)<br/>탭 14개"]',
          '    SCR12 -. "같은 기능을 메뉴 화면으로" .-> H["SCR-02 대시보드"]']
    for s in D.SCREENS[2:]:
        if s.get("layout") == "app":
            continue
        ia.append(f'    H --> {s["id"].replace("-", "")}["{s["id"]} {s["name"]}<br/>{s["roles"]}"]')
    ia += ['    SCR06 -- "연결 변경 제안" --> SCR08', '    SCR07 -- "후속 코드로 제안" --> SCR06',
           '    SCR09 -- "EXT 검토 대상" --> SCR07', '    H -- "규칙 카드" --> SCR07']
    g["ia"] = "\n".join(ia)

    # 마인드맵: 기능정의서 대분류 → 기능 (FUNCS 그대로)
    mm = ["mindmap", f"  root((MediCode<br/>약품 품목 마스터<br/>정합성 점검))"]
    groups = {}
    for fid, big, name, *_rest in D.FUNCS:
        groups.setdefault(big, []).append((fid, name, _rest[2]))
    for big, items in groups.items():
        mm.append(f"    {big}")
        for fid, name, pri in items:
            label = name.split(" / ")[0].replace("(참고)", "").strip()
            mm.append(f'      {fid.replace("-", "")}["{label}{" · S" if pri == "S" else ""}"]')
    g["mindmap"] = "\n".join(mm)
    return g


def render(g):
    mmdc = shutil.which("mmdc")
    if not mmdc:
        sys.exit("mmdc가 없음: npm install -g @mermaid-js/mermaid-cli@12.0.0")
    for name, text in g.items():
        mmd = os.path.join(OUT, name + ".mmd")
        png = os.path.join(OUT, name + ".png")
        open(mmd, "w", encoding="utf-8").write(text + "\n")
        cfg = "mermaid_arch.json" if name.startswith(("arch", "ia", "usecase", "mindmap")) else "mermaid.json"
        r = subprocess.run([mmdc, "-q", "-p", os.path.join(HERE, "puppeteer.json"), "-c", os.path.join(HERE, cfg),
                            "-i", mmd, "-o", png, "-s", "3", "-b", "white"], capture_output=True, text=True)
        if r.returncode != 0:
            sys.exit(f"{name} 실패:\n{r.stderr[-2000:]}")
        print("그림:", name)


if __name__ == "__main__":
    only = sys.argv[1:]
    g = diagrams()
    render({k: v for k, v in g.items() if not only or k in only})
