# 작업 규칙 — 브랜치 · 커밋 · PR (CONTRIBUTING)

Git이 처음이어도 이 문서만 순서대로 따라 하면 됩니다. AI 도구에게 "`CONTRIBUTING.md` 3절대로 브랜치 만들어줘"처럼 시켜도 됩니다.
명령은 Windows **PowerShell** 기준입니다(Git Bash·macOS도 같은 명령, 다른 곳만 따로 적음).

실행 방법·DB·시험은 [DEVELOPMENT.md](DEVELOPMENT.md), 팀 공통 규칙은 [AGENTS.md](AGENTS.md)에 있습니다.

## 0. 용어 6개

| 용어 | 뜻 |
|---|---|
| 레포(Repository) | 프로젝트 폴더. GitHub에 있는 원본과 내 PC에 받은 사본이 있다 |
| 브랜치(Branch) | 작업용 줄기. 내 브랜치에서 작업하면 팀 통합본(`develop`)은 안전하다 |
| 커밋(Commit) | "여기까지 저장". 메시지로 무엇을 바꿨는지 남긴다 |
| push / pull | push = 내 PC → GitHub로 올리기 / pull = GitHub → 내 PC로 받기 |
| PR(Pull Request) | "내 브랜치를 develop에 합쳐 주세요" 요청서. 만든 사람이 직접 확인하고 합친다 |
| CI | PR을 올리면 GitHub 서버가 자동으로 빌드·시험을 돌리는 것. 빨간 X면 확인하고, 모르겠으면 슬랙에 알린다 |

## 1. 처음 한 번만

1. **조직 초대 수락:** GitHub 가입 이메일 또는 GitHub 오른쪽 위 알림에서 `hk-hospital-team2` 초대를 수락한다(7일 지나면 만료).
2. **Git 설치 확인:** `git --version` 이 `git version 2.xx` 로 나오면 된다. 안 나오면 <https://git-scm.com> 에서 기본값으로 설치.
3. **이름·이메일:** 이메일은 GitHub 계정에 등록된 것을 써야 내 기여로 잡힌다.

```powershell
git config --global user.name "내GitHub아이디"
git config --global user.email "GitHub에-등록된-이메일"
git config --global core.quotepath false     # 한글 파일 이름이 숫자로 깨져 보이지 않게
```

