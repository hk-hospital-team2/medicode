"""pptx 3종: 5.화면설계서 · 6.2.테이블ERD · 8.System_Architecture (학원 양식의 머리 표·상자 모양을 그대로 복사해 씀)
사용: python build_diagrams.py 다음에 python build_pptx.py
그림은 ../_build/*.png (build_diagrams.py가 만듦)"""
import copy
import os

from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Emu, Pt

import data as D
from meta import BUILD, DOCS, OUT_DIR, REVISIONS, TEMPLATE_DIR, updated, version

FONT = "맑은 고딕"
NAVY = RGBColor(0x1F, 0x38, 0x64)
GREY = RGBColor(0x7F, 0x7F, 0x7F)
LIGHT = RGBColor(0xF2, 0xF2, 0xF2)
LINE = RGBColor(0xBF, 0xBF, 0xBF)
RED = RGBColor(0xC0, 0x00, 0x00)
BLUE = RGBColor(0xDD, 0xEB, 0xF7)
WHITE = RGBColor(0xFF, 0xFF, 0xFF)


# ── 공통 도우미 ──
def drop_slides(prs):
    """양식에 들어 있던 예시 슬라이드를 지움(복사해 둔 모양은 따로 보관)"""
    lst = prs.slides._sldIdLst
    for sid in list(lst):
        prs.part.drop_rel(sid.rId)
        lst.remove(sid)


def paste(slide, element):
    el = copy.deepcopy(element)
    slide.shapes._spTree.append(el)
    return slide.shapes[-1]


def set_text(cell_or_tf, text, size=None, bold=None, color=None, align=None):
    """첫 run 서식을 살려 글자만 바꿈"""
    tf = cell_or_tf.text_frame if hasattr(cell_or_tf, "text_frame") else cell_or_tf
    p0 = tf.paragraphs[0]
    rpr = copy.deepcopy(p0.runs[0]._r.find("{http://schemas.openxmlformats.org/drawingml/2006/main}rPr")) if p0.runs else None
    for p in list(tf.paragraphs)[1:]:
        p._p.getparent().remove(p._p)
    for r in list(p0.runs):
        r._r.getparent().remove(r._r)
    for i, line in enumerate(str(text).split("\n")):
        p = p0 if i == 0 else tf.add_paragraph()
        run = p.add_run()
        run.text = line
        if rpr is not None:
            run._r.insert(0, copy.deepcopy(rpr))
        run.font.name = FONT
        if size:
            run.font.size = Pt(size)
        if bold is not None:
            run.font.bold = bold
        if color is not None:
            run.font.color.rgb = color
        if align is not None:
            p.alignment = align


def box(slide, x, y, w, h, text="", size=7, fill=WHITE, line=LINE, color=RGBColor(0x26, 0x26, 0x26), bold=False,
        align=PP_ALIGN.CENTER, shape=MSO_SHAPE.RECTANGLE, anchor=MSO_ANCHOR.MIDDLE):
    s = slide.shapes.add_shape(shape, Emu(int(x)), Emu(int(y)), Emu(int(w)), Emu(int(h)))
    s.shadow.inherit = False
    if fill is None:
        s.fill.background()
    else:
        s.fill.solid()
        s.fill.fore_color.rgb = fill
    if line is None:
        s.line.fill.background()
    else:
        s.line.color.rgb = line
        s.line.width = Pt(0.75)
    tf = s.text_frame
    tf.word_wrap = True
    tf.vertical_anchor = anchor
    for side in ("margin_left", "margin_right", "margin_top", "margin_bottom"):
        setattr(tf, side, Emu(36000))
    if text:
        for i, line_ in enumerate(text.split("\n")):
            p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
            p.alignment = align
            r = p.add_run()
            r.text = line_
            r.font.size = Pt(size)
            r.font.name = FONT
            r.font.bold = bold
            r.font.color.rgb = color
    return s


