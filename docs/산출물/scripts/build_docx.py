"""docx 2종: 2.요구사항명세서 · 0.개발예정보고서 (학원 양식 그대로, 글자만 채움)
사용: python build_diagrams.py 다음에 python build_docx.py
- 요구사항: 팀 공식본 파일(src/요구사항명세서_v0.2.0.docx, 임종서 양식)을 그대로 두고 판·Revision History·바뀐 칸(data.REQ_EDIT)만 고침
- 개발예정 보고서: _template/0.개발예정보고서.docx (학원 .doc를 Word로 docx 변환본)"""
import copy
import os
import shutil

import docx
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor

import data as D
from meta import BUILD, OUT_DIR, REVISIONS, TEMPLATE_DIR, version

A = qn


def set_par(p, text, bold=None):
    """문단 첫 글자 조각의 서식을 살려 글자만 바꿈"""
    runs = p.runs
    if not runs:
        r = p.add_run(text)
        if bold is not None:
            r.bold = bold
        return
    runs[0].text = text
    if bold is not None:
        runs[0].bold = bold
    for extra in runs[1:]:
        extra._r.getparent().remove(extra._r)


def set_cell(cell, text, bold=None, size=None, left=False):
    lines = str(text).split("\n")
    first = cell.paragraphs[0]
    for p in cell.paragraphs[1:]:
        p._p.getparent().remove(p._p)
    set_par(first, lines[0], bold)
    prev = first._p
    for line in lines[1:]:
        new = copy.deepcopy(first._p)
        prev.addnext(new)
        prev = new
        set_par(docx.text.paragraph.Paragraph(new, cell), line, bold)
    for p in cell.paragraphs:
        if left:
            p.alignment = WD_ALIGN_PARAGRAPH.LEFT
        if size:
            for r in p.runs:
                r.font.size = Pt(size)


def unique_cells(row):
    out, seen = [], set()
    for c in row.cells:
        if id(c._tc) in seen:
            continue
        seen.add(id(c._tc))
        out.append(c)
    return out


# ───────────────────────── 2. 요구사항 명세서 ─────────────────────────
REQ_SRC = os.path.join(D.ROOT, "src", "요구사항명세서_v0.2.0.docx")   # 팀 공식본(임종서 양식) 원본
LABELS = {"요구사항": "title", "요약": "summary", "요구사항설명": "desc", "구현방안": "impl", "전제조건": "pre", "출처": "source"}


def norm(s):
    return " ".join(str(s).split())


def build_req():
    """팀 공식본 파일을 그대로 복사해 표지 판 · Revision History 한 줄 · 바뀐 칸만 고친다(양식·서식은 손대지 않음)"""
    out = os.path.join(OUT_DIR, "2.요구사항명세서.docx")
    shutil.copy(REQ_SRC, out)
    d = docx.Document(out)
    reqs = {r["no"]: r for r in D.requirements()}
    ver = version("MDC-02")

    for p in d.paragraphs:
        if p.text.replace(" ", "").startswith("Ver") and len(p.runs) >= 2:
            p.runs[1].text = " " + ver
            break

    rev = d.tables[1]
    have = {unique_cells(row)[1].text.strip() for row in rev.rows}
    for v, day, what, who in REVISIONS["MDC-02"]:
        if v in have:
            continue
        rev._tbl.append(copy.deepcopy(rev.rows[-1]._tr))
        for cell, val in zip(unique_cells(rev.rows[-1]), (day.replace("-", "/"), v, what, who, "")):
            set_cell(cell, val)

    changed = []
    for t in d.tables[2:]:
        no = unique_cells(t.rows[1])[-1].text.strip()
        r = reqs.pop(no)
        for row in t.rows[2:]:
            cells = unique_cells(row)
            key = LABELS.get("".join(cells[0].text.split()))
            if key and norm(cells[1].text) != norm(r[key]):
                set_cell(cells[1], r[key])
                changed.append(f"{no} {key}")
    if reqs:
        raise SystemExit(f"명세서 파일에 없는 요구사항: {sorted(reqs)}")
    d.save(out)
    return out, changed


# ───────────────────────── 0. 개발예정 보고서 ─────────────────────────
SUBMIT = "2026년  12월  06일"


