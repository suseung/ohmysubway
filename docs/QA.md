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

핵심 규칙: **직통이 없으면 환승 1회 경로를 찾아 환승역 방향 열차를 보여주고, 내릴 칸·문을 알려준다.**
칸·문 데이터는 국토교통부 '철도역 빠른 환승 정보'(공공데이터포털 15151816, 2025-09-23 판) —
`tools/gen_fast_transfer.py` 가 `data/src/main/assets/fast_transfer.json` 을 만든다.

| 구간 | 기대 |
|---|---|
| 영등포 → 문래 | 환승역 **신도림**, 2호선, 칸·문 **6-2** (신창·인천 방향이라서) |
| 구로 → 문래 | 신도림, **5-1** (소요산 방향) |
| 남태령 → 낙성대 / 방배 | 사당, 각각 **4-2** / **10-4** (갈아탄 뒤 방향에 따라 갈린다) |
| 종각 → 을지로입구 | 시청, **1-1 또는 10-4** — 원본이 열차 방향을 안 적어서 어느 쪽인지 모른다 |
| 도림천 → 구로 | 신도림, **4-1** (2호선 신정지선 종점) |
| 북한산우이 → 춘천 | 환승 2회 필요 → 연결 안 됨 |
| 시청 → 공덕 | **서울**(원본은 '서울역') 공항철도 환승, 값이 있어야 한다 — 이름이 안 이어지면 칸이 통째로 빠진다 |
| 석계 → 성신여대입구 | 보문, 우이신설선, **3-4** (같은 이후 역에도 기점이 북한산우이/신설동이면 칸이 갈린다) |
| 소요산 → 문래 | 비기는 후보(시청·신도림) 중 칸이 정해지는 **신도림 6-2** |
| 잠실 → 어린이대공원(세종대) | 건대입구, **3-2 또는 7-3** (2호선 종착역이 시청/충정로라 방향을 못 맞춘다 — 확정이라 하면 실패) |
| 여의도 → 용문 | 양평이 **아니라** 공덕 (5호선 양평 ≠ 경의중앙선 양평) |
| 강남 → 성수 | 직통 — 환승 줄이 **없어야** 한다 |

**칸·문은 정확히 하나로 정해질 때만 확정이다.** 둘이 남으면 `또는` 으로 보여주고(셋 이상이면 칸 정보 없이 환승역만),
**방향 모름(1-1 또는 10-4)을 하나로 단정해서 보여주면 실패다.** 사용자는 그 칸에 서서 열차를 기다린다 —
틀린 칸을 확정처럼 알려주느니 모른다고 하는 게 낫다.

## 시나리오

### 1. 환승 로직 (앱 안 띄움)
`./gradlew :domain:test` — 전부 통과해야 한다(현재 15개). 마지막 하나는 이어지는 모든 환승 구간을 훑어 "확정은 하나일 때만 / 후보는 둘까지 / 가짜 환승역 없음"을 본다. 위 표의 구간이 실제 자산 JSON 으로 검증된다.

### 2. 위젯 설정 화면 (UI)
```bash
adb -s $E shell am instrument -w -e class com.seungsu.ohmysubway.WidgetConfigUiTest#환승이_필요한_두_역을_고르면_환승역을_알려주고_저장할_수_있다 com.seungsu.ohmysubway.test/androidx.test.runner.AndroidJUnitRunner
adb -s $E shell am instrument -w -e class com.seungsu.ohmysubway.WidgetConfigUiTest#환승_한_번으로_닿지_않는_두_역은_저장할_수_없다 com.seungsu.ohmysubway.test/androidx.test.runner.AndroidJUnitRunner
```
- 영등포 → 문래: `신도림에서 2호선(으)로 환승해요` 가 보이고 **위젯 추가가 켜져 있어야** 한다.
- 북한산우이 → 춘천: `한 번 갈아타서는 닿지 않는 역이에요` 가 보이고 **위젯 추가가 꺼져 있어야** 한다.
- 알려진 실패: `역과_배경색을_고르면_위젯_추가_버튼이_활성화된다` 는 `배경색 남색` 접근성 이름이 지금 프리셋(1호선…9호선)과 안 맞아 **이 변경 전부터** 실패한다.

### 3. 위젯 화면 (그림으로 본다)
```bash
adb -s $E shell am instrument -w -e class com.seungsu.ohmysubway.WidgetRenderCaptureTest com.seungsu.ohmysubway.test/androidx.test.runner.AndroidJUnitRunner
adb -s $E pull /sdcard/Android/data/com.seungsu.ohmysubway/files/ ./widget_png/
```
`widget_<구간>_<크기>.png` 9장(환승·방향모름·직통 × 2x1·wide·compact)을 눈으로 본다.
- 환승: 제목 아래에 `신도림 2호선 환승 · 6-2` 한 줄, 그 아래에 **1호선** 열차(구로행·동인천행처럼 환승역 쪽)
- compact(높이 70dp)는 환승 줄을 **그리지 않는다**(도착 줄이 우선) — 직통과 같아 보이는 게 맞다
- 방향 모름: `시청 2호선 환승 · 1-1 또는 10-4`
- 직통: 환승 줄 없음, 예전과 같음
- 글자가 잘리거나 도착 줄과 겹치지 않는지 (직통 compact 의 도착 줄이 반쯤 잘리는 건 이 기능 전부터의 모습)

### 4. 위젯 데이터 (실제 API)
```bash
adb -s $E shell am instrument -w -e class com.seungsu.ohmysubway.ArrivalWidgetE2ETest com.seungsu.ohmysubway.test/androidx.test.runner.AndroidJUnitRunner
```
3개 모두 통과. 운행 시간 밖이면 도착정보가 비어 있을 수 있다(오류가 아니다).

## 함정
- 칸·문 데이터는 **연 1회 갱신**이고 서울 노선만 골라 담았다(`tools/gen_fast_transfer.py` 의 `LINE_NAMES`). 새 노선이 생기면 거기에 넣는다.
- 원본의 `환승이후역명`은 칸을 가르는 값이다(사당 4호선→2호선). 접으면 틀린 칸이 나온다.
- 순환선(2호선)의 종착역이 반대편이면(두 호의 길이 차 ≤ 4) 방향을 정하지 않고 모른다고 한다.
- **역 이름은 노선 데이터(API 표기)로 맞춘다.** 원본 '서울역'→'서울', '자양'→'뚝섬유원지'. `gen_fast_transfer.py` 가 안 맞는 이름을 경고로 알려준다 — 경고가 나오면 `STATION_ALIASES` 에 넣는다.
- 이름만 같은 다른 역은 환승역으로 잡지 않는다(`TransferPlanner.NOT_A_TRANSFER`: 양평 5호선↔경의중앙선, 신촌 2호선↔경의중앙선). 새로 발견하면 거기에 넣는다.
- 같은 노선 안에서 지선으로 갈아타는 구간(1호선 경인선↔경부선, 2호선 본선↔성수·신정지선, 5호선 하남검단산행↔마천행)은 **지원하지 않는다**(이 기능 전부터의 한계). 설정 화면이 "안내할 수 없어요"라고 한다.
- 환승 걸음 시간은 반영하지 않는다 — 환승역이 여럿이면 정차 역 수 합이 적은 쪽을 고른다.