def text(slide, x, y, w, h, t, size=10, bold=False, color=RGBColor(0, 0, 0), align=PP_ALIGN.LEFT):
    return box(slide, x, y, w, h, t, size, None, None, color, bold, align, anchor=MSO_ANCHOR.TOP)


def picture(slide, path, x, y, w, h):
    """비율을 지키며 상자 안 가운데에 맞춤"""
    iw, ih = Image.open(path).size
    scale = min(w / iw, h / ih)
    pw, ph = int(iw * scale), int(ih * scale)
    return slide.shapes.add_picture(path, Emu(int(x + (w - pw) / 2)), Emu(int(y + (h - ph) / 2)), Emu(pw), Emu(ph))


def marker(slide, n, x, y, d=170000):
    s = box(slide, x, y, d, d, str(n), 7, RED, None, WHITE, True, shape=MSO_SHAPE.OVAL)
    s.text_frame.margin_left = s.text_frame.margin_right = 0
    return s


def cover(prs, doc_id, layout, lines=()):
    """표지 + 개정 이력(양식에 없어서 추가, 모든 산출물 공통 머리말)"""
    W, H = prs.slide_width, prs.slide_height
    s = prs.slides.add_slide(layout)
    for ph in list(s.placeholders):
        ph._element.getparent().remove(ph._element)
    k = W / 9144000
    box(s, 0, 0, W, int(H * 0.32), "", fill=NAVY, line=None)
    text(s, 420000 * k, H * 0.07, W - 840000 * k, 500000 * k, DOCS[doc_id], 28, True, WHITE)
    text(s, 420000 * k, H * 0.07 + 560000 * k, W - 840000 * k, 400000 * k, D.PROJECT_FULL, 12, False, WHITE)
    info = [("문서 ID", doc_id), ("판", version(doc_id)), ("최종 수정일", updated(doc_id)),
            ("팀", f"{D.TEAM} ({' · '.join(D.MEMBERS)})"), ("병원", D.HOSPITAL), ("작성", D.AUTHOR)]
    y = H * 0.40
    tb = s.shapes.add_table(len(info), 2, Emu(int(420000 * k)), Emu(int(y)), Emu(int(3900000 * k)), Emu(int(len(info) * 230000 * k))).table
    tb.columns[0].width = Emu(int(900000 * k))
    tb.columns[1].width = Emu(int(3000000 * k))
    for i, (a, b) in enumerate(info):
        for j, v in enumerate((a, b)):
            c = tb.cell(i, j)
            c.fill.solid()
            c.fill.fore_color.rgb = BLUE if j == 0 else WHITE
            set_text(c, v, 8 * k ** 0.5, j == 0, RGBColor(0, 0, 0))
            c.margin_top = c.margin_bottom = Emu(20000)
    # 개정 이력
    x2 = 4500000 * k
    text(s, x2, y - 260000 * k, 3000000 * k, 250000 * k, "개정 이력", 10 * k ** 0.5, True, NAVY)
    rev = REVISIONS[doc_id]
    tb = s.shapes.add_table(len(rev) + 1, 3, Emu(int(x2)), Emu(int(y)), Emu(int(4220000 * k)), Emu(int((len(rev) + 1) * 230000 * k))).table
    for j, (h_, w_) in enumerate((("판", 520000), ("날짜", 800000), ("변경 내용", 2900000))):
        tb.columns[j].width = Emu(int(w_ * k))
        c = tb.cell(0, j)
        c.fill.solid()
        c.fill.fore_color.rgb = BLUE
        set_text(c, h_, 8 * k ** 0.5, True, RGBColor(0, 0, 0))
    for i, (ver, day, what, who) in enumerate(rev, 1):
        for j, v in enumerate((ver, day, f"{what} ({who})")):
            c = tb.cell(i, j)
            c.fill.solid()
            c.fill.fore_color.rgb = WHITE
            set_text(c, v, 7 * k ** 0.5, False, RGBColor(0, 0, 0))
    yy = y + len(info) * 230000 * k + 250000 * k
    for ln in lines:
        text(s, 420000 * k, yy, 3900000 * k, 260000 * k, "· " + ln, 8 * k ** 0.5, False, RGBColor(0x40, 0x40, 0x40))
        yy += 230000 * k
    return s