def dev_body():
    reqs = D.requirements()
    must = sum(D.is_must(r["priority"]) for r in reqs)
    ms = "; ".join(f"{d} {n}({s})" for d, n, s, _ in D.MILESTONES)
    return [
        ("h", "1. 프로젝트 개요"),
        ("l", "개발 동기 및 필요성",
         "병원의 약품 목록(입찰 내역서, 원내코드)과 정부의 약 사전(심평원 의약품 표준코드)은 따로 관리된다. "
         "표준코드는 판(기준일)마다 허가 취소·양도양수 종료·업체명 변경이 생기는데, 병원 목록의 보험코드가 이를 따라가지 못하면 "
         "청구·구매에 쓰는 코드가 어긋난다. 어긋난 곳을 찾고, 고친 근거와 승인 기록을 남기는 도구가 필요하다."),
        ("l", "개요",
         "심평원 표준코드 CSV(약 31만 행)와 일산병원 공개 자료를 모델로 한 가상 병원의 2026 정기입찰 내역서(원내 품목 1,803개)를 DB에 넣고, "
         "보험코드로 자동 연결한 뒤 점검 규칙(형식 오류·허가 취소·양도양수·중복 등)으로 검토 대상을 찾는다. "
         "담당자가 처리하거나 연결 변경을 제안하면 다른 사람(승인자)이 승인하고, 승인 즉시 그 품목을 다시 점검한다. "
         "모든 변경은 감사 이력에 추가만 된다. 식약처 공급중단·회수 정보와 제조사 변경 안내도 원내 품목과 대조한다."),
        ("l", "목표",
         f"요구사항 {len(reqs)}개(Must {must} · Should {len(reqs) - must}) 가운데 Must 전부를 12-09 정오 기능 동결 전까지 완성하고, "
         "실제 데이터로 적재 → 연결 → 점검 → 처리 → 제안 → 승인 → 재점검 흐름을 시연한다. 숫자는 SQL로 직접 센 값만 쓴다."),
        ("h", "2. 프로젝트 수행"),
        ("l", "팀 구성 및 역할 분담", f"{' · '.join(D.MEMBERS)} (4명). 역할 글자(A~D)와 사람 연결은 팀 확정 후 채움"),
        ("b", "A 데이터 들여오기 : 표준코드 적재·판 비교, 입찰 내역서 업로드·병합, 제조사 변경·식약처 수집"),
        ("b", "B 연결·점검 : 보험코드 자동 연결·후보, 점검 규칙 CHK-001~·EXT, 정확도"),
        ("b", "C 처리·승인(+PM) : 검토 대상 처리·일괄 처리, 연결 변경 제안·승인·반려, 재점검, 품목 조회 화면"),
        ("b", "D 공통·화면 : 로그인·권한, 감사 이력, 대시보드, 공통 화면 틀, 개발 환경·CI·산출물"),
        ("l", "방법론", "반복·점진(애자일) + 기준선 관리. 기준선 BL-1(12-02 설계) · BL-2(중간 점검) · BL-3(12-09 정오 기능 동결) · BL-4(12-11 제출). "
                     "작업은 feature 브랜치 → PR → develop, 기준선마다 main에 태그"),
        ("l", "일정", f"전체 {D.PERIOD[0]} ~ {D.PERIOD[1]}. 마일스톤: {ms}. 자세한 일정·진척은 WBS(4.WBS.xlsx)"),
        ("h", "3. 시스템 설계"),
        ("l", "시스템 구성도", "브라우저 → Spring Boot 앱 1개(Security · Controller · Service · MyBatis · Spring Batch) → MariaDB, 외부는 공공데이터포털"),
        ("img", "arch_context.png", 15.6, "[그림 1] 시스템 구성도"),
        ("l", "데이터베이스 구조도", f"업무 테이블 {len(D.TABLES)}개, 주제영역 {len(D.AREAS)}개({' · '.join(D.AREAS)}). 열·키는 6.1 테이블정의서"),
        ("img", "erd_overview.png", 15.6, "[그림 2] ERD 전체 개요"),
        ("l", "화면 설계", f"화면 {len(D.SCREENS)}개(SCR-01~{len(D.SCREENS):02d}). 공통 틀: 왼쪽 메뉴 · 가운데 목록 · 오른쪽 상세(MDC-030). 5.화면설계서 참조"),
        ("img", "ia.png", 15.6, "[그림 3] 정보구조도(화면 흐름)"),
        ("h", "4. 시스템 구현"),
        ("l", "아키텍처 구성안", "Controller(화면·요청) → Service(업무 규칙, @Transactional) → Mapper(SQL). 기능별 패키지 kr.medicode.<기능>. "
                          "대량 적재는 Spring Batch, 승인·처리는 한 트랜잭션에서 감사 기록과 재점검까지"),
        ("img", "arch_request.png", 12.0, "[그림 4] 요청 처리 흐름(승인 예)"),
        ("l", "구현 언어", "Java 17, SQL(MariaDB), HTML·CSS·JavaScript(Thymeleaf 화면)"),
        ("l", "사용 기술", "Spring Boot 4.1.3(Web MVC · Security · Batch · Validation), Thymeleaf, MyBatis 4.1.0, MariaDB 11.8, Flyway, "
                      "Apache POI, Commons CSV, RestClient(공공데이터포털), JUnit 5 · Testcontainers"),
        ("l", "사용 도구", "IntelliJ IDEA, Gradle Wrapper, Docker Desktop(Compose), Git · GitHub(PR · Actions CI), Slack"),
        ("h", "5. 결론(기대사항)"),
        ("t", "병원 약품 마스터의 어긋남을 규칙으로 찾아 근거와 함께 보여 주고, 두 사람 확인(제안자 ≠ 승인자)과 추가만 되는 감사 이력으로 "
              "바뀐 이유를 추적할 수 있게 한다. 팀은 요구사항 → 설계 → 구현 → 시험을 추적표로 잇고, PR·CI·기준선으로 협업 과정을 남긴다."),
    ]


