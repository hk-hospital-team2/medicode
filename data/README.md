# data 폴더 — 원본 데이터 받는 법

이 폴더의 파일은 `.gitignore` 가 막아서 **저장소에 올라가지 않습니다.** 올라가는 것은 이 README 하나뿐입니다. 각자 아래대로 받아 같은 이름으로 둡니다.

## 1. 두는 자리와 파일 이름

```text
data/raw/
├─ hira/                                   심평원 의약품 표준코드(cp949 CSV)
│  ├─ std_code_20260831.csv                2026-08-31판 (현재 판, Must)
│  ├─ std_code_20251031.csv                2025-10-31판 (판 비교 MDC-004)
│  └─ std_code_20241014.csv                2024-10-14판 (Should)
└─ ilsan/
   ├─ bid/                                 입찰 공고 첨부 "의약품 입찰품목 내역서"
   │  ├─ 2026_regular_main_11449.xlsx      2026 정기 본공고 (Must)
   │  ├─ 2026_regular_exit_11450.xlsx      2026 정기 퇴장방지 공고 (Must)
   │  └─ {등록일}_{글번호}.xlsx             그 밖의 2026 공고 (추가 병합, Should)
   └─ drugout/
      ├─ 2026-06-26_maker_change_11772.xlsx  정기입찰 제조사 변경 안내 (MDC-021)
      └─ 2026-08-26_keep_outpatient_12014.xlsx 원외유지 약품 안내 (참고)
```

- 앱은 `medicode.data-dir`(기본 `./data/raw`) 아래에서 파일을 찾는다.
- **받은 파일을 엑셀로 열어 다시 저장하지 않는다.** 코드 앞자리 0이 사라질 수 있다(MDC-029).

## 2. 받는 곳

### 심평원 의약품 표준코드 (로그인·키 필요 없음)

- 공공데이터포털 「건강보험심사평가원_약가마스터_의약품표준코드」: <https://www.data.go.kr/data/15067462/fileData.do>
- 현재 판은 화면의 다운로드 버튼으로 받는다. 지난 판은 같은 화면 아래 **"이전 데이터"** 목록에서 기준일을 골라 받는다.
- 받은 파일 이름을 위 `std_code_기준일.csv` 로 바꾼다. 글자 형식은 cp949, 첫 줄이 머리글, 세 판 모두 열 22개로 같다.

### 일산병원 공개 엑셀 (로그인 필요 없음)

글 주소로 들어가 첨부 「의약품 입찰품목 내역서」 등을 눌러 받는다.

| 파일 | 글 | 주소 |
|---|---|---|
| `2026_regular_main_11449.xlsx` | 2026 정기 의약품 입찰 본공고 | <https://www.nhimc.or.kr/board/commBoardBidView.do?no=11449> |
| `2026_regular_exit_11450.xlsx` | 2026 정기 의약품 입찰 퇴장방지 | <https://www.nhimc.or.kr/board/commBoardBidView.do?no=11450> |
| `{등록일}_{글번호}.xlsx` | 그 밖의 2026 입찰 공고 | 위 주소에서 `no=` 뒤 번호만 바꾼다 |
| `2026-06-26_maker_change_11772.xlsx` | 2026년 정기입찰 제조사변경 안내 | <https://www.nhimc.or.kr/board/commBoardDrugOutView.do?no=11772> |
| `2026-08-26_keep_outpatient_12014.xlsx` | 2026년 원외유지 약품안내 | <https://www.nhimc.or.kr/board/commBoardDrugOutView.do?no=12014> |

- 일산병원 자료의 저작권은 병원에 있다. **저장소·슬랙 공개 채널·외부 어디에도 파일을 올리지 않는다.** 팀 내부 학습용으로만 쓴다.
- 입찰 엑셀의 "표준코드" 열은 이름과 달리 **9자리 보험코드(제품코드)**다. 표준코드 13자리의 4~12번째 자리와 같다(MDC-010).
- 본공고 + 퇴장방지 두 파일을 원내코드 기준으로 합치면 **1,803개**다(MDC-007).

### 식약처 공급중단·회수 API (MDC-027, 키 필요)

- 공공데이터포털에서 각자 활용 신청(개발계정, 자동 승인) 후 받은 키를 프로젝트 폴더 `.env` 의 `PUBLIC_API_KEY` 에만 적는다.
  - 공급중단: <https://www.data.go.kr/data/15057899/openapi.do>
  - 회수·판매중지: <https://www.data.go.kr/data/15059114/openapi.do>
- 응답 원문을 파일로 남길 때는 `data/api/` 에 둔다(역시 저장소에 안 올라감). 키가 든 요청 주소는 로그·파일에 남기지 않는다.

## 3. 같은 파일인지 확인

팀이 받은 파일의 크기와 지문(SHA-256 앞 16자리)이다. 다르면 올린 곳에서 파일이 바뀐 것일 수 있으니 팀에 알린다.

| 파일 | 크기(바이트) | SHA-256 앞 16자리 |
|---|---|---|
| `hira/std_code_20260831.csv` | 55,741,167 | `2d00689474851d81` (309,889행, 머리글 제외) |
| `hira/std_code_20251031.csv` | 54,880,067 | `8f177ced6a93fefa` |
| `hira/std_code_20241014.csv` | 48,809,323 | `8e5a9bdb1f4b7b61` |
| `ilsan/bid/2026_regular_main_11449.xlsx` | 426,170 | `58a2988ecdaa053e` |
| `ilsan/bid/2026_regular_exit_11450.xlsx` | 116,698 | `436308a5ea60f823` |
| `ilsan/drugout/2026-06-26_maker_change_11772.xlsx` | 33,180 | `9f0c91b58b4e043e` |

```powershell
Get-FileHash data\raw\hira\std_code_20260831.csv -Algorithm SHA256     # Git Bash: sha256sum 파일
```

PowerShell은 대문자로 보여 준다. 대소문자만 다르면 같은 값이다.
