# ohmysubway QA

공통 규칙은 `~/ohmysideproject/docs/qa-agent.md` 를 먼저 읽는다. 여기엔 이 앱에만 해당하는 것만 적는다.

## 준비

```bash
cd ~/ohmysideproject/app/ohmysubway
export JAVA_HOME=$(/usr/libexec/java_home -v 17)   # 이 앱은 JDK 17 이 필요하다
./gradlew :domain:test                              # 환승 로직 단위 테스트(앱 안 띄움)
./gradlew assembleDebug assembleDebugAndroidTest
E=emulator-5560
adb -s $E install -r -t app/build/outputs/apk/debug/app-debug.apk
adb -s $E install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $E shell appwidget grantbind --package com.seungsu.ohmysubway --user 0
```

- **실기기에는 설치하지 않는다.** 특히 사용자가 쓰는 폰(SM-A315N, 무선 연결 `adb-RF9N…`)은 건드리지 않는다.
  `./gradlew connectedAndroidTest` 도 쓰지 않는다 — 연결된 **모든** 기기에 깔고 끝나면 앱을 지운다(위젯 바인딩이 날아간다).
  항상 `adb -s emulator-5560 shell am instrument …` 로 기기를 지정한다.
- 에뮬레이터는 arm64 만 뜬다. `emulator-5554` 는 다른 세션 것.
- **한글은 `adb shell input text` 로 못 친다.** 역 입력은 UiAutomator 테스트(`StationPickerRobot`)로 한다.
- **`am instrument` 는 앱 프로세스를 다시 시작한다.** 손으로 띄운 위젯 설정 화면은 닫힌다 — 설정 화면은 테스트가 직접 연다.
- 서울 실시간 API 키(`local.properties` 의 `SEOUL_SUBWAY_API_KEY`)는 일 1,000회 제한이다. 반복 실행을 아껴 쓴다.

## 환승 안내 (한 노선으로 안 이어지는 두 역)

핵심 규칙: **직통이 없으면 환승 1회 경로를 찾아 환승역 방향 열차를 보여주고, 위젯에 "신도림 2호선 환승" 처럼 어디서 갈아타는지만 한 줄 보여준다.**
(내릴 칸·문 안내는 사용자가 필요 없다고 해서 2026-10-28 에 뺐다.)

| 구간 | 기대 |
|---|---|
| 영등포 → 문래 | 환승역 **신도림**, 2호선 |
| 남태령 → 낙성대 | **사당**, 4호선 → 2호선 |
| 시청 → 공덕 | **서울**, 공항철도 |
| 북한산우이 → 춘천 | 환승 2회 필요 → 연결 안 됨 |
| 여의도 → 용문 | 양평이 **아니라** 다른 환승역 (5호선 양평 ≠ 경의중앙선 양평) |
| 강남 → 성수 | 직통 — 환승 줄이 **없어야** 한다 |

## 내릴 자리 (위젯마다 직접 적는 자리)

설정 화면의 한 줄 입력칸 **"내릴 자리(선택)"** 에 적은 값(예: `3-3`, `계단 앞 4-1`, 최대 20자)을 위젯 머리글의 역 이름 뒤 괄호로 붙인다(따로 줄을 두지 않는다, 2026-10-28 사용자 요청).
- 예: `불광→합정 (3-3)`. 환승 구간이면 그 아래 환승 줄은 `신도림 2호선 환승` 만.
- 비워 두면 괄호 없이 역 이름만. compact 에서도 머리글이라 보인다. 머리글은 한 줄이라 자리가 길면 뒤가 잘린다.

**이미 놓인 위젯 다시 설정**: `arrival_widget_info.xml` 의 `widgetFeatures="reconfigurable"` 이라 Android 12+ 런처에서
위젯을 길게 누르면 설정(연필) 메뉴가 뜬다. 열리면 역·색·투명도·자리가 **미리 채워지고** 버튼이 `위젯 추가` 대신 **`저장`** 이다.
역을 그대로 두고 저장하면 받아둔 도착정보·환승 안내가 **지워지지 않는다**(색·자리만 바뀜). 역을 바꾸면 새로 조회한다.
뒤로가기로 나가면 저장 없이 위젯이 그대로 남아야 한다(새 위젯 추가 때만 취소 = 위젯 제거).

## 시나리오

### 1. 환승 로직 (앱 안 띄움)
`./gradlew :domain:test` — 전부 통과해야 한다(`TransferPlannerTest`). 마지막 하나는 이어지는 모든 환승 구간을 훑어 "가짜 환승역 없음 / 같은 노선끼리 환승 없음"을 본다. 위 표의 구간이 실제 노선 자산 JSON 으로 검증된다.

