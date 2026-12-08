"""13. 결과보고서(pptx) 초안: 학원 양식(팀별 프로젝트 결과보고서) 그대로, 글자·표·화면 캡처만 채움
사용: python build_report.py   (양식: _template/13.결과보고서.pptx, 화면: _build/shots/*.png)
- 양식의 안내 장 2개('제출 시 본 페이지는 삭제')는 뺀다
- 화면 캡처는 집계 숫자가 보이는 부분만 자른 것(병원 품목 행은 넣지 않음, 리스크 R-04)
- 팀원 이름·역할·멘토·자체 평가 점수·느낀 점은 팀이 정한다 → '(팀 확인)'으로 남김"""
import copy
import datetime as dt
import os

from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.util import Emu, Inches, Pt

import data as D
from meta import BUILD, OUT_DIR, TEMPLATE_DIR

SHOTS = os.path.join(BUILD, "shots")
FONT = "맑은 고딕"
INK = RGBColor(0x26, 0x32, 0x38)


def walk(shapes):
    for sh in shapes:
        yield sh
        if sh.shape_type == 6:
            yield from walk(sh.shapes)


def by_id(slide, sid):
    for sh in walk(slide.shapes):
        if sh.shape_id == sid:
            return sh
    raise KeyError(sid)


def set_text(sh, *paras, size=None, bold=None):
    """첫 글자 조각 서식을 살려 문단만 바꿈. 문단이 모자라면 앞 문단을 복사"""
    tf = sh.text_frame
    ps = tf.paragraphs
    while len(ps) < len(paras):
        tf._txBody.append(copy.deepcopy(ps[-1]._p))
        ps = tf.paragraphs
    for p, text in zip(ps, paras):
        runs = p.runs
        if not runs:
            p.add_run()
            runs = p.runs
        runs[0].text = text
        for r in runs[1:]:
            r.text = ""
        if size:
            runs[0].font.size = Pt(size)
        if bold is not None:
            runs[0].font.bold = bold
    for p in ps[len(paras):]:
        p._p.getparent().remove(p._p)


def set_cell(cell, text, size=10.5, bold=False):
    tf = cell.text_frame
    p = tf.paragraphs[0]
    if not p.runs:
        p.add_run()
    p.runs[0].text = text
    for r in p.runs[1:]:
        r.text = ""
    p.runs[0].font.size = Pt(size)
    p.runs[0].font.bold = bold
    p.runs[0].font.name = FONT
    for extra in tf.paragraphs[1:]:
        extra._p.getparent().remove(extra._p)


def remove(sh):
    sh._element.getparent().remove(sh._element)


def drop_slide(prs, index):
    lst = prs.slides._sldIdLst
    sld = lst[index]
    prs.part.drop_rel(sld.rId)
    lst.remove(sld)


def bullets(slide, x, y, w, h, lines, size=13):
    tb = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = tb.text_frame
    tf.word_wrap = True
    for i, line in enumerate(lines):
        p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        sub = line.startswith("  ")
        r = p.add_run()
        r.text = ("   - " if sub else "• ") + line.strip()
        r.font.size = Pt(size - 1.5 if sub else size)
        r.font.name = FONT
        r.font.color.rgb = INK
        p.space_after = Pt(5)
    return tb


def picture(slide, name, x, y, max_w, max_h):
    path = os.path.join(SHOTS, name)
    w, h = Image.open(path).size
    scale = min(max_w / w, max_h / h)
    pic = slide.shapes.add_picture(path, Inches(x), Inches(y), Inches(w * scale), Inches(h * scale))
    pic.line.color.rgb = RGBColor(0xBF, 0xC8, 0xD6)
    pic.line.width = Pt(0.75)
    return pic


def clear_body(slide, keep=()):
    """결과 장의 보기 내용(그림·글 상자)을 지움. 머리 띠·배경·아래 로고는 남김"""
    for sh in list(slide.shapes):
        top, left = sh.top / 914400, sh.left / 914400
        if sh.shape_id in keep or sh.width / 914400 > 13 or top >= 7.0:
            continue
        if top >= 2.15 or (sh.has_text_frame and sh.shape_id not in keep and top >= 2.15):
            remove(sh)


