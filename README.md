# 성경 1년 1독 챌린지 (온양삼일교회)

종이 「성경 1년 1독 진도표」(하루 4장 · 월~토 · 주일은 쉼, 298일)를 그대로 옮긴 말씀 체크리스트입니다.

- **아이폰 (웹앱)**: https://seongok.github.io/bible1year/ — Safari 로 열고 공유 버튼 → '홈 화면에 추가'
- **안드로이드 앱**: https://github.com/seongok/bible1year/releases/latest/download/Bible1Year.apk
  (웹 페이지를 안드로이드로 열면 '앱 설치 파일 받기' 버튼이 보입니다) · 패키지 `kr.onyangsamil.bible1year` · 최소 Android 7.0 · 권한 없음
- 두 버전 모두 같은 화면 파일 `app\assets\index.html` 을 씁니다.

## 아이폰(웹앱) 업데이트

`app\assets` 안의 파일을 고쳐서 GitHub `main` 브랜치에 올리면 1~2분 뒤 자동으로 반영됩니다
(`.github\workflows\pages.yml`). 홈 화면 아이콘으로 열 때 인터넷이 되면 새 화면을 받아 옵니다.
로고·아이콘 그림을 바꿨다면 `app\assets\sw.js` 의 `CACHE` 숫자를 올려 주세요.

- 링크 미리보기 그림: `tools\make-og.ps1` (문구는 `tools\og-text.json`)
- 웹 기록은 휴대폰 브라우저(홈 화면 앱) 안에 저장됩니다. 홈 화면 앱을 지우면 기록도 지워집니다.

## 동작 방식

- 1,189장을 순서대로 하루 4장씩 나눠 298일차를 만듭니다. 진도표의 1~298일차와 표기가 같습니다.
- 시작일(기본: 그 해 1월 1일)부터 **주일을 빼고** 날짜를 배정합니다. 2027년은 12월 14일(화)에 끝나고, 12/15~31은 보충 기간입니다.
- 설정에서 **연도만 바꾸면** 그 해 날짜로 진도표가 다시 만들어집니다. 체크 기록은 연도별로 따로 저장돼서, 연도를 바꿔도 예전 기록이 사라지지 않습니다.
- 한 해가 끝나면 첫 화면에 「다음 해 시작」 안내가 나옵니다.
- 시작일 직접 지정(중간에 시작하는 분), 이름 표시, 연도별 기록 초기화를 설정에서 할 수 있습니다.
- 「말씀 읽기」는 대한성서공회 개역개정 본문을 휴대폰 브라우저로 엽니다.

## 파일 구성

| 경로 | 내용 |
|---|---|
| `app\assets\index.html` | 화면 전체(진도표 데이터·날짜 계산·체크 기록). 아이폰 버전에서도 그대로 재사용 |
| `app\assets\logo_*.png` | 교회 로고 (모서리·하단) |
| `app\src\...\MainActivity.java` | WebView + 저장(SharedPreferences) + 뒤로가기 |
| `app\res\` | 앱 이름, 아이콘(교회 로고), 테마 |
| `build.ps1` | APK 빌드 스크립트 (Gradle 없이 aapt2 · javac · d8 · apksigner) |
| `tools\make-images.ps1` | 로고 원본으로 아이콘·로고 이미지 다시 만들기 |
| `tools\serve.ps1` | 브라우저 미리보기용 작은 서버 (`?today=2027-03-07` 로 날짜 바꿔 보기) |

## 다시 빌드하기

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File E:\Bible1Year\build.ps1 -VersionCode 2 -VersionName 1.1
```

- 필요 도구: `E:\AndroidSDK` (build-tools 34.0.0, android-34), `C:\Program Files\Java\jdk-15.0.1`
- 수정본을 나눠줄 때마다 `-VersionCode` 를 1씩 올려야 기존 설치 위에 업데이트됩니다.
- 새 APK 를 받기 링크에 올리기 (커밋·push 뒤):

```powershell
$env:PATH = 'E:\Tools\MinGit\cmd;E:\Tools\gh\bin;' + $env:PATH
gh release create v1.0.3 E:\Bible1Year\dist\Bible1Year.apk --title "v1.0.3" --notes "바뀐 점"
```

## ⚠ 서명 키는 꼭 백업하세요

`signing\` 폴더(`bible1year.jks`, `keystore-password.txt`)가 없어지면 같은 앱으로 업데이트할 수 없습니다.
USB나 클라우드에 따로 복사해 두세요. 다른 사람에게는 공유하지 마세요.
