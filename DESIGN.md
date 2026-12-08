---
name: MediCode
description: 병원 EMR 업무 화면 관례를 따르는 약품 품목 마스터 정합성 점검 시스템
colors:
  brand: "#1b4a72"
  brand-deep: "#133652"
  brand-soft: "#dde8f3"
  bg: "#e8edf2"
  panel: "#ffffff"
  panel-alt: "#f6f8fa"
  head: "#dfe6ee"
  line: "#b9c4cf"
  line-soft: "#d5dce4"
  text: "#1c2733"
  muted: "#56616d"
  danger: "#c0262d"
  warn: "#b45309"
  info: "#1565c0"
  ok: "#2e7d32"
  ref: "#5f6b77"
  row-hover: "#eef4fa"
  row-selected: "#fff4c2"
  danger-bg: "#fdecec"
  danger-line: "#efb7ba"
  danger-text: "#8f1d22"
  info-bg: "#e9f2fb"
  info-line: "#b6d0ea"
  info-text: "#0d4a8a"
  topbar-sub: "#c9d6e3"
  topbar-line: "#3d5f7f"
  topbar-text: "#e4ecf4"
  disabled: "#9aa8b6"
  disabled-line: "#8a98a6"
typography:
  body:
    fontFamily: "Malgun Gothic, 맑은 고딕, Apple SD Gothic Neo, sans-serif"
    fontSize: "13px"
    lineHeight: 1.45
  brand:
    fontSize: "15px"
    fontWeight: 700
  login-title:
    fontSize: "20px"
    fontWeight: 700
  page-title:
    fontSize: "17px"
    fontWeight: 700
  section-title:
    fontSize: "14px"
    fontWeight: 700
  label:
    fontSize: "12px"
  small:
    fontSize: "11px"
  metric:
    fontSize: "22px"
    fontWeight: 700
  code:
    fontFamily: "Consolas, D2Coding, monospace"
rounded:
  sm: "2px"
spacing:
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "16px"
components:
  topbar:
    backgroundColor: "{colors.brand-deep}"
    textColor: "#ffffff"
    height: "40px"
  menu-item-active:
    backgroundColor: "{colors.brand}"
    textColor: "#ffffff"
  button-primary:
    backgroundColor: "{colors.brand}"
    textColor: "#ffffff"
    rounded: "{rounded.sm}"
    height: "28px"
    padding: "0 14px"
  button-primary-hover:
    backgroundColor: "{colors.brand-deep}"
  table-head:
    backgroundColor: "{colors.head}"
    textColor: "{colors.text}"
  table-row-selected:
    backgroundColor: "{colors.row-selected}"
  section-title:
    backgroundColor: "{colors.head}"
    rounded: "{rounded.sm}"
    padding: "5px 10px"
---

## Overview

병원 EMR 업무 화면 관례를 기본 베이스로 한다(사용자 지정, 2026-12-07). 사용자는 EMR·OCS에 익숙한 약제부·전산팀이고, 같은 사무실 PC에서 하루에 여러 번 연다. 특정 업체 EMR을 복제하지 않고 공통 관례만 따른다: 짙은 남색 위쪽 띠, 회청색 작업 공간, 흰 패널, 각진 모서리, 조밀한 표, 섹션 제목 띠, 고정된 상태 색.

모드는 Operate. 꾸밈보다 정확·속도·일관성. 같은 동작은 모든 화면에서 같은 모양이다.

## Colors

- **시스템 색(brand)**: 위쪽 띠(brand-deep), 주요 버튼, 메뉴 현재 위치, 화면 제목 밑줄. 장식에 쓰지 않는다.
- **작업 공간**: bg(회청) 위에 panel(흰색). 보조 면은 panel-alt, 표 머리·섹션 제목은 head.
- **상태 색(EMR 관례, 의미 고정)**: danger 빨강 = 긴급·위험(우선 검토, 없음) / warn 주황 = 주의 / info 파랑 = 정보 / ok 초록 = 완료·정상 / ref 회색 = 참고·시연용.
- **분류는 색으로 칠하지 않는다.** 규칙 우선순위(필수·권장) 같은 분류는 테두리 태그(must) 또는 회색. 빨강은 상태에만. 마약 지정 같은 규제 구분은 주황(warn) "주의"로 표시한다.
- **선택한 행은 연한 노랑(row-selected)**, 마우스를 올린 행은 연한 파랑(row-hover). 표는 짝수 행 줄무늬(panel-alt).