def build_dev_plan():
    out = os.path.join(OUT_DIR, "0.개발예정보고서.docx")
    d = docx.Document(os.path.join(TEMPLATE_DIR, "0.개발예정보고서.docx"))

    def put(cell, text):
        lines = text.split("\n")
        first = cell.paragraphs[0]
        for p in cell.paragraphs[1:]:
            p._p.getparent().remove(p._p)
        if not first.runs:
            first.add_run("")
        runs = first.runs
        runs[0].text = lines[0]
        runs[0].font.color.rgb = RGBColor(0xFF, 0, 0) if lines[0].startswith("<") else RGBColor(0, 0, 0)
        for r in runs[1:]:
            r._r.getparent().remove(r._r)
        prev = first._p
        for line in lines[1:]:
            new = copy.deepcopy(first._p)
            prev.addnext(new)
            prev = new
            docx.text.paragraph.Paragraph(new, cell).runs[0].text = line

    cover = {(0, 0): f"2조 ({D.PROJECT}) 개발예정 보고서", (1, 1): D.COURSE, (2, 1): "최종 프로젝트 (병원 팀프로젝트)",
             (3, 1): f"{D.PROJECT}\n(병원 약품 품목 마스터 정합성 점검 시스템)", (4, 1): "<역할 확정 후>",
             (4, 3): ", ".join(D.MEMBERS), (5, 1): "_", (5, 3): f"{D.PERIOD[0].replace('-', '/')} ~ {D.PERIOD[1].replace('-', '/')}"}
    t0 = d.tables[0]
    for (r, c), v in cover.items():
        put(t0.cell(r, c), v)
    put(t0.cell(6, 0), "㈜ 한경닷컴 IT교육센터 프로젝트 수행 규정에 의거하여\n"
                       f"2026년 {D.COURSE}  2조의 최종 프로젝트 개발예정 보고서를 아래와 같이 제출합니다.\n\n\n\n"
                       f"P.M. -        (인)\n{SUBMIT}\n\n㈜ 한경닷컴 IT교육센터 귀하")

    cell = d.tables[1].cell(0, 0)
    for p in cell.paragraphs[1:]:
        p._p.getparent().remove(p._p)
    base = cell.paragraphs[0]
    for r in base.runs:
        r._r.getparent().remove(r._r)

    def run(p, text, size=10, bold=False, color=None):
        r = p.add_run(text)
        r.font.name = "맑은 고딕"
        r._r.get_or_add_rPr().get_or_add_rFonts().set(A("w:eastAsia"), "맑은 고딕")
        r.font.size, r.bold = Pt(size), bold
        if color:
            r.font.color.rgb = color
        return r

    for i, item in enumerate(dev_body()):
        p = base if i == 0 else cell.add_paragraph()
        pf = p.paragraph_format
        pf.left_indent = pf.first_line_indent = Cm(0)
        pf.space_after = Pt(3)
        pf.line_spacing = 1.25
        kind = item[0]
        if kind == "h":
            pf.space_before = Pt(10)
            run(p, item[1], 12, True)
        elif kind == "l":
            pf.left_indent = Cm(0.3)
            run(p, f"- {item[1]} : ", 10, True)
            run(p, item[2], 10)
        elif kind == "b":
            pf.left_indent = Cm(0.9)
            pf.first_line_indent = Cm(-0.35)
            run(p, "· " + item[1], 9.5)
        elif kind == "t":
            pf.left_indent = Cm(0.3)
            run(p, item[1], 10)
        elif kind == "img":
            p.alignment = 1
            pf.keep_together = True
            pf.space_after = Pt(6)
            pic = p.add_run()
            pic.add_picture(os.path.join(BUILD, item[1]), width=Cm(item[2]))
            pic.add_break()
            run(p, item[3], 8.5, False, RGBColor(0x59, 0x59, 0x59))
    d.save(out)
    return out


if __name__ == "__main__":
    out, changed = build_req()
    print(f"{os.path.basename(out)}: 바뀐 칸 {len(changed)}개 {changed}")
    print(os.path.basename(build_dev_plan()))