### 2. 위젯 설정 화면 (UI)
```bash
adb -s $E shell am instrument -w -e class com.seungsu.ohmysubway.WidgetConfigUiTest#환승이_필요한_두_역을_고르면_환승역을_알려주고_저장할_수_있다 com.seungsu.ohmysubway.test/androidx.test.runner.AndroidJUnitRunner
adb -s $E shell am instrument -w -e class com.seungsu.ohmysubway.WidgetConfigUiTest#환승_한_번으로_닿지_않는_두_역은_저장할_수_없다 com.seungsu.ohmysubway.test/androidx.test.runner.AndroidJUnitRunner
```
- 영등포 → 문래: `신도림에서 2호선(으)로 환승해요` 가 보이고 **위젯 추가가 켜져 있어야** 한다.
- 북한산우이 → 춘천: `한 번 갈아타서는 닿지 않는 역이에요` 가 보이고 **위젯 추가가 꺼져 있어야** 한다.
- 알려진 실패: `역과_배경색을_고르면_위젯_추가_버튼이_활성화된다` 는 `배경색 남색` 접근성 이름이 지금 프리셋(1호선…9호선)과 안 맞아 **이 변경 전부터** 실패한다.

### 2-1. 다시 설정 (UI)
```bash
adb -s $E shell am instrument -w -e class com.seungsu.ohmysubway.WidgetReconfigureUiTest com.seungsu.ohmysubway.test/androidx.test.runner.AndroidJUnitRunner
```
- 이미 설정된 위젯(영등포→문래, 자리 7-3, 2호선색 60%)으로 설정 화면을 열면 역·자리·색이 채워져 있고 버튼은 `저장`
- 자리를 `4-1` 로 바꿔 저장 → 저장된 값의 자리만 바뀌고 도착정보·환승 안내·색은 그대로
- 캡쳐 `widget_reconfigure.png` 로 라이트·다크(`cmd uimode night yes`) 모두 입력칸 라벨·테두리가 보이는지 본다
- 실제 런처 길게 누르기 → 설정 메뉴는 테스트가 못 한다. 손으로 한 번 본다(Android 12+ 런처).

### 3. 위젯 화면 (그림으로 본다)
```bash
adb -s $E shell am instrument -w -e class com.seungsu.ohmysubway.WidgetRenderCaptureTest com.seungsu.ohmysubway.test/androidx.test.runner.AndroidJUnitRunner
adb -s $E pull /sdcard/Android/data/com.seungsu.ohmysubway/files/ ./widget_png/
```
`widget_<구간>_<크기>.png` 16장(환승·환승+자리·직통·직통+자리 × 2x1·narrow(160dp)·wide·compact)을 눈으로 본다.
- 환승: 제목 아래에 `신도림 2호선 환승` 한 줄(칸·문 번호가 **없어야** 한다), 그 아래에 **1호선** 열차(구로행·동인천행처럼 환승역 쪽)
- compact(높이 70dp)는 환승 줄을 **그리지 않는다**(도착 줄이 우선) — 직통과 같아 보이는 게 맞다
- 직통: 환승 줄 없음, 예전과 같음
- 자리: 머리글 `영등포→문래 (7-3)` / `강남→성수 (계단 앞 4-1)` — 따로 줄이 없어야 하고, 환승 줄은 `신도림 2호선 환승` 만
- **갱신 시각(예: `01:49`, 실패 시 `!01:49`)이 머리글 오른쪽에 없어야 한다** — 2026-10-28 에 뺐다. 시각 데이터(`updatedAtMillis`)는 30초 안 재조회 생략·실패 시 직전 결과 유지 판단에 그대로 쓰인다(E2E 의 "갱신 시각이 기록돼야 한다" 단언은 데이터 검사라 남는다).
- 글자가 잘리거나 도착 줄과 겹치지 않는지 (직통 compact 의 도착 줄이 반쯤 잘리는 건 이 기능 전부터의 모습)

### 4. 위젯 데이터 (실제 API)
```bash
adb -s $E shell am instrument -w -e class com.seungsu.ohmysubway.ArrivalWidgetE2ETest com.seungsu.ohmysubway.test/androidx.test.runner.AndroidJUnitRunner
```
3개 모두 통과. 운행 시간 밖이면 도착정보가 비어 있을 수 있다(오류가 아니다).

- **설정의 '버전확인' 행 새 버전 뱃지(designsystem 0.4.1 SsLabelBadge)**: 새 버전이 있을 때만 버전 글자 왼쪽에 빨간 알약 모양 "N" 이 보이고(라이트·다크 모두), 없으면 안 보인다. 행을 눌러 업데이트 확인으로 가는 동작은 그대로.

## 함정
- 예전 버전이 저장한 위젯 JSON 에는 `transfer.carDoors`·`directionKnown` 키가 남아 있다. `ArrivalWidgetData.decode` 가 `ignoreUnknownKeys` 라 그냥 무시된다 — 업데이트 후 기존 위젯이 "역을 설정해주세요"로 돌아가면 실패다.
- 이름만 같은 다른 역은 환승역으로 잡지 않는다(`TransferPlanner.NOT_A_TRANSFER`: 양평 5호선↔경의중앙선, 신촌 2호선↔경의중앙선). 새로 발견하면 거기에 넣는다.
- 같은 노선 안에서 지선으로 갈아타는 구간(1호선 경인선↔경부선, 2호선 본선↔성수·신정지선, 5호선 하남검단산행↔마천행)은 **지원하지 않는다**(이 기능 전부터의 한계). 설정 화면이 "안내할 수 없어요"라고 한다.
- 환승 걸음 시간은 반영하지 않는다 — 환승역이 여럿이면 정차 역 수 합이 적은 쪽을 고른다(비기면 먼저 찾은 쪽).