## Typography

한 글꼴(맑은 고딕). 본문 13px, 화면 제목 17px, 섹션 제목 14px, 보조 12px, 태그·꼬리말 11px, 요약 숫자 22px, 위쪽 띠 시스템 이름 15px, 로그인 제목 20px. 비율은 업무 화면답게 작게(1.15~1.3). 코드·숫자 열은 고정폭 숫자(tabular-nums), 표준코드·보험코드 같은 코드 값만 고정폭 글꼴.

## Layout

- 틀: 위쪽 띠 40px · 왼쪽 메뉴 176px(폭 고정, 넓은 표가 밀어내지 못함) · 본문. 목록·상세는 가운데 목록 + 오른쪽 상세(360~480px).
- 화면 제목 줄(page-head) 아래 2px 남색 줄, 그 아래 섹션마다 제목 띠(h2).
- 넓은 표는 `.table-scroll`로 감싸 자기 칸 안에서 가로로 넘긴다.
- 760px 이하: 메뉴를 위쪽 가로 줄로, 위쪽 띠 줄바꿈. 1100px 이하: 상세를 목록 아래로.

## Elevation & Depth

그림자 없음. 깊이는 면 색(bg → panel → head)과 1px 선으로만 나눈다.

## Shapes

모서리 2px(각진 업무용). 둥근 카드·알약 모양 버튼을 쓰지 않는다.

## Components

- **버튼(.btn)**: 높이 28px, 남색 채움, 마우스 올리면 brand-deep, 비활성은 회색. 작은 버튼 24px.
- **표(table.grid)**: 머리 head 띠·굵게·줄바꿈 없음, 칸 위쪽 정렬, 줄무늬, 행 강조, 선택 행 노랑.
- **태그(.tag)**: 11px. 상태는 채운 색(danger·warn·info·ok·ref), 분류는 테두리(must).
- **요약 칸(.card)**: 흰 패널, 라벨 12px 회색, 숫자 22px. 미구현 규칙은 reference(회색 면)와 "—".
- **상세(.detail)**: 제목 띠 + 항목 이름(회색 면)·값 두 칸 표.
- **알림(.alert/.info)**: 연한 바탕 + 같은 계열 1px 테두리. 왼쪽 굵은 색 띠는 쓰지 않는다.
- **입력**: 2px 모서리, 최소 높이 26px.
- **탭(.tabs)**: 화면 안 보기 전환. 현재 탭은 남색 글자 + 아래 2px 줄.
- **거르기 줄(.filters)**: 흰 패널 안에 라벨(12px 회색) 위·입력칸 아래. 입력칸 크기는 공통 입력 규칙, 화면 전용 스타일로 덮지 않는다.
- **눈여겨볼 줄(tr.warn)**: 실패·거부·보험코드 바뀜 등은 연한 빨강 바탕. 선택한 줄(tr.selected·aria-current)은 연한 노랑.
- **표 칸 줄바꿈**: 한글은 낱말 단위(keep-all), 띄어쓰기 없는 긴 값만 칸 안에서 끊음. 규격·코드처럼 짧은 값은 .nowrap.
- **좁은 화면(760px 이하)**: 메뉴는 위쪽 가로 줄, 표는 표 안에서 가로 스크롤. 페이지 전체가 옆으로 넘치지 않는다.

## Do's and Don'ts

- Do: 빨강은 위험·긴급에만. 결과 표기는 '오류'가 아니라 '검토 대상'.
- Do: 시연용 데이터는 회색 태그로 표시. 병원은 "일산병원 공개 자료를 모델로 한 가상 병원".
- Do: 새 화면은 page-head → 도구 줄(.upload) → 섹션 제목 띠 → 표 순서.
- Don't: 그림자·그라데이션·둥근 큰 카드·장식 애니메이션.
- Don't: 특정 업체 EMR의 로고·이름·화면 그대로 따라 하기.
- Don't: 화면 전용 `<style>`에서 공통 색·모서리를 따로 정하기. 공통 값은 app.css 변수로.
