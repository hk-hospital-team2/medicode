"""13 결과보고서 · 13.1 발표PPT 공통: 금융 프로젝트(뉴스톡) 때 쓴 모양(연보라 테두리·클립, 맑은 고딕, 남색 1F2D4F)
기본틀: _template/발표_기본틀.pptx (뉴스톡 발표 파일에서 장만 비운 것. 레이아웃 '표지'·'본문')
- 결과보고서는 본문 레이아웃의 제목 자리(가운데 "01  프로젝트 개요" + 작은 부제)를 쓴다
- 발표는 제목 자리를 지우고 왼쪽 위에 "01  문제 인식" · 큰 제목 · 한 줄 요약을 쓴다
- 숫자는 팀이 SQL·파일로 직접 센 값만 쓴다. 근거 번호 [n]은 REFS와 같다"""
import copy
import os

from lxml import etree
from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_CONNECTOR, MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.oxml.ns import qn
from pptx.util import Inches, Pt

from meta import BUILD, TEMPLATE_DIR

FONT = "맑은 고딕"
NAVY = "1F2D4F"      # 제목·강조
INK = "222222"       # 본문 큰 글
BODY = "333333"      # 본문
GRAY = "4A4A4A"      # 부제·쪽 번호
MUTED = "8C8C8C"     # 근거 번호·출처
DOT = "7288BA"       # 글머리 점·표지 둘째 줄
TINT = "EAEDF4"      # 연한 파랑 칸
PANEL = "F1F1F1"     # 회색 칸
LINE = "D6D6D6"
RULE = "C9C9C9"
RED = "C0392B"       # 우선 검토 등 경고 숫자
SHOTS = os.path.join(BUILD, "shots")

# 근거 번호: 결과보고서 부록·발표 참고자료가 같은 번호를 쓴다(docs/MediCode_근거목록.md 번호를 괄호에)
REFS = [
    ("국민건강보험 일산병원 연보 2018~2025, 약제부 주요활동(W-28)", "nhimc.or.kr/yearbook/2025"),
    ("병원약사회지 38(4), 2021. 병원약사 표준 직무 19개 병원 조사(W-06)", "jkshp.or.kr/journal/view.html?uid=1684"),
    ("병원약사회지 43(2):174-180, 2026. 서울대병원 약제부 공급중단 대응(W-01)", "jkshp.or.kr/journal/view.html?uid=1831"),
    ("일산병원 입찰정보 게시판 의약품 공고 202건·품목 내역서 192개 팀 집계, 2026-11-26(W-35)", "nhimc.or.kr/board/commBoardBidList.do"),
    ("일산병원 의약정보지 62개 호 약품코드 종료·변경 표 1,282행 팀 추출·검수, 2026-11-27(W-37)", "nhimc.or.kr/board/commBoardDrugInfoList.do"),
    ("의약정보지 병원 밖 원인 사건 × 식약처·심평원 신호 팀 대조, 2026-11-27(W-38)", "같은 게시판 + 식약처·심평원 공공데이터"),
    ("식약처 의약품안전나라 공급중단·부족 현황 × 일산 입찰 목록 팀 대조, 2026-11-26(W-39)", "nedrug.mfds.go.kr/pbp/CCBAF10"),
    ("심평원 의약품 표준코드 CSV, 공공데이터포털 15067462, 공공누리 1유형(D-04)", "data.go.kr/data/15067462/fileData.do"),
    ("식약처 의약품 공급중단 정보·회수·판매중지 정보 API, 공공데이터포털 15057899·15059114(D-02·D-01)", "data.go.kr/data/15057899/openapi.do"),
    ("일산병원 2026 정기 의약품 공급(단가)계약 공고 no=11449·11450 품목 내역서(W-31)", "nhimc.or.kr/board/commBoardBidView.do?no=11449"),
    ("원광대 광주한방병원 HIS 고도화 과업지시서 FUN-052·COR-006, 조달청 나라장터 2026-10(V-01)", "g2b.go.kr 첨부 원문"),
    ("KIMS 의약품 정보 솔루션 소개(W-09)", "poc.kims.co.kr/Solutions/eDIS"),
    ("심평원 DUR 공급중단 의약품 처방 알림 시행 보도, 데일리팜 2020-03-30(W-10)", "m.dailypharm.com/user/news/64192"),
    ("국민건강보험 일산병원 홈페이지 회원약관 제13조(저작권)(W-29)", "nhimc.or.kr/conts/108007000000000.do"),
    ("endoflife.date — Spring Boot 지원 기간(3.5 무료 지원 2026-06-30 종료)", "endoflife.date/spring-boot"),
    # 아래는 발표 자료에만(임종서 최종발표 조사에서 가져옴)
    ("데일리팜 2026-06-10, 서울대병원 품절·생산중단 공문 접수 2022~2025·대체약 안내(병원약사회지 논문 소개)", "기사 원문(팀 조사)"),
    ("약업신문 기고 ②·③, 지영호 박사, 2026-09-30·10-01 — 병원 코드 매핑·검증·이력 관리 제안", "기사 원문(팀 조사)"),
]


