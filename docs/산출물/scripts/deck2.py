"""13 결과보고서 · 13.1 발표PPT 모양: 임종서 최종발표(2026-12-08) 디자인을 입힌 Deck
기본틀: _template/발표_팀틀.pptx (그 파일에서 장만 비운 것. 레이아웃 'CONTENT'·'COVER', 16:9 13.33 x 7.5)
- 내용 · 흐름 · 함수 이름은 deck.Deck(금융 프로젝트 틀) 그대로 — 모양만 바꾼다
  · 흰 바탕, 위 왼쪽 회색 구획("01  문제 인식"), 가운데 제목 24pt, 제목 아래 남색 줄(레이아웃에 있음)
  · 한 줄 요약(lead)은 제목 아래 파란 테두리 상자, 결론 한 줄(head_band)은 "핵심" 상자
  · 표 머리는 파랑 바탕 흰 글, 칸 · 카드는 연한 회색(F4F6FA), 출처는 맨 아래 한 줄
- label · key · rows · big · box · arrow · bar · mtable 은 종서님 발표에서 가져온 장(설계 타당성 등)에 쓴다"""
import os

from pptx import Presentation
from pptx.chart.data import CategoryChartData
from pptx.dml.color import RGBColor
from pptx.enum.chart import XL_CHART_TYPE, XL_LABEL_POSITION
from pptx.enum.text import MSO_ANCHOR
from pptx.util import Inches, Pt

from deck import FONT, Deck
from meta import TEMPLATE_DIR

INK = "1A1A1A"       # 제목 · 본문 진한 글
BODY = "333333"      # 본문
BLUE = "00467A"      # 강조 · 소제목 · 표 머리
NAVY = BLUE          # 금융 틀 스크립트가 쓰는 강조색 이름(B = 굵은 강조)
DEEP = "203A7B"      # 큰 숫자
BG = "F4F6FA"        # 핵심 상자 · 카드
PANEL = BG
TINT = "E9EEF6"      # 조금 더 파란 칸(강조 카드)
GRAY = "808080"      # 구획 · 쪽 번호 · 출처
MUTED = GRAY
SUB = "555555"       # 설명 글
EDGE = "B2B2B2"      # 상자 테두리
RULE = "D9D9D9"      # 구분선
LIGHT = "E3E3E3"
DOT = BLUE
RED = "C0392B"
WHO = "한경닷컴 IT교육센터 2조 MediCode"
VIRTUAL = "일산병원 공개 자료를 모델로 한 가상 병원"


