"""13.1 발표PPT 모양: 임종서 최종발표(2026-12-08) 디자인
기본틀: _template/발표_팀틀.pptx (그 파일에서 장만 비운 것. 레이아웃 'CONTENT'·'COVER', 16:9 13.33 x 7.5)
- 흰 바탕, 위 왼쪽 회색 구획("01  소개"), 가운데 제목 24pt, 제목 아래 남색 줄(레이아웃에 있음)
- 장마다 "Q." 질문 상자 → 파란 소제목 → 내용 → 아래 "핵심" 상자 → 맨 아래 출처 한 줄
- 글자·표·도형 기본 함수는 deck.Deck 을 그대로 쓴다"""
import os

from pptx import Presentation
from pptx.chart.data import CategoryChartData
from pptx.dml.color import RGBColor
from pptx.enum.chart import XL_CHART_TYPE, XL_LABEL_POSITION
from pptx.util import Inches, Pt

from deck import Deck, FONT
from meta import TEMPLATE_DIR

INK = "1A1A1A"       # 제목·본문 진한 글
BLUE = "00467A"      # 질문 상자·소제목·강조
NAVY = "203A7B"      # 큰 숫자
BG = "F4F6FA"        # 핵심 상자·연한 칸
GRAY = "808080"      # 구획·쪽 번호
SUB = "555555"       # 설명 글
EDGE = "B2B2B2"      # 상자 테두리
RULE = "D9D9D9"      # 구분선
LIGHT = "E3E3E3"
WHO = "한경닷컴 IT교육센터 2조 MediCode"