def ref(*nums):
    """본문 뒤에 붙는 작은 회색 근거 번호 조각"""
    return (" " + "".join(f"[{n}]" for n in nums), dict(size=12, color=MUTED, bold=False))


class Deck:
    def __init__(self, kind):
        self.kind = kind                      # "report" | "talk"
        self.prs = Presentation(os.path.join(TEMPLATE_DIR, "발표_기본틀.pptx"))
        self.layout = {l.name: l for l in self.prs.slide_layouts}
        self.n = 0

    # ---------- 장 ----------
    def cover(self, title1, title2, sub, team_runs, left, right):
        s = self.prs.slides.add_slide(self.layout["표지"])
        ph = {p.placeholder_format.idx: p for p in s.placeholders}
        tf = ph[103].text_frame
        tf.paragraphs[0].text = ""
        r = tf.paragraphs[0].add_run(); r.text = title1
        p2 = tf.add_paragraph(); r2 = p2.add_run(); r2.text = title2; r2.font.color.rgb = RGBColor.from_string(DOT)
        ph[104].text_frame.text = sub
        self._runs(ph[105].text_frame.paragraphs[0], team_runs, size=None)
        ph[106].text_frame.text = left
        ph[107].text_frame.text = right
        self.n += 1
        return s

    def end(self, title1, title2, sub, line, left, right):
        return self.cover(title1, title2, sub, [(line, {})], left, right)

    def page(self, kicker, title, lead=None):
        """본문 장. 결과보고서: kicker='01', title='프로젝트 개요', lead=부제. 발표: kicker='01  문제 인식', title=큰 제목, lead=한 줄 요약"""
        s = self.prs.slides.add_slide(self.layout["본문"])
        self.n += 1
        ph = {p.placeholder_format.idx: p for p in s.placeholders}
        if self.kind == "report":
            p = ph[103].text_frame.paragraphs[0]
            self._runs(p, [(kicker, dict(bold=True, color=NAVY)), ("  " + title, {})], size=None)
            if lead:
                ph[104].text_frame.text = lead
                rr = ph[104].text_frame.paragraphs[0].runs[0]
                rr.font.size = Pt(16); rr.font.color.rgb = RGBColor.from_string(GRAY)
            else:
                ph[104]._element.getparent().remove(ph[104]._element)
        else:
            for p in list(ph.values()):
                p._element.getparent().remove(p._element)
            self.text(s, 0.94, 0.59, 7.87, 0.28, kicker, size=18, bold=True, color=NAVY)
            self.text(s, 0.94, 0.85, 10.87, 0.55, title, size=30, bold=True, color=NAVY)
            if lead:
                self.text(s, 0.94, 1.44, 10.98, 0.47, lead, size=22, bold=True, color=INK)
        self.text(s, 11.65, 6.79, 0.79, 0.22, str(self.n), size=10, color=GRAY, align="r")
        return s

    # ---------- 글 ----------
    @staticmethod
    def _font(run, size=None, bold=None, color=None):
        run.font.name = FONT
        run._r.get_or_add_rPr().set("lang", "ko-KR")
        rpr = run._r.get_or_add_rPr()
        ea = rpr.find(qn("a:ea"))
        if ea is None:
            ea = etree.SubElement(rpr, qn("a:ea"))
        ea.set("typeface", FONT)
        if size:
            run.font.size = Pt(size)
        if bold is not None:
            run.font.bold = bold
        if color:
            run.font.color.rgb = RGBColor.from_string(color)

    def _runs(self, para, runs, size=16, bold=False, color=BODY):
        if isinstance(runs, str):
            runs = [(runs, {})]
        for t, o in runs:
            r = para.add_run()
            r.text = t
            self._font(r, o.get("size", size), o.get("bold", bold), o.get("color", color))

    def text(self, s, x, y, w, h, content, size=16, bold=False, color=BODY, align="l", anchor="t", space=0, wrap=True):
        """content: 글 / [(글, 옵션)] 한 문단 / [[...], [...]] 여러 문단"""
        tb = s.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
        tf = tb.text_frame
        tf.word_wrap = wrap
        tf.margin_left = tf.margin_right = Inches(0.04)
        tf.margin_top = tf.margin_bottom = Inches(0.02)
        tf.vertical_anchor = {"t": MSO_ANCHOR.TOP, "m": MSO_ANCHOR.MIDDLE, "b": MSO_ANCHOR.BOTTOM}[anchor]
        paras = content if (isinstance(content, list) and content and isinstance(content[0], list)) else [content]
        for i, pc in enumerate(paras):
            p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
            p.alignment = {"l": PP_ALIGN.LEFT, "c": PP_ALIGN.CENTER, "r": PP_ALIGN.RIGHT}[align]
            if space:
                p.space_after = Pt(space)
            self._runs(p, pc, size, bold, color)
        return tb

    def bullets(self, s, x, y, w, h, items, size=18, color=BODY, align="l", space=4):
        """• 점(연보라 굵게) + 글. 항목은 글 또는 [(글, 옵션)]"""
        paras = []
        for it in items:
            runs = [(it, {})] if isinstance(it, str) else list(it)
            paras.append([("• ", dict(bold=True, color=DOT))] + runs)
        return self.text(s, x, y, w, h, paras, size=size, color=color, align=align, space=space)

    # ---------- 도형 ----------
    def rect(self, s, x, y, w, h, fill=PANEL, line=LINE, rounded=False):
        shp = s.shapes.add_shape(MSO_SHAPE.ROUNDED_RECTANGLE if rounded else MSO_SHAPE.RECTANGLE,
                                 Inches(x), Inches(y), Inches(w), Inches(h))
        shp.fill.solid(); shp.fill.fore_color.rgb = RGBColor.from_string(fill)
        if line:
            shp.line.color.rgb = RGBColor.from_string(line); shp.line.width = Pt(1)
        else:
            shp.line.fill.background()
        if rounded:
            shp.adjustments[0] = 0.167
        shp.shadow.inherit = False
        shp.text_frame.text = ""
        return shp

    def hline(self, s, x, y, w, color=RULE):
        c = s.shapes.add_connector(MSO_CONNECTOR.STRAIGHT, Inches(x), Inches(y), Inches(x + w), Inches(y))
        c.line.color.rgb = RGBColor.from_string(color); c.line.width = Pt(1)

    def vline(self, s, x, y, h, color=LINE):
        c = s.shapes.add_connector(MSO_CONNECTOR.STRAIGHT, Inches(x), Inches(y), Inches(x), Inches(y + h))
        c.line.color.rgb = RGBColor.from_string(color); c.line.width = Pt(1)

    def circle(self, s, x, y, d, label, fill=NAVY, size=18):
        o = s.shapes.add_shape(MSO_SHAPE.OVAL, Inches(x), Inches(y), Inches(d), Inches(d))
        o.fill.solid(); o.fill.fore_color.rgb = RGBColor.from_string(fill); o.line.fill.background()
        o.shadow.inherit = False
        tf = o.text_frame
        tf.margin_left = tf.margin_right = tf.margin_top = tf.margin_bottom = 0
        tf.vertical_anchor = MSO_ANCHOR.MIDDLE
        p = tf.paragraphs[0]; p.alignment = PP_ALIGN.CENTER
        self._runs(p, [(label, dict(bold=True, color="FFFFFF"))], size=size)
        return o

    # ---------- 묶음 ----------
    def head_band(self, s, content, y=2.15, h=0.51, size=20):
        """결과보고서 장마다 위의 회색 한 줄(그 장의 결론)"""
        self.rect(s, 0.94, y, 11.46, h)
        self.text(s, 1.10, y, 11.14, h, content, size=size, color=NAVY, align="c", anchor="m")

    def band(self, s, content, y, h=0.75, size=19, x=0.94, w=11.46):
        """연파랑 띠(강조 한 줄). content는 [(글, 옵션)]"""
        self.rect(s, x, y, w, h, fill=TINT, line=None)
        self.text(s, x + 0.2, y, w - 0.4, h, content, size=size, color=INK, align="c", anchor="m")

    def stats(self, s, y, items, big=34, label=22, chip=22, foot=18, h=None):
        """큰 숫자 3칸: (제목, 숫자, 단위, 칩 글, 아래 글). 칸 사이 세로선"""
        xs = [0.94, 4.76, 8.58]
        for i, (lab, num, unit, chp, ft) in enumerate(items):
            x = xs[i]
            if i:
                self.vline(s, x, y + 0.12, 1.89 if h is None else h)
            self.text(s, x, y, 3.82, 0.39, lab, size=label, color=INK, align="c")
            self.text(s, x, y + 0.39, 3.82, 0.71, [(num, dict(size=big, bold=True)), (unit, dict(size=20, bold=True))],
                      color=INK, align="c", anchor="m")
            if chp:
                self.rect(s, x + 0.12, y + 1.16, 3.58, 0.49, fill=TINT, line=None, rounded=True)
                self.text(s, x + 0.12, y + 1.16, 3.58, 0.49, chp if isinstance(chp, list) else [(chp, {})],
                          size=chip, bold=True, color=NAVY, align="c", anchor="m")
            if ft:
                self.text(s, x, y + 1.73, 3.82, 0.35, ft, size=foot, color=BODY, align="c")

    def cards(self, s, y, h, items, head=18, big=26, body=18, gap=0.2, x0=0.94, total=11.46, center=False):
        """회색 카드 n개: (윗줄, 큰 글, [글머리]) — STEP·팀·자체 평가"""
        n = len(items)
        w = (total - gap * (n - 1)) / n
        for i, (top, mid, lines) in enumerate(items):
            x = x0 + i * (w + gap)
            self.rect(s, x, y, w, h)
            self.text(s, x + 0.12, y + 0.16, w - 0.24, 0.30, top, size=head, bold=True, color=NAVY, align="c")
            self.text(s, x + 0.12, y + 0.48, w - 0.24, 0.57, mid, size=big, color=INK, align="c", anchor="m")
            self.hline(s, x + 0.28, y + 1.14, w - 0.56)
            if lines:
                if center:
                    self.text(s, x + 0.14, y + 1.29, w - 0.28, h - 1.37, [[(l, {})] if isinstance(l, str) else l for l in lines],
                              size=body, color=BODY, align="c", space=6)
                else:
                    self.bullets(s, x + 0.18, y + 1.30, w - 0.32, h - 1.37, lines, size=body)

    def numbered(self, s, x, y, items, step=1.03, w=3.94, d=0.43, head=20, body=18):
        """번호 동그라미 + 굵은 제목 + 설명(화면 옆 설명)"""
        for i, (t, d_) in enumerate(items):
            yy = y + i * step
            self.circle(s, x, yy + 0.10, d, str(i + 1), size=18)
            self.text(s, x + 0.59, yy, w, 0.35, t, size=head, bold=True, color=INK)
            self.text(s, x + 0.59, yy + 0.36, w, 0.62, d_, size=body, color=BODY)

    def checks(self, s, y, lines, h=0.41, gap=0.09, size=16):
        for i, l in enumerate(lines):
            yy = y + i * (h + gap)
            self.rect(s, 0.94, yy, 11.46, h)
            runs = [("✓  ", dict(bold=True, color=NAVY))] + ([(l, {})] if isinstance(l, str) else list(l))
            self.text(s, 1.22, yy, 10.98, h, runs, size=size, color=INK, anchor="m")

    def table(self, s, x, y, widths, rows, head=15, body=14, row_h=None, head_h=0.35, first_bold=True, align=None, col_colors=None,
              head_fill=TINT, head_color=NAVY, line=LINE, first_color=INK):
        """첫 줄 머리(연파랑·남색 굵게), 나머지 흰 칸·회색 선. rows 칸은 글 또는 [(글, 옵션)]"""
        nr, nc = len(rows), len(widths)
        gs = s.shapes.add_table(nr, nc, Inches(x), Inches(y), Inches(sum(widths)), Inches(head_h + (row_h or 0.5) * (nr - 1)))
        tbl = gs.table
        tblPr = tbl._tbl.tblPr
        for k in ("firstRow", "bandRow"):
            tblPr.set(k, "0")
        sid = tblPr.find(qn("a:tableStyleId"))
        if sid is not None:
            tblPr.remove(sid)
        for j, wd in enumerate(widths):
            tbl.columns[j].width = Inches(wd)
        for i in range(nr):
            tbl.rows[i].height = Inches(head_h if i == 0 else (row_h or 0.5))
            for j in range(nc):
                c = tbl.cell(i, j)
                v = rows[i][j]
                c.fill.solid(); c.fill.fore_color.rgb = RGBColor.from_string(head_fill if i == 0 else "FFFFFF")
                c.margin_left = c.margin_right = Inches(0.08)
                c.margin_top = c.margin_bottom = Inches(0.03)
                c.vertical_anchor = MSO_ANCHOR.MIDDLE
                tf = c.text_frame; tf.word_wrap = True
                p = tf.paragraphs[0]
                a = "c" if i == 0 else (align[j] if align else ("c" if j == 0 else "l"))
                p.alignment = {"l": PP_ALIGN.LEFT, "c": PP_ALIGN.CENTER, "r": PP_ALIGN.RIGHT}[a]
                if i == 0:
                    self._runs(p, v, size=head, bold=True, color=head_color)
                else:
                    col = (col_colors or {}).get(j, first_color if j == 0 else BODY)
                    self._runs(p, v, size=body, bold=(first_bold and j == 0), color=col)
                self._borders(c, line)
        return gs

    @staticmethod
    def _borders(cell, color=LINE, w=9525):
        tcPr = cell._tc.get_or_add_tcPr()
        for tag in ("a:lnL", "a:lnR", "a:lnT", "a:lnB"):
            old = tcPr.find(qn(tag))
            if old is not None:
                tcPr.remove(old)
            ln = etree.SubElement(tcPr, qn(tag), w=str(w), cap="flat", cmpd="sng", algn="ctr")
            sf = etree.SubElement(ln, qn("a:solidFill"))
            etree.SubElement(sf, qn("a:srgbClr"), val=color)
            etree.SubElement(ln, qn("a:prstDash"), val="solid")
        # 선 요소는 채우기 앞에 와야 한다
        fill = tcPr.find(qn("a:solidFill"))
        if fill is not None:
            tcPr.remove(fill); tcPr.append(fill)

    def picture(self, s, name, x, y, max_w, max_h, center=False, border=True):
        path = name if os.path.isabs(name) else os.path.join(SHOTS, name)
        if not os.path.exists(path):
            path = os.path.join(BUILD, name)
        w, h = Image.open(path).size
        k = min(max_w / w, max_h / h)
        pw, ph_ = w * k, h * k
        if center:
            x += (max_w - pw) / 2
        pic = s.shapes.add_picture(path, Inches(x), Inches(y), Inches(pw), Inches(ph_))
        if border:
            pic.line.color.rgb = RGBColor.from_string(LINE); pic.line.width = Pt(0.75)
        return pic

    def foot(self, s, content, y=None):
        if self.kind == "report":
            self.text(s, 0.94, y or 6.48, 11.0, 0.31, content, size=14, color=GRAY)
        else:
            self.text(s, 0.94, y or 6.61, 10.43, 0.22, content, size=11, color=MUTED)

    @staticmethod
    def notes(s, text):
        s.notes_slide.notes_text_frame.text = text

    def save(self, path, title="MediCode"):
        p = self.prs.core_properties            # 기본틀에서 따라온 속성을 팀 이름으로(공개 저장소)
        p.author = p.last_modified_by = "한경닷컴 IT교육센터 2조 MediCode"
        p.title, p.comments = title, ""
        self.prs.save(path)
        return path