4. **레포 받기와 첫 실행:** [DEVELOPMENT.md 1절](DEVELOPMENT.md#1-처음-한-번-실행하기)대로 한다.
5. 처음 push하면 GitHub 로그인 창이 뜬다. 한 번 로그인하면 다음부터는 안 뜬다.

## 2. 브랜치 구조

```text
main       제출용. 기준선(12-09 기능 동결, 12-11 제출) 때만 PM이 develop을 합친다
  ↑ PR (PM)
develop    팀 통합본. 평소 작업이 모이는 곳. 레포의 기본 브랜치
  ↑ PR (혼자 만들고 합쳐도 됨. CI 자동 실행)
feature/<담당>-<기능>    내 작업 1개.  예: feature/A-stdcode-load, feature/B-link-auto, feature/C-proposal
fix/<담당>-<내용>        고장 고침.     예: fix/D-login-lock
```

- 김형준(andykim) 구현본은 `andykim/medicode` 브랜치에 있다. 팀 코드(`kr.medicode`)와 폴더 구조는 같지만 코드가 달라서, develop에 합치기 전에 팀과 먼저 정한다.
- `main`·`develop` 에는 직접 push할 수 없다(GitHub가 막는다). 반드시 PR로 합친다.
- 담당은 A·B·C·D(README "담당" 표). 기능 이름은 영어 소문자와 줄표(-)로 짧게.
- 브랜치는 작게, 오래 두지 않는다. **하루~이틀 안에 PR** 을 올리는 크기로 나눈다.

## 3. 매일 하는 흐름

레포 폴더(`medicode`)에서 순서대로.

### ① 최신 develop 받기

```powershell
git switch develop
git pull
```

### ② 내 브랜치 만들기

```powershell
git switch -c feature/A-stdcode-load
```

`-c` 는 새로 만들 때만. 이미 있는 내 브랜치로 돌아갈 때는 `git switch feature/A-stdcode-load`.

### ③ 작업하고 저장(커밋)

```powershell
git status                     # 바뀐 파일 보기. application-local.yml 이나 data/ 파일이 없어야 정상
git add 파일이름               # 올릴 파일만 고르기 (모두면 git add .)
git diff --cached              # 올라갈 내용 마지막 확인
git commit -m "[MDC-003] 표준코드 CSV 적재 Job 추가"
```

**커밋 메시지:** `[요구사항 번호] 무엇을 했는지` 한글 한 줄.

| 경우 | 예 |
|---|---|
| 요구사항 기능 | `[MDC-010] 자동 연결 ②-2에 업체명 확인 추가` |
| 여러 요구사항 | `[MDC-013,MDC-014] 형식 오류·허가 취소 점검 규칙` |
| 요구사항 밖 공통 일 | `[공통] 페이지 나누기 부품 추가`, `[설정] POI 의존성 추가`, `[문서] DEVELOPMENT 5절 보완`, `[시험] 적재 시험 데이터 추가` |

- 한 커밋에는 한 가지 일만. 작업 중간에 커밋을 여러 번 해도 된다(합칠 때 하나로 묶인다).
- 커밋 메시지·PR·이슈에 비밀값을 적지 않는다.

### ④ GitHub에 올리기(push)

```powershell
git push -u origin feature/A-stdcode-load    # 처음
git push                                     # 두 번째부터
```

### ⑤ PR 만들기 → 4절

### ⑥ 합쳐진 뒤 정리

```powershell
git switch develop
git pull
git branch -d feature/A-stdcode-load
```

다음 작업은 다시 ①부터.

## 4. PR 만들고 합치기 (GitHub 화면)

1. push하면 레포 페이지에 노란 줄 **Compare & pull request** 가 보인다. 누른다.
   (안 보이면 **Pull requests** → **New pull request** → compare에서 내 브랜치 선택)
2. 맨 위가 **base: develop ← compare: 내 브랜치** 인지 확인한다.
3. 제목은 커밋 메시지 모양으로 쓴다. 예: `[MDC-003] 표준코드 적재`
4. 자동으로 나온 틀(무엇을 / 왜 / 확인 방법 / 점검표)을 채우고 **Create pull request**.
5. 아래쪽 **CI**(자동 빌드·시험, 2~3분)가 끝나기를 기다린다.
   - 초록 ✓ → 다음으로.
   - **빨간 X → Details 를 눌러 실패한 시험을 본다.** 내 변경 때문이면 고쳐서 다시 push한다(PR에 자동 반영). 원인을 모르겠거나 내 변경과 상관없어 보이면 **슬랙에 PR 링크와 함께 "CI 실패, 확인 부탁"** 을 남긴다.
6. 아래 "합치기 전에 스스로 볼 것"을 확인하고 **Squash and merge** → **Confirm**. 내 커밋들이 develop에 한 줄로 들어간다.
   - **리뷰·승인을 기다리지 않고 혼자 합쳐도 된다.** 다른 사람 의견이 필요하면 슬랙에 링크를 올려 부탁한다.
   - CI가 빨간 X여도 GitHub가 합치기를 막지는 않는다. 그래도 **빨간 X인 채로 합쳤다면 반드시 슬랙에 알린다**(develop을 받은 팀원 모두의 시험이 깨질 수 있다).
7. 합쳐지면 GitHub의 브랜치는 자동으로 지워진다. 내 PC는 3절 ⑥으로 정리.

**develop → main(기준선 때, PM만):** base를 `main`, compare를 `develop` 으로 PR을 만들고 **Create a merge commit** 으로 합친 뒤 태그를 단다(`v1.0.0-rc`, `v1.0.0`). main 쪽은 Squash를 쓰지 않는다(쓰면 다음 기준선 때 같은 내용이 또 충돌한다).

### 합치기 전에 스스로 볼 것 (1분)

**Files changed** 탭을 한 번 훑는다.

- [ ] `application-local.yml`, 원본 데이터, 비밀번호·키가 없다
- [ ] 이미 합쳐진 `db/migration/` 파일을 고치지 않았다(새 파일만 추가)
- [ ] 남의 패키지나 공용 파일(AGENTS.md 3절 6번)을 고쳤다면 슬랙에 알렸다
- [ ] CI가 초록 ✓ 이다. 아니면 슬랙에 알렸다

다른 사람 PR을 보다가 이상한 곳이 있으면 그 줄의 **+** 를 눌러 댓글을 남긴다(합쳐진 뒤라도 괜찮다).

## 5. 이슈 (할 일 등록)

- 일 1개 = 이슈 1개. **Issues → New issue → 기능 작업 / 버그 신고** 틀을 고른다.
- 라벨: 담당(`A`·`B`·`C`·`D`) 1개 + 우선(`must`·`should`). 틀이 `feat`·`bug` 는 자동으로 붙인다.
- PR 본문에 `Closes #이슈번호` 를 적으면 PR이 합쳐질 때 이슈가 자동으로 닫힌다.

## 6. 기준선과 태그

| 기준선 | 날짜 | 하는 일 |
|---|---|---|
| BL-2 중간 | 12-04 | develop에 뼈대 + 데이터 흐름 한 번 |
| BL-3 기능 동결 | 12-09 정오 | 이후 새 기능 금지, 고장 고침만. develop → main, 태그 `v1.0.0-rc` |
| BL-4 제출 | 12-11 | main 태그 `v1.0.0` |

기준선 뒤 요구사항·설계를 바꾸려면 이슈 관리대장에 변경 요청(CR-nn)을 적고 팀이 정한다.

## 7. 이럴 땐 이렇게

### develop(또는 main)에 push했더니 거부됐다 (`protected branch`, `rejected`)

PR로만 합치게 잠겨 있다. 지금 작업을 브랜치로 옮겨서 올린다.

```powershell
git switch -c feature/담당-기능
git push -u origin feature/담당-기능
```

그다음 4절대로 PR을 만든다. PR이 합쳐진 뒤 내 PC의 develop을 GitHub와 똑같이 맞춘다(**브랜치로 옮겨 push한 다음에만**).

```powershell
git switch develop
git fetch origin
git reset --hard origin/develop
```

### 커밋하기 전에, develop에서 작업하고 있었다는 걸 알았다

바뀐 내용은 그대로 둔 채 브랜치만 새로 만들면 변경이 새 브랜치로 따라간다.

```powershell
git switch -c feature/담당-기능
```

### PR에 "This branch has conflicts"(충돌)가 뜬다

다른 사람이 같은 파일의 같은 곳을 먼저 고쳐 합친 경우다.

```powershell
git switch develop
git pull
git switch 내브랜치
git merge develop
```

충돌 난 파일을 열면 이런 표시가 있다.

```text
<<<<<<< HEAD
내가 쓴 내용
=======
develop에 있던 내용
>>>>>>> develop
```

남길 내용만 남기고 표시 줄 3개를 지운 뒤 저장한다. 그리고 `git add .` → `git commit -m "[공통] develop과 충돌 해결"` → `git push`.
표시 줄이 남아 있으면 CI가 빨간 X를 낸다. 어느 쪽을 남길지 애매하면 그 부분을 쓴 팀원에게 슬랙으로 묻는다.

### 같은 테이블을 두 사람이 동시에 바꿨다

마이그레이션 파일 이름은 시각이 달라 충돌하지 않지만, 내용이 서로 부딪칠 수 있다(같은 컬럼 추가 등). develop을 받아 `.\gradlew.bat test` 를 돌려 보고, 실패하면 늦게 합치는 쪽이 **새 마이그레이션 파일**로 맞춘다. 이미 합쳐진 파일은 고치지 않는다.

### 무엇을 바꿨는지 보고 싶다 / 커밋 안 한 변경을 버리고 싶다

```powershell
git status
git diff
git restore 파일이름      # 되돌릴 수 없으니 주의
```

### 실수로 비밀번호나 API 키를 올렸다

커밋을 지워도 GitHub 기록에 남는다. **지우는 것보다 그 값을 못 쓰게 하는 게 먼저다.**

1. 공공데이터포털 키는 다시 발급받고, 비밀번호는 바꾼다(DB 비밀번호면 `application-local.yml` 과 MariaDB 계정 비밀번호를 함께 바꾼다. DEVELOPMENT.md 2절).
2. 슬랙에 바로 알린다. 무엇이, 어느 커밋에 올라갔는지 적는다.
3. 다음 커밋에서 파일을 빼고, 기록에서 지울지는 PM과 정한다.

원본 데이터(병원 엑셀·심평원 CSV)를 올렸을 때도 같은 순서로 알리고 뺀다.

## 8. AI 도구와 함께 쓰기

팀 규칙은 [AGENTS.md](AGENTS.md)에 있고 도구가 자동으로 읽는다(Claude Code는 `CLAUDE.md` → `AGENTS.md`). AI는 그 규칙에 따라 **사람 확인 없이 커밋·push·merge하지 않는다.**

이렇게 시킬 수 있다.

- "`CONTRIBUTING.md` 3절대로 `feature/B-link-auto` 브랜치를 만들어줘"
- "바뀐 파일을 보여주고, 커밋 메시지 규칙에 맞게 커밋해줘"
- "push하기 전에 올라갈 파일 목록과 비밀값이 없는지 먼저 보여줘"
- "PR에 충돌이 났어. 어느 부분이 왜 충돌인지 설명해줘"
- "CI가 실패했어. 실패한 시험과 원인을 알려줘"

AI가 만든 코드도 올리는 사람이 읽고 돌려 보고, 무슨 일을 하는지 설명할 수 있어야 한다. PR 점검표에 쓴 도구를 적는다.