class TeamDeck(Deck):
    def __init__(self):
        self.kind = "talk"
        self.prs = Presentation(os.path.join(TEMPLATE_DIR, "발표_팀틀.pptx"))
        self.layout = {l.name: l for l in self.prs.slide_layouts}
        self.n = 0
        self._fix_notes_master()

    def _fix_notes_master(self):
        """기본틀의 메모 마스터에 자리(본문 등)가 없어 발표자 메모를 못 넣는다 → python-pptx 기본 메모 마스터 도형을 넣는다"""
        nm = self.prs.notes_master
        if any(True for _ in nm.placeholders):
            return
        from pptx.oxml.slide import CT_NotesMaster
        src = CT_NotesMaster.new_default().cSld.spTree
        dst = nm._element.cSld.spTree
        for sp in list(dst)[2:]:
            dst.remove(sp)
        for sp in list(src)[2:]:
            dst.append(sp)

    @staticmethod
    def _clear(s):
        for ph in list(s.placeholders):
            ph._element.getparent().remove(ph._element)

    # ---------- 장 ----------
    def cover(self, title, sub, line, team, org, note):
        s = self.prs.slides.add_slide(self.layout["COVER"])
        self._clear(s)
        self.n += 1
        self.text(s, 0.9, 2.0, 11.5, 1.0, title, size=54, bold=True, color=BLUE, align="c", anchor="m")
        self.text(s, 0.9, 3.15, 11.5, 0.55, sub, size=24, bold=True, color=INK, align="c")
        self.text(s, 0.9, 3.8, 11.5, 0.45, line, size=15, color=SUB, align="c")
        self.text(s, 0.9, 4.95, 11.5, 0.45, team, size=16, bold=True, color=INK, align="c")
        self.text(s, 0.9, 5.45, 11.5, 0.4, org, size=13, color=SUB, align="c")
        self.text(s, 0.9, 6.5, 11.5, 0.35, note, size=11, color=GRAY, align="c")
        return s

    def end(self, title, line, note=""):
        s = self.prs.slides.add_slide(self.layout["COVER"])
        self._clear(s)
        self.n += 1
        self.text(s, 0.9, 2.6, 11.5, 1.0, title, size=44, bold=True, color=BLUE, align="c", anchor="m")
        self.text(s, 0.9, 3.75, 11.5, 0.45, line, size=16, color=SUB, align="c")
        if note:
            self.text(s, 0.9, 6.5, 11.5, 0.35, note, size=11, color=GRAY, align="c")
        return s

    def page(self, kicker, title, q=None, src=None):
        s = self.prs.slides.add_slide(self.layout["CONTENT"])
        self.n += 1
        ph = {p.placeholder_format.idx: p for p in s.placeholders}
        for idx, p in ph.items():
            if idx != 102:
                p._element.getparent().remove(p._element)
        tp = ph[102].text_frame.paragraphs[0]
        self._runs(tp, [(title, {})], size=24, bold=True, color=INK)
        self.text(s, 0.30, 0.20, 1.9, 0.32, kicker, size=12, bold=True, color=GRAY, anchor="m")
        if q:
            box = s.shapes.add_textbox(Inches(0.67), Inches(0.95), Inches(6.2), Inches(0.42))
            box.line.color.rgb = RGBColor.from_string(BLUE); box.line.width = Pt(1.25)
            tf = box.text_frame; tf.word_wrap = True
            tf.margin_left = Inches(0.1)
            from pptx.enum.text import MSO_ANCHOR
            tf.vertical_anchor = MSO_ANCHOR.MIDDLE
            self._runs(tf.paragraphs[0], [("Q. " + q, {})], size=14, bold=True, color=BLUE)
        if src:
            self.text(s, 0.67, 7.05, 11.6, 0.3, src, size=10, color=GRAY)
        self.text(s, 12.25, 7.05, 0.8, 0.3, str(self.n), size=10, color=GRAY, align="r")
        return s

    # ---------- 묶음 ----------
    def label(self, s, x, y, text, w=6.0, sub=None):
        """파란 소제목(17pt). sub는 옆의 작은 회색 설명"""
        runs = [(text, {})] + ([("   " + sub, dict(size=12, bold=False, color=GRAY))] if sub else [])
        self.text(s, x, y, w, 0.42, runs, size=17, bold=True, color=BLUE)

    def key(self, s, text, tag="핵심", y=6.2):
        """아래 핵심 상자"""
        self.rect(s, 0.67, y, 11.99, 0.5, fill=BG, line=EDGE)
        runs = [(tag + "   ", dict(bold=True, color=BLUE))] + ([(text, {})] if isinstance(text, str) else list(text))
        self.text(s, 0.8, y, 11.75, 0.5, runs, size=13, color=INK, anchor="m")

    def rows(self, s, x, y, w, items, lw=1.7, h=0.62, size=14, top_line=False):
        """이름(파란 굵게) | 내용 줄, 줄 사이 회색 선"""
        for i, (k, v) in enumerate(items):
            yy = y + i * h
            if i or top_line:
                self.hline(s, x + 0.1, yy, w - 0.2, color=RULE)
            self.text(s, x, yy, lw, h, k, size=size, bold=True, color=BLUE, anchor="m")
            self.text(s, x + lw, yy, w - lw, h, v, size=size, color=INK, anchor="m")

    def big(self, s, x, y, w, num, cap, size=40, unit="", cap_size=12, color=NAVY):
        """큰 숫자 + 아래 설명"""
        runs = [(num, {})] + ([(unit, dict(size=int(size * 0.55)))] if unit else [])
        self.text(s, x, y, w, size / 72 * 1.25, runs, size=size, bold=True, color=color, align="c", anchor="m")
        self.text(s, x, y + size / 72 * 1.25, w, 0.6, cap, size=cap_size, color=SUB, align="c")

    def box(self, s, x, y, w, h, title, lines=(), fill="FFFFFF", line=EDGE, tsize=15, bsize=12, tcolor=BLUE, align="c"):
        """테두리 상자: 파란 굵은 제목 + 설명 줄"""
        self.rect(s, x, y, w, h, fill=fill, line=line)
        paras = [[(title, dict(size=tsize, bold=True, color=tcolor))]] + [[(l, {})] if isinstance(l, str) else l for l in lines]
        self.text(s, x + 0.1, y, w - 0.2, h, paras, size=bsize, color=SUB, align=align, anchor="m", space=3)

    def arrow(self, s, x, y, w=0.4, h=0.5, ch="→", size=20):
        self.text(s, x, y, w, h, ch, size=size, bold=True, color=BLUE, align="c", anchor="m")

    def bar(self, s, x, y, w, h, cats, vals, fmt='#,##0', color=BLUE):
        """막대 그래프(PowerPoint 차트, 값 표시)"""
        cd = CategoryChartData()
        cd.categories = cats
        cd.add_series("값", vals)
        gf = s.shapes.add_chart(XL_CHART_TYPE.COLUMN_CLUSTERED, Inches(x), Inches(y), Inches(w), Inches(h), cd)
        ch = gf.chart
        ch.has_legend = False
        ch.has_title = False
        ch.font.size = Pt(11); ch.font.name = FONT
        ch.font.color.rgb = RGBColor.from_string(SUB)
        pl = ch.plots[0]
        pl.gap_width = 70
        pl.has_data_labels = True
        dl = pl.data_labels
        dl.number_format = fmt; dl.number_format_is_linked = False
        dl.position = XL_LABEL_POSITION.OUTSIDE_END
        dl.font.size = Pt(12); dl.font.bold = True; dl.font.color.rgb = RGBColor.from_string(INK)
        ser = pl.series[0]
        ser.format.fill.solid(); ser.format.fill.fore_color.rgb = RGBColor.from_string(color)
        va = ch.value_axis
        va.has_major_gridlines = True
        va.major_gridlines.format.line.color.rgb = RGBColor.from_string(LIGHT)
        va.format.line.fill.background()
        va.visible = False
        ca = ch.category_axis
        ca.format.line.color.rgb = RGBColor.from_string(EDGE)
        ca.tick_labels.font.size = Pt(11)
        return gf

    def mtable(self, s, x, y, widths, rows, **kw):
        """종서님 표: 머리 파랑 바탕·흰 글, 회색 선"""
        kw.setdefault("head", 13); kw.setdefault("body", 12)
        return self.table(s, x, y, widths, rows, head_fill=BLUE, head_color="FFFFFF", line=RULE, first_color=INK, **kw)

    def save(self, path, title="MediCode"):
        p = self.prs.core_properties
        p.author = p.last_modified_by = WHO
        p.title, p.comments = title, ""
        self.prs.save(path)
        return path