def day(s):
    d = dt.date.fromisoformat(s)
    return f"{d.month}/{d.day}({'월화수목금토일'[d.weekday()]})"


def result_slide(slide, label, heading, lines, shots):
    set_text(by_id(slide, 16), label)
    set_text(by_id(slide, 24), heading)
    clear_body(slide, keep={16})
    bullets(slide, 0.55, 2.45, 5.2, 4.4, lines, size=12.5)
    y = 2.45
    room = 4.55 / len(shots)
    for name in shots:
        pic = picture(slide, name, 5.95, y, 6.9, room - 0.12)
        y += pic.height / 914400 + 0.12


def build():
    prs = Presentation(os.path.join(TEMPLATE_DIR, "13.결과보고서.pptx"))
    s = prs.slides

    # 표지(3)
    t = s[2]
    set_text(by_id(t, 4), "한경닷컴 IT교육센터")
    set_text(by_id(t, 10), "MediCode", "병원 약품 품목 마스터 정합성 점검")
    sub = by_id(t, 10).text_frame.paragraphs[1]
    sub.runs[0].font.size = Pt(26)
    sub.space_before = Pt(0)
    set_text(by_id(t, 2), "TEAM 2조", "김태경 · 김형준 · 임종서 · ○○○")
    set_text(by_id(t, 80), "[멘토] ○○○ (팀 확인)")

    # 01 개요(5)
    o = s[4]
    set_text(by_id(o, 84), "병원 약 목록(원내코드)과 정부 공식 코드(심평원 표준코드)가 어긋나도 사람이 찾기 전엔 모름. "
                           "일산병원 공개 자료를 모델로 한 가상 병원", size=10)
    set_text(by_id(o, 95), "표준코드 판 적재·비교, 입찰 내역 병합, 자동 연결, 점검 규칙 10개, 2인 승인, 재점검, 식약처 공지 대조", size=10)
    set_text(by_id(o, 106), "Java 17 · Spring Boot 4.1 · MyBatis · MariaDB 11.8 · Spring Batch · Thymeleaf · Docker · GitHub Actions", size=10)
    set_text(by_id(o, 78), "적재 → 연결 → 점검 → 처리·승인 → 재점검 → 바깥 변경 대조 → 대시보드·이력", size=10)
    set_text(by_id(o, 117), "코드 변경을 공고 전에 찾고 누가·언제·왜 바꿨는지 남김. 실데이터에서 검토 대상 188건(점검 65 + 식약처 123)", size=10)

    # 02 팀 구성(6): 역할 알약 모양은 지우고 표 칸에 글로
    m = s[5]
    for sid in (22, 7, 155, 156, 160, 180, 28, 26, 23, 25):
        try:
            remove(by_id(m, sid))
        except KeyError:
            pass
    tbl = by_id(m, 87).table
    rows = [("김태경", "(팀 확인)", "기능 31개 베이스라인 구현(PR #1~#40), 실데이터 검증(쿼리·통합테스트·업무 흐름 점검·견고성 QA), 설계·시험 산출물"),
            ("김형준", "(팀 확인)", "MediCode 주제 제안, 요구사항 v1.0.0, 점검·CSV·이력·설정 화면 버전(PR #24로 합침)"),
            ("임종서", "(팀 확인)", "요구사항 명세서 팀 공식본(MDC_PM_001), 업무 화면(/app 탭 14개)·병원 약 목록 CSV 올리기, 일일보고서, 식약처 API 직접 호출 확인(I-06)"),
            ("○○○", "멘토", "(팀 확인)")]
    for r, row in enumerate(rows, 1):
        for c, v in enumerate(row):
            set_cell(tbl.cell(r, c), v, size=10.5)
    set_text(by_id(m, 12), "* 팀원 한 명(○○○)·역할·멘토는 팀이 확인해 채움")

    # 03 절차(7): 알약 모양은 지우고 표 칸에 글로
    p = s[6]
    for sid in (21, 10, 20, 12, 19, 18, 16, 14):
        remove(by_id(p, sid))
    set_text(by_id(p, 5), "주제 조사부터 실데이터 검증까지 공개 자료(심평원·일산병원·식약처)를 기준으로 진행. 숫자는 모두 SQL로 직접 센 값", size=11)
    tbl = by_id(p, 41).table
    plan = [("사전 기획", f"{day('2026-11-23')} ~ {day('2026-11-30')}", "주제 조사·선정, 페르소나 병원(일산), 공개 자료 수집(표준코드 3개 판·입찰 공고 19건·식약처)", "MediTrace와 비교"),
            ("요구사항·설계", f"{day('2026-12-01')} ~ {day('2026-12-02')}", "요구사항 v1.0.0 + 보완안 v1.1.0, 정답표 1,803개, 설계 산출물", "범위 변경 CR-01"),
            ("개발", f"{day('2026-12-02')} ~ {day('2026-12-08')}", "기능 31개(PR #1~#40) + 업무 화면(/app), JUnit 164개, CI", "중간 점검 12/4"),
            ("시험", f"{day('2026-12-07')} ~ {day('2026-12-09')}", "쿼리 23개·통합테스트 36개 실데이터, 업무 흐름 점검·전 기능 QA·견고성 QA, 결함 12건 수정", "통과 35 · 부분 1"),
            ("마무리", f"{day('2026-12-09')} ~ {day('2026-12-11')}", "기능 동결(12/9), 최종 QA, 제출", "")]
    for r, row in enumerate(plan, 1):
        for c, v in enumerate(row):
            set_cell(tbl.cell(r, c), v, size=10)
    set_cell(tbl.cell(6, 0), "총 개발기간", size=10, bold=True)
    set_cell(tbl.cell(6, 1), f"{day('2026-11-23')} ~ {day('2026-12-11')}(총 3주)", size=10)

    # 04 수행 경과 안내(8)
    g = s[7]
    set_text(by_id(g, 8), "실제 공개 데이터(심평원 표준코드·일산병원 입찰 공고·식약처 공지)로 돌린 결과입니다")
    set_text(by_id(g, 18), "핵심 기술: Spring Batch 31만 행 적재 · SQL 점검 규칙 · 2인 승인 · 감사 이력")
    set_text(by_id(g, 33), "정확도: 가상 16품목 16/16")
    set_text(by_id(g, 67), "결과")
    set_text(by_id(g, 61), "적재 → 병합 → 자동 연결 → 점검 → 제안·승인 → 재점검 → 식약처·제조사 대조 → 대시보드·이력·CSV")
    set_text(by_id(g, 63), "범위 조정(CR-01), 정답표 1,803개로 다시 셈(I-03), 업무 화면(/app)으로 정리(CR-09), 결함 12건 수정")
    set_text(by_id(g, 65), "첨부: 화면 캡처(다음 장), 6.3 쿼리테스트, 12 통합테스트 결과, 시연 영상")
    set_text(by_id(g, 66), "화면은 집계 숫자 부분만(병원 품목 행은 넣지 않음)")
    set_text(by_id(g, 68), "첨부 자료")

    # 04 결과 ①~④(9~12)
    result_slide(s[8], "* 결과 제시 ① 데이터 적재·비교", "심평원 표준코드 판 적재와 두 판 비교", [
        "표준코드 2026-08-31 판 309,889행 · 2025-10-31 판 305,522행",
        "  Spring Batch 1,000행씩, 실패하면 [다시 실행]으로 이어 적재",
        "두 판 비교: 바뀐 코드 15,014개(4.91%), 우리 병원 영향 130품목",
        "일산병원 2026 공고 19건 병합 → 원내 1,859개(Must 1,803)",
        "엑셀로 망가진 파일(2024 판)은 적재 전에 거절",
    ], ["std.png"])
    result_slide(s[9], "* 결과 제시 ② 자동 연결", "원내 품목 ↔ 공식 코드 자동 연결", [
        "9자리 보험코드 = 13자리 표준코드의 가운데 자리",
        "① 제품코드 1,557 · ②-1 대표코드 66 · ②-2 포장코드 163 · 없음 17",
        "  1,803개 정답표와 같음, 포장코드 중 업체명이 다른 26개는 사람이 확인",
        "업체명은 (주)·주식회사·공백을 지우고 비교",
        "연도별 목록 비교 2025 → 2026: 이어짐 1,646 · 빠짐 129 · 신규 157",
    ], ["links.png", "years.png"])
    result_slide(s[10], "* 결과 제시 ③ 점검·처리·승인", "점검 규칙 → 처리 → 2인 승인 → 재점검", [
        "점검 규칙 10개(CHK-001~012, 식약처 EXT-001·002)",
        "  실데이터 검토 대상 188건 = 점검 65 + 식약처 공지 123",
        "양도양수로 끝난 코드 31건: 같은 품목의 새 업체 코드를 근거와 함께 제시",
        "제안 → 다른 사람이 승인(본인 승인은 서버 403 + DB CHECK)",
        "승인하면 이전 연결을 남기고 그 품목을 재점검 → 해소",
        "재점검은 신규·유지·재발·해소로 나눔, 처리 상태는 유지",
    ], ["dash.png", "chk004.png"])
    result_slide(s[11], "* 결과 제시 ④ 검증·품질", "실데이터 검증과 품질", [
        "JUnit 164개 + GitHub Actions(빌드·충돌 표시·마이그레이션 보호)",
        "쿼리 테스트 23개, 통합테스트 36개를 실데이터 복사본에서 실행",
        "  통과 35 · 부분 1(팀원 PC 실행 환경)",
        "결함 12건 수정: 지난해 공고 오탐, 검색 1초 → 0.1초, 동시 제안·동시 결재, 후보 3.6초 → 0.17초 등",
        "정확도: 가상 16품목 정탐 16/16",
        "식약처 공지 2,321건 수집·대조 6.5초, 원내 122품목",
    ], ["acc.png", "ext.png"])

    # 04 시연 영상(13)
    v = s[12]
    set_text(by_id(v, 55), "* 시연 영상은 별도 파일로 제출(시연 시나리오 ②~⑨: 공고·병합 → 연결 → 새 판 → 점검·제안 → 승인 → 셀프 승인 막기 → 바깥 변경 → 이력)")

    # 05 자체 평가(14)
    e = s[13]
    set_text(by_id(e, 40), "사전 기획 관점 완성도: ○/10 (팀이 정함)", "기능 31개 모두 동작, 실데이터 숫자가 정답표와 같음", size=12)
    set_text(by_id(e, 47), "잘한 점: 공개 실데이터로 숫자를 끝까지 맞춤, 2인 승인·감사 이력을 DB까지 막음", size=12)
    set_text(by_id(e, 49), "아쉬운 점: 역할 분담이 늦어 한 사람이 베이스라인을 먼저 만듦(I-02·I-11)", size=10.5)
    set_text(by_id(e, 52), "")
    set_text(by_id(e, 50), "2024 판 원본 문의(I-23), 업체명 포함 규칙 좁히기(I-20), 단위가 다른 함량 비교 값 확정(I-21)", size=12)
    set_text(by_id(e, 51), "느낀 점·경력 계획과의 연관: (각자 작성)", size=12)

    # 장마다 안내 문구(…작성한다) 자리에 요약 한 줄
    for idx, sid, text in ((4, 29, "병원 약 목록과 공식 코드의 어긋남을 자동으로 찾고, 사람이 확인·승인하고, 기록을 남기는 시스템"),
                           (5, 24, "역할 A 데이터 들여오기 · B 연결·점검 · C 처리·승인 · D 공통·화면 (담당자 이름은 팀 확인)"),
                           (6, 24, "사전 기획(주제·데이터 조사) → 요구사항·설계 → 개발 → 실데이터 시험·QA → 제출"),
                           (7, 24, "기능을 만든 과정과 실데이터로 돌린 결과"),
                           (12, 24, "세부 기능 소개·화면 구동·기능 동작 시연 영상"),
                           (13, 24, "기획 의도와의 부합, 실무 활용 가능성, 달성도·완성도에 대한 자체 평가")):
        set_text(by_id(s[idx], sid), text)

    drop_slide(prs, 1)       # 안내 장 2개
    drop_slide(prs, 0)
    path = os.path.join(OUT_DIR, "13.결과보고서.pptx")
    prs.save(path)
    return path


if __name__ == "__main__":
    print(os.path.basename(build()))