# ── 5. 화면설계서 ──
LEFT_W = 677650 + 6608125          # 머리 표의 왼쪽 두 칸 = 그림 영역 너비
BODY_TOP = 305575 * 2
BODY_H = 3788150


def wire_frame(s, scr):
    """와이어프레임: 위 막대 · 왼쪽 메뉴 · 가운데 목록 · 오른쪽 상세 (MDC-030 공통 틀)"""
    x0, y0, w, h = 90000, BODY_TOP + 80000, LEFT_W - 180000, BODY_H - 160000
    box(s, x0, y0, w, h, "", fill=WHITE, line=GREY)
    if scr["layout"] == "login" if "layout" in scr else False:
        bw, bh = 2600000, 2300000
        bx, by = x0 + (w - bw) / 2, y0 + (h - bh) / 2
        box(s, bx, by, bw, bh, "", fill=LIGHT, line=GREY)
        text(s, bx, by + 120000, bw, 300000, "MediCode", 14, True, NAVY, PP_ALIGN.CENTER)
        text(s, bx, by + 430000, bw, 240000, "일산병원 공개 자료를 모델로 한 가상 병원", 7, False, GREY, PP_ALIGN.CENTER)
        box(s, bx + 250000, by + 800000, bw - 500000, 260000, "아이디", 7, WHITE, LINE, GREY, align=PP_ALIGN.LEFT)
        box(s, bx + 250000, by + 1120000, bw - 500000, 260000, "비밀번호", 7, WHITE, LINE, GREY, align=PP_ALIGN.LEFT)
        box(s, bx + 250000, by + 1480000, bw - 500000, 280000, "로그인", 8, NAVY, None, WHITE, True)
        text(s, bx + 250000, by + 1820000, bw - 500000, 300000, "아이디 또는 비밀번호가 맞지 않습니다 (남은 횟수 3)", 6.5, False, RED)
        for n, (mx, my) in enumerate([(bx - 200000, by + 150000), (bx + bw - 200000, by + 850000),
                                      (bx + bw - 200000, by + 1850000), (bx - 200000, by + bh - 300000)], 1):
            marker(s, n, mx, my)
        return
    # 위 막대
    box(s, x0, y0, w, 230000, "  MediCode   |   일산병원 공개 자료를 모델로 한 가상 병원", 7, NAVY, None, WHITE, True, PP_ALIGN.LEFT)
    text(s, x0 + w - 1500000, y0 + 20000, 1450000, 200000, "담당자(STAFF) · 로그아웃", 6.5, False, WHITE, PP_ALIGN.RIGHT)
    # 왼쪽 메뉴
    mw = 980000
    my = y0 + 230000
    box(s, x0, my, mw, h - 230000, "", fill=LIGHT, line=None)
    for i, (m, roles) in enumerate(D.MENU):
        on = m == scr.get("menu")
        box(s, x0 + 40000, my + 60000 + i * 250000, mw - 80000, 220000, m, 6.5,
            BLUE if on else LIGHT, None, NAVY if on else RGBColor(0x40, 0x40, 0x40), on, PP_ALIGN.LEFT)
    cx, cy = x0 + mw + 80000, my + 80000
    cw = w - mw - 160000
    if scr.get("layout") == "dashboard":
        text(s, cx, cy, cw, 220000, "대시보드  (기준일: 현재 판)", 9, True, NAVY)
        n = len(scr["cards"])
        gw = (cw - (n - 1) * 70000) / n
        for i, c in enumerate(scr["cards"]):
            box(s, cx + i * (gw + 70000), cy + 280000, gw, 520000, f"{c}\n000", 7, WHITE, LINE, NAVY, True)
        text(s, cx, cy + 880000, cw, 200000, "규칙별 점검 결과", 8, True)
        rules = ["CHK-001", "CHK-002", "CHK-003", "CHK-004", "CHK-005", "CHK-006", "CHK-007", "EXT-001"]
        gw2 = (cw - 3 * 70000) / 4
        for i, r in enumerate(rules):
            box(s, cx + (i % 4) * (gw2 + 70000), cy + 1100000 + (i // 4) * 430000, gw2, 380000,
                f"{r}\n건수 · 미처리 · 우선 · 처리율", 6.5, WHITE, LINE)
        text(s, cx, cy + 2000000, cw, 200000, "최근 재점검", 8, True)
        for i in range(3):
            box(s, cx, cy + 2220000 + i * 210000, cw, 200000,
                "계기 · 시각 · 기준일 · 신규 / 유지 / 재발 / 해소", 6.5, WHITE if i % 2 else LIGHT, None, GREY, align=PP_ALIGN.LEFT)
        for n_, (mx, my_) in enumerate([(cx - 190000, cy + 300000), (cx - 190000, cy + 1120000),
                                        (cx - 190000, cy + 2240000), (cx + cw - 180000, cy + 880000)], 1):
            marker(s, n_, mx, my_)
        return
    # 목록 + 상세
    lw = cw * 0.6
    dx = cx + lw + 90000
    dw = cw - lw - 90000
    text(s, cx, cy - 20000, lw, 220000, scr["name"], 9, True, NAVY)
    fx = cx
    for flt in scr.get("filters", []):
        fw = min(lw * 0.45, 140000 + sum(1.7 if ord(ch) > 0x2E80 else 1.0 for ch in flt) * 50000)
        is_btn = flt.startswith("[")
        box(s, fx, cy + 230000, fw, 210000, flt.strip("[]"), 6.5, NAVY if is_btn else WHITE, None if is_btn else LINE,
            WHITE if is_btn else GREY, is_btn, PP_ALIGN.CENTER if is_btn else PP_ALIGN.LEFT)
        fx += fw + 50000
    cols = scr.get("columns", [])
    ty = cy + 520000
    colw = lw / max(1, len(cols))
    for j, c in enumerate(cols):
        box(s, cx + j * colw, ty, colw, 200000, c, 6, BLUE, LINE, RGBColor(0, 0, 0), True)
    rows = 8
    for i in range(rows):
        for j in range(len(cols)):
            box(s, cx + j * colw, ty + 200000 + i * 190000, colw, 190000, "", 6,
                RGBColor(0xFF, 0xE5, 0xE5) if (i == 1 and scr["id"] == "SCR-07") else (WHITE if i % 2 else RGBColor(0xFA, 0xFA, 0xFA)), LINE)
    text(s, cx, ty + 200000 + rows * 190000 + 30000, lw, 200000, "◀  1  2  3  …  ▶   (100건씩)", 6.5, False, GREY, PP_ALIGN.CENTER)
    # 상세
    box(s, dx, cy + 230000, dw, h - 230000 - 80000 - 300000, "", fill=RGBColor(0xFB, 0xFB, 0xFB), line=LINE)
    text(s, dx + 40000, cy + 260000, dw - 80000, 200000, "상세", 8, True, NAVY)
    for i, d in enumerate(scr.get("detail", [])):
        box(s, dx + 60000, cy + 500000 + i * 300000, dw - 120000, 250000, d, 6.5, WHITE, LINE, RGBColor(0x40, 0x40, 0x40), align=PP_ALIGN.LEFT)
    btns = scr.get("buttons", [])
    by = y0 + h - 340000
    bx = dx + 60000
    for b in btns:
        bw = 130000 + len(b) * 75000
        box(s, bx, by, bw, 220000, b, 6.5, NAVY, None, WHITE, True)
        bx += bw + 50000
    for n_, (mx, my_) in enumerate([(cx - 190000, cy + 250000), (cx - 190000, ty + 400000),
                                    (dx + dw - 190000, cy + 260000), (dx - 190000, by + 20000)], 1):
        marker(s, n_, mx, my_)


def build_screen():
    prs = Presentation(os.path.join(TEMPLATE_DIR, "5.화면설계서.pptx"))
    t_ia = [sh for sh in prs.slides[0].shapes if sh.has_table][0]._element
    t_scr = [sh for sh in prs.slides[1].shapes if sh.has_table][0]._element
    layout = prs.slides[0].slide_layout
    blank = [l for l in prs.slide_layouts if l.name == "BLANK"][0]
    drop_slides(prs)
    cover(prs, "MDC-05", blank, ["화면 11개(SCR-01~11) · 공통 틀: 왼쪽 메뉴 · 가운데 목록 · 오른쪽 상세(MDC-030)",
                                  "와이어프레임 판. 화면을 만들면 같은 자리에 캡처로 바꿈(3단계)",
                                  "빨간 번호 = 오른쪽 Description 번호"])

    def new_slide():
        s = prs.slides.add_slide(blank)
        for ph in list(s.placeholders):
            ph._element.getparent().remove(ph._element)
        return s

    # 정보구조도 + 유즈케이스
    for title, png, desc in [("정보구조도(IA)", "ia.png", "전체 화면 흐름도 (로그인 → 대시보드 → 메뉴 10개)"),
                             ("사용자별 사용 범위", "usecase.png", "역할(담당자·승인자·관리자)별 유즈케이스")]:
        s = new_slide()
        tb = paste(s, t_ia).table
        set_text(tb.cell(0, 1), title, 9)
        set_text(tb.cell(1, 1), desc, 9)
        set_text(tb.cell(2, 0), "", 9)
        picture(s, os.path.join(BUILD, png), 120000, BODY_TOP + 100000, 9144000 - 240000, BODY_H - 200000)

    for scr in D.SCREENS:
        s = new_slide()
        tb = paste(s, t_scr).table
        set_text(tb.cell(0, 1), f"MediCode > {scr.get('menu', '로그인 전')}     ({scr['url']})", 9)
        set_text(tb.cell(1, 1), f"{scr['id']} {scr['name']}   |   권한: {scr['roles']}   |   기능: {scr['funcs']}   |   담당: {scr['owner']}", 9)
        desc = ["Description", ""] + [f"{i}. {n}" for i, n in enumerate(scr["notes"], 1)]
        desc += ["", f"우선순위: {'Must' if scr['pri'] == 'M' else 'Should'}"]
        set_text(tb.cell(2, 2), "\n".join(desc), 8)
        set_text(tb.cell(2, 0), "", 8)
        wire_frame(s, scr)
    out = os.path.join(OUT_DIR, "5.화면설계서.pptx")
    prs.save(out)
    return out, len(prs.slides)


# ── 6.2 테이블 ERD ──
def build_erd():
    prs = Presentation(os.path.join(TEMPLATE_DIR, "6.2.테이블ERD.pptx"))
    t_hd = [sh for sh in prs.slides[0].shapes if sh.has_table][0]._element
    blank = [l for l in prs.slide_layouts if l.name == "BLANK"][0]
    drop_slides(prs)
    cover(prs, "MDC-06.2", blank, [f"업무 테이블 {len(D.TABLES)}개 · 주제영역 {len(D.AREAS)}개 (색 = 주제영역, 회색 = 다른 영역 테이블)",
                                     "자세한 열·형식·키는 6.1 테이블정의서, 그림 원본은 _build/erd_*.mmd",
                                     "Spring Batch BATCH_* · Flyway 이력 테이블은 프레임워크가 만들어 그림에서 뺌"])
    pages = [("MDC_ERD_001", f"전체 개요 (테이블 {len(D.TABLES)}개 · 관계)", "erd_overview.png")]
    for i, area in enumerate(D.AREAS, 1):
        names = ", ".join(t["name"] for t in D.TABLES if t["area"] == area)
        pages.append((f"MDC_ERD_{i + 1:03d}", f"{area}: {names}", f"erd_area{i}.png"))
    for eid, name, png in pages:
        s = prs.slides.add_slide(blank)
        tb = paste(s, t_hd).table
        set_text(tb.cell(0, 1), eid, 9)
        set_text(tb.cell(0, 3), name, 8 if len(name) > 40 else 9)
        picture(s, os.path.join(BUILD, png), 80000, 420925 + 60000, 9144000 - 160000, 4722575 - 120000)
    out = os.path.join(OUT_DIR, "6.2.테이블ERD.pptx")
    prs.save(out)
    return out, len(prs.slides)


# ── 8. System Architecture ──
STACK = [
    ("Frontend (화면)", ["Thymeleaf 3 (서버에서 HTML)", "HTML · CSS (app.css 공통 틀)", "JavaScript fetch (JSON API)"]),
    ("Backend (서버)", ["Spring Boot 4.1.3", "Spring Web MVC", "Spring Security (세션 · CSRF)", "Spring Batch"]),
    ("Persistence (데이터 접근)", ["MyBatis 4.1.0 (SQL XML)", "HikariCP (연결 풀)", "Flyway (DB 변경)"]),
    ("Database (DB)", ["MariaDB 11.8 (Docker)", "앱 계정 · 관리 계정 분리", "audit_log 트리거 보호"]),
    ("Runtime (실행환경)", ["Java 17 (Gradle Toolchain)", "Embedded Tomcat (내장 WAS)"]),
    ("파일 · 외부 연동", ["Apache POI (xlsx)", "Commons CSV (cp949)", "RestClient → 공공데이터포털"]),
    ("Build & Test (빌드·시험)", ["Gradle", "JUnit 5", "Testcontainers (MariaDB 11.8)", "MockMvc"]),
    ("DevOps (형상관리)", ["Git · GitHub", "GitHub Actions (CI)", "Docker Compose", "기준선 태그"]),
    ("Dev Tools · OS", ["IntelliJ IDEA", "Docker Desktop", "Windows 11 (개발 · 시연 PC)"]),
]
PKGS = [("common", "D", "보안 설정 · 공통 설정 · 예외 처리"), ("user", "D", "MDC-001 로그인 · 002 권한"),
        ("audit", "D", "MDC-022 감사 이력(추가만)"), ("web", "D", "공통 화면 · MDC-024 대시보드"),
        ("stdcode", "A", "MDC-003 적재 · 004 판 비교 · 005 검색"), ("item", "A", "MDC-006 업로드 · 007 병합 · 008 조회(C)"),
        ("link", "B", "MDC-010 자동 연결 · 011 후보"), ("check", "B", "MDC-013~019 점검 규칙 · 025 정확도"),
        ("review", "C", "MDC-012 제안·승인 · 020 처리·재점검 · 023 CSV"), ("external", "A", "MDC-021 제조사 변경 · 027 식약처 · 026 급여")]


def build_arch():
    prs = Presentation(os.path.join(TEMPLATE_DIR, "8.System_Architecture.pptx"))
    s0 = prs.slides[0]
    by_name = {sh.name: sh._element for sh in s0.shapes}
    lab_bg, lab_tx, chip_bg, chip_tx = by_name["Shape 1"], by_name["Text 2"], by_name["Shape 3"], by_name["Text 4"]
    title_el = by_name["Text 0"]
    layout = s0.slide_layout
    drop_slides(prs)
    cover(prs, "MDC-08", layout, ["구성: 브라우저 → Spring Boot 앱 1개 → MariaDB · 공공데이터포털",
                                   "화면은 Thymeleaf, 동작은 /api JSON (fetch). JWT · React · JPA 쓰지 않음",
                                   "비밀값은 .env (저장소 제외), 원본 데이터는 data/raw (저장소 제외)"])

    def titled(title):
        s = prs.slides.add_slide(layout)
        for ph in list(s.placeholders):
            ph._element.getparent().remove(ph._element)
        set_text(paste(s, title_el).text_frame, title)
        return s

    # 1) 기술 스택: 양식의 라벨·칩 모양 복사
    s = titled("시스템 아키텍처 — Tech Stack (기술 스택)")
    pitch, hh, y = 590000, 500000, 1060000
    for lab, chips in STACK:
        for el, x, w, t in [(lab_bg, 457200, 2651760, None), (lab_tx, 457200, 2651760, lab)]:
            sh = paste(s, el)
            sh.left, sh.top, sh.width, sh.height = Emu(x), Emu(y), Emu(w), Emu(hh)
            if t:
                set_text(sh.text_frame, t)
        x = 3291840
        for c in chips:
            w = 330000 + int(sum(1.7 if ord(ch) > 0x2E80 else 1.0 for ch in c) * 95000)
            for el, t in [(chip_bg, None), (chip_tx, c)]:
                sh = paste(s, el)
                sh.left, sh.top, sh.width, sh.height = Emu(x), Emu(y), Emu(w), Emu(hh)
                if t:
                    set_text(sh.text_frame, t)
            x += w + 137160
        y += pitch

    W, H = prs.slide_width, prs.slide_height
    for title, png in [("시스템 아키텍처 — 구성도 (Context)", "arch_context.png"),
                       ("시스템 아키텍처 — Request Flow (요청 처리 흐름: 승인 예)", "arch_request.png"),
                       ("시스템 아키텍처 — 개발 · 형상관리 · 배포", "arch_deploy.png"),
                       ("시퀀스 — 로그인 · 잠금 (MDC-001)", "seq_login.png"),
                       ("시퀀스 — 연결 변경 승인 · 재점검 (MDC-012 · 020)", "seq_approve.png"),
                       ("시퀀스 — 표준코드 판 적재 (MDC-003 → 010 → 020)", "seq_stdload.png")]:
        s = titled(title)
        picture(s, os.path.join(BUILD, png), 457200, 1000000, W - 914400, H - 1300000)

    # 패키지 구조 표
    s = titled("패키지 구조 — kr.medicode.<기능>")
    tb = s.shapes.add_table(len(PKGS) + 1, 3, Emu(457200), Emu(1050000), Emu(W - 914400), Emu(400000 * (len(PKGS) + 1))).table
    for j, (h_, w_) in enumerate((("패키지", 2400000), ("담당", 1000000), ("요구사항 · 역할", W - 914400 - 3400000))):
        tb.columns[j].width = Emu(w_)
        c = tb.cell(0, j)
        c.fill.solid()
        c.fill.fore_color.rgb = NAVY
        set_text(c, h_, 12, True, WHITE)
    for i, row in enumerate(PKGS, 1):
        for j, v in enumerate(row):
            c = tb.cell(i, j)
            c.fill.solid()
            c.fill.fore_color.rgb = WHITE if i % 2 else LIGHT
            set_text(c, v if j else f"kr.medicode.{v}", 11, j == 0, RGBColor(0, 0, 0))
    text(s, 457200, 1050000 + 400000 * (len(PKGS) + 1) + 80000, W - 914400, 300000,
         "흐름: Controller(화면·요청) → Service(업무 규칙, @Transactional) → Mapper(SQL). 담당 A~D는 역할 확정 후 이름으로 바꿈",
         11, False, GREY)
    out = os.path.join(OUT_DIR, "8.System_Architecture.pptx")
    prs.save(out)
    return out, len(prs.slides)


if __name__ == "__main__":
    for fn in (build_screen, build_erd, build_arch):
        out, n = fn()
        print(f"{os.path.basename(out)}: 슬라이드 {n}장")
