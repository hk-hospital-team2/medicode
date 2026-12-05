# 산출물 (설계 단계 · 기준선 BL-1~2)

학원 필수 산출물을 학원 양식 그대로 만든 것입니다. **손으로 고치지 말고** `scripts/data.py`(내용)·`scripts/meta.py`(판·개정 이력)를 고친 뒤 다시 만듭니다. 그래야 문서끼리 ID가 어긋나지 않습니다.

| 번호 | 산출물 | 파일 | 판 | 내용 |
|---|---|---|---|---|
| 0 | 개발예정 보고서 | `0.개발예정보고서.docx` | - | 표지 + 개요·수행·설계·구현·결론 |
| 1 | 마인드맵 | `1.마인드맵.png` | - | 기능정의서 대분류 → 기능 31개 |
| 2 | 요구사항 명세서 | `2.요구사항명세서.docx` | 1.1.1 | v1.0.0(김형준) 31개 + v1.1.0 보완(우선·담당·완료 확인), 유즈케이스 |
| 2.1 | 요구사항 추적표 | `2.1.요구사항추적표.xlsx` | v1.1 | 요구사항 → 기능 → 화면 → 테이블 → API → 시험, 구현 상태(12-06) |
| 3 | 기능정의서 | `3.기능정의서.xlsx` | v1.1 | FN-01~31 |
| 4 | WBS | `4.WBS.xlsx` | v1.1 | 날짜별 간트(기준일 12-06), 마일스톤, 담당별 |
| 5 | 화면설계서 | `5.화면설계서.pptx` | v1.0 | 정보구조도·유즈케이스 + 화면 11개 와이어프레임(번호 설명) |
| 6.1 | 테이블정의서 | `6.1.테이블정의서.xlsx` | v1.1 | 업무 테이블 18개, 열·형식·키·기본값 |
| 6.2 | 테이블 ERD | `6.2.테이블ERD.pptx` | v1.0 | 전체 개요 + 주제영역 6개 |
| 7 | API 명세서 | `7.api명세서.xlsx` | v1.1 | 화면·JSON API, 공통 규칙·바깥 API |
| 8 | System Architecture | `8.System_Architecture.pptx` | v1.1 | 기술 스택·구성도·요청 흐름·개발/배포·시퀀스 3장·패키지 |
| 11 | 이슈·리스크 관리대장 | `11.이슈리스크관리대장.xlsx` | v1.1 | 이슈 12 · 리스크 11 · 변경 요청 6 |

- xlsx 첫 시트 `개요` 와 pptx 첫 장에 문서 ID(MDC-xx)·판·개정 이력이 있습니다.
- 담당 A~D(A 데이터 들여오기, B 연결·점검, C 처리·승인, D 공통·화면)는 역할이 정해지면 `data.py` 의 `OWNER_NAME` 에 이름을 넣고 다시 만듭니다.
- WBS 실적·이슈는 매일 바뀝니다. `data.py` 의 `WBS`·`ISSUES` 와 기준일 `WBS_BASE` 를 고칩니다.
- 숫자(1,803 등)는 팀이 SQL·파일로 직접 센 값만 씁니다. 병원 원본 행·직원 이름은 넣지 않습니다(공개 저장소).

## 다시 만들기

```powershell
cd docs/산출물/scripts
python build_all.py
```

준비물

- Python 3 + `pip install openpyxl python-docx python-pptx pillow`
- 그림: Node.js + `npm install -g @mermaid-js/mermaid-cli@12.0.0`, Chrome (`puppeteer.json` 의 경로)
- 학원 양식: 받은 양식 파일을 `docs/산출물/_template/` 에 복사(저장소에는 올리지 않음). 다른 곳에 두었으면 `$env:MDC_TEMPLATE_DIR` 로 지정
  - 필요한 양식: `0.개발예정보고서.docx`(.doc를 Word로 docx 저장) · `2.요구사항명세서.docx` · `3.기능정의서.xlsx` · `4.WBS.xlsx` · `5.화면설계서.pptx` · `6.1.테이블정의서.xlsx` · `6.2.테이블ERD.pptx` · `7.api명세서.xlsx` · `8.System_Architecture.pptx`

| 스크립트 | 하는 일 |
|---|---|
| `data.py` | 모든 내용(요구사항·기능·화면·테이블·API·WBS·이슈)의 한 곳 |
| `meta.py` | 문서 ID·개정 이력, xlsx 꾸미기 |
| `build_diagrams.py` | Mermaid 그림 → `_build/*.mmd`·`*.png` (ERD·구성도·시퀀스·유즈케이스·정보구조도·마인드맵) |
| `build_xlsx.py` | 2.1 · 3 · 4 · 6.1 · 7 · 11 (ID 빠짐 자동 검사) |
| `build_pptx.py` | 5 · 6.2 · 8 |
| `build_docx.py` | 0 · 2 |
| `build_all.py` | 위를 차례로 + 파일 속성 작성자를 팀 이름으로 |
| `parse_req_v100.py` | 요구사항 v1.0.0 PDF 글자 → `src/requirements_v1.0.0.json` (원본이 바뀔 때만) |
| `render.ps1` · `render_xlsx.ps1` | 확인용 그림(PowerPoint·Excel 필요) |

## 다음 단계

- 2단계(구현·시험): 9 일일보고서, 6.3 쿼리테스트, 12 테스트 케이스
- 3단계(종료): 12 테스트 결과, 5 화면 캡처로 교체, 10 시연, 13 결과보고서, 15 개발소스, 16 형상관리보고서, 17 기준선 목록