class TeamDeck(Deck):
    def __init__(self, kind="talk"):
        self.kind = kind                      # "report" | "talk"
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

    # ---------- 장 (deck.Deck 과 같은 인자) ----------
    def cover(self, title1, title2, sub, team_runs, left, right):
        s = self.prs.slides.add_slide(self.layout["COVER"])
        self._clear(s)
        self.n += 1
        self.text(s, 0.9, 1.85, 11.5, 1.0, title1, size=54, bold=True, color=BLUE, align="c", anchor="m")
        self.text(s, 0.9, 3.0, 11.5, 0.55, title2, size=26, bold=True, color=INK, align="c")
        self.text(s, 0.9, 3.7, 11.5, 0.45, sub, size=15, color=SUB, align="c")
        self.hline(s, 5.17, 4.45, 3.0, color=BLUE)
        self.text(s, 0.9, 4.75, 11.5, 0.45, team_runs, size=16, bold=True, color=INK, align="c")
        self.text(s, 0.9, 5.3, 11.5, 0.4, [(left, {}), ("   ·   " + right, {})] if right else left, size=13, color=SUB, align="c")
        self.text(s, 0.9, 6.55, 11.5, 0.35, VIRTUAL, size=11, color=GRAY, align="c")
        return s

    def end(self, title1, title2, sub, line, left, right):
        s = self.prs.slides.add_slide(self.layout["COVER"])
        self._clear(s)
        self.n += 1
        self.text(s, 0.9, 2.35, 11.5, 1.0, title1, size=44, bold=True, color=BLUE, align="c", anchor="m")
        if title2:
            self.text(s, 0.9, 3.45, 11.5, 0.45, title2, size=18, color=SUB, align="c")
        self.hline(s, 5.17, 4.2, 3.0, color=BLUE)
        self.text(s, 0.9, 4.45, 11.5, 1.6, [[(t, {})] for t in (sub, line, left, right) if t],
                  size=13, color=SUB, align="c", space=4)
        return s

    def page(self, kicker, title, lead=None, q=None, src=None):
        """본문 장. 보고서: kicker='01', title='프로젝트 개요', lead=소제목 / 발표: kicker='01  문제 인식', title=큰 제목, lead=한 줄 요약"""
        s = self.prs.slides.add_slide(self.layout["CONTENT"])
        self.n += 1
        ph = {p.placeholder_format.idx: p for p in s.placeholders}
        for idx, p in ph.items():
            if idx != 102:
                p._element.getparent().remove(p._element)
        if self.kind == "report":
            head, kick = (title, f"{kicker}  {title}") if title else (kicker.replace(" ", ""), "")
        else:
            head, kick = title, kicker
        self._runs(ph[102].text_frame.paragraphs[0], [(head, {})], size=24, bold=True, color=INK)
        if kick:
            self.text(s, 0.30, 0.20, 3.2, 0.32, kick, size=12, bold=True, color=GRAY, anchor="m")
        top = lead or (("Q. " + q) if q else None)
        if top:
            box = s.shapes.add_textbox(Inches(0.94), Inches(1.1), Inches(11.46), Inches(0.55))
            box.line.color.rgb = RGBColor.from_string(BLUE); box.line.width = Pt(1.25)
            tf = box.text_frame; tf.word_wrap = True
            tf.margin_left = tf.margin_right = Inches(0.15)
            tf.vertical_anchor = MSO_ANCHOR.MIDDLE
            self._runs(tf.paragraphs[0], top if isinstance(top, list) else [(top, {})],
                       size=15 if self.kind == "report" else 17, bold=True, color=BLUE)
        if src:
            self.foot(s, src)
        self.text(s, 12.25, 7.05, 0.8, 0.3, str(self.n), size=10, color=GRAY, align="r")
        return s

    def foot(self, s, content, y=None):
        """y 없으면 맨 아래 출처 한 줄, y 있으면 그 자리의 작은 회색 메모"""
        if y is None:
            self.text(s, 0.94, 7.02, 11.2, 0.3, content, size=10, color=GRAY)
        else:
            self.text(s, 0.94, y, 11.46, 0.3, content, size=11 if self.kind == "report" else 12, color=SUB)

    # ---------- 기본 도형 (기본색만 바꿈) ----------
    def rect(self, s, x, y, w, h, fill=BG, line=None, rounded=False):
        return super().rect(s, x, y, w, h, fill=fill, line=line, rounded=False)

    def hline(self, s, x, y, w, color=RULE):
        super().hline(s, x, y, w, color=color)

    def vline(self, s, x, y, h, color=RULE):
        super().vline(s, x, y, h, color=color)

    def circle(self, s, x, y, d, label, fill=BLUE, size=18):
        return super().circle(s, x, y, d, label, fill=fill, size=size)

    def table(self, s, x, y, widths, rows, head=15, body=14, row_h=None, head_h=0.35, first_bold=True, align=None, col_colors=None,
              head_fill=BLUE, head_color="FFFFFF", line=RULE, first_color=INK):
        return super().table(s, x, y, widths, rows, head=head, body=body, row_h=row_h, head_h=head_h, first_bold=first_bold,
                             align=align, col_colors=col_colors, head_fill=head_fill, head_color=head_color, line=line,
                             first_color=first_color)

    # ---------- 묶음 (deck.Deck 과 같은 인자) ----------
    def bullets(self, s, x, y, w, h, items, size=18, color=BODY, align="l", space=4):
        paras = []
        for it in items:
            runs = [(it, {})] if isinstance(it, str) else list(it)
            paras.append([("· ", dict(bold=True, color=BLUE))] + runs)
        return self.text(s, x, y, w, h, paras, size=size, color=color, align=align, space=space)

    def head_band(self, s, content, y=2.15, h=0.51, size=20):
        """결과보고서 장마다 결론 한 줄 → "핵심" 상자"""
        super().rect(s, 0.94, y, 11.46, h, fill=BG, line=EDGE)
        runs = [("핵심   ", dict(bold=True, color=BLUE))] + ([(content, {})] if isinstance(content, str) else list(content))
        self.text(s, 1.1, y, 11.14, h, runs, size=min(size, 16), color=INK, anchor="m")

    def band(self, s, content, y, h=0.75, size=19, x=0.94, w=11.46):
        super().rect(s, x, y, w, h, fill=BG, line=EDGE)
        self.text(s, x + 0.2, y, w - 0.4, h, content, size=min(size, 18), color=INK, align="c", anchor="m")

    def stats(self, s, y, items, big=34, label=22, chip=22, foot=18, h=None):
        """큰 숫자 3칸: (제목, 숫자, 단위, 칩 글, 아래 글)"""
        xs = [0.94, 4.76, 8.58]
        for i, (lab, num, unit, chp, ft) in enumerate(items):
            x = xs[i]
            if i:
                self.vline(s, x, y + 0.12, 1.89 if h is None else h)
            self.text(s, x, y, 3.82, 0.39, lab, size=min(label, 18), bold=True, color=BLUE, align="c")
            self.text(s, x, y + 0.39, 3.82, 0.71, [(num, dict(size=big + 4, bold=True)), (unit, dict(size=int(big * 0.55), bold=True))],
                      color=DEEP, align="c", anchor="m")
            if chp:
                super().rect(s, x + 0.3, y + 1.16, 3.22, 0.45, fill=BG, line=None)
                self.text(s, x + 0.3, y + 1.16, 3.22, 0.45, chp if isinstance(chp, list) else [(chp, {})],
                          size=min(chip, 16), bold=True, color=BLUE, align="c", anchor="m")
            if ft:
                self.text(s, x, y + 1.7, 3.82, 0.35, ft, size=min(foot, 14), color=SUB, align="c")

    def cards(self, s, y, h, items, head=18, big=26, body=18, gap=0.2, x0=0.94, total=11.46, center=False):
        n = len(items)
        w = (total - gap * (n - 1)) / n
        for i, (top, mid, lines) in enumerate(items):
            x = x0 + i * (w + gap)
            super().rect(s, x, y, w, h, fill=BG, line=None)
            self.text(s, x + 0.12, y + 0.16, w - 0.24, 0.30, top, size=head, bold=True, color=BLUE, align="c")
            self.text(s, x + 0.12, y + 0.48, w - 0.24, 0.57, mid, size=big, bold=True, color=INK, align="c", anchor="m")
            self.hline(s, x + 0.28, y + 1.14, w - 0.56, color=EDGE)
            if lines:
                if center:
                    self.text(s, x + 0.14, y + 1.29, w - 0.28, h - 1.37, [[(l, {})] if isinstance(l, str) else l for l in lines],
                              size=body, color=SUB, align="c", space=6)
                else:
                    self.bullets(s, x + 0.18, y + 1.30, w - 0.32, h - 1.37, lines, size=body, color=SUB)

    def numbered(self, s, x, y, items, step=1.03, w=3.94, d=0.43, head=20, body=18):
        for i, (t, d_) in enumerate(items):
            yy = y + i * step
            if i:
                self.hline(s, x, yy - 0.08, w + 0.55)
            self.circle(s, x, yy + 0.06, d, str(i + 1), size=min(18, int(d * 40)))
            self.text(s, x + 0.59, yy, w, 0.35, t, size=head, bold=True, color=BLUE)
            self.text(s, x + 0.59, yy + 0.36, w, 0.62, d_, size=body, color=SUB)

    def checks(self, s, y, lines, h=0.41, gap=0.09, size=16):
        for i, l in enumerate(lines):
            yy = y + i * (h + gap)
            super().rect(s, 0.94, yy, 11.46, h, fill=BG, line=None)
            runs = [("✓  ", dict(bold=True, color=BLUE))] + ([(l, {})] if isinstance(l, str) else list(l))
            self.text(s, 1.22, yy, 10.98, h, runs, size=size, color=INK, anchor="m")

    # ---------- 종서님 발표에서 가져온 묶음 ----------
    def label(self, s, x, y, text, w=6.0, sub=None):
        """파란 소제목(17pt). sub는 옆의 작은 회색 설명"""
        runs = [(text, {})] + ([("   " + sub, dict(size=12, bold=False, color=GRAY))] if sub else [])
        self.text(s, x, y, w, 0.42, runs, size=17, bold=True, color=BLUE)

    def key(self, s, text, tag="핵심", y=6.2):
        super().rect(s, 0.94, y, 11.46, 0.5, fill=BG, line=EDGE)
        runs = [(tag + "   ", dict(bold=True, color=BLUE))] + ([(text, {})] if isinstance(text, str) else list(text))
        self.text(s, 1.1, y, 11.2, 0.5, runs, size=14, color=INK, anchor="m")

    def rows(self, s, x, y, w, items, lw=1.7, h=0.62, size=14, top_line=False):
        """이름(파란 굵게) | 내용 줄, 줄 사이 회색 선"""
        for i, (k, v) in enumerate(items):
            yy = y + i * h
            if i or top_line:
                self.hline(s, x + 0.1, yy, w - 0.2)
            self.text(s, x, yy, lw, h, k, size=size, bold=True, color=BLUE, anchor="m")
            self.text(s, x + lw, yy, w - lw, h, v, size=size, color=INK, anchor="m")

    def big(self, s, x, y, w, num, cap, size=40, unit="", cap_size=12, color=DEEP):
        runs = [(num, {})] + ([(unit, dict(size=int(size * 0.55)))] if unit else [])
        self.text(s, x, y, w, size / 72 * 1.25, runs, size=size, bold=True, color=color, align="c", anchor="m")
        self.text(s, x, y + size / 72 * 1.25, w, 0.6, cap, size=cap_size, color=SUB, align="c")

    def box(self, s, x, y, w, h, title, lines=(), fill="FFFFFF", line=EDGE, tsize=15, bsize=12, tcolor=BLUE, align="c"):
        super().rect(s, x, y, w, h, fill=fill, line=line)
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
        kw.setdefault("head", 13); kw.setdefault("body", 12)
        return self.table(s, x, y, widths, rows, **kw)

    def save(self, path, title="MediCode"):
        p = self.prs.core_properties
        p.author = p.last_modified_by = WHO
        p.title, p.comments = title, ""
        self.prs.save(path)
        return path
