# 적금 위젯 (Savings Widget)

적금의 현재 예상 금액, 진행률, 납입 회차, 만기 D-Day를 홈 화면 위젯으로 보여주는 모바일 앱 프로젝트입니다.

## 플랫폼 현황

| 디렉터리 | 플랫폼 | 상태 |
| --- | --- | --- |
| `android/` | Android (Kotlin · Jetpack Compose · Glance) | 초기 구현 완료 |
| `ios/` | iOS (Swift · WidgetKit 예정) | 추후 추가 예정 |

루트 [`.gitignore`](.gitignore)의 XcodeGen(`ios/project.yml`) 산출물 규칙과 [`.github/workflows/android.yml`](.github/workflows/android.yml)의 경로 필터(`android/**`)를 통해 멀티 플랫폼 모노레포 구조를 기준으로 구성되어 있습니다.

## 주요 기능 (Android)

- **적금 관리**: 적금 이름, 시작일/만기일(6·12·24·36개월 기간 칩 지원), 월 납입액, 현재 금액, 연 이자율, 만기 금액을 등록·수정·삭제할 수 있습니다.
- **자동 납입 금액 반영**: 등록된 기준일(`currentAmountDate`) 이후 매월 납입일(시작일과 같은 날짜, 해당 일자가 없는 달은 말일 클램핑, 만기일 당일 제외)마다 월 납입액만큼 현재 예상 원금을 자동으로 계산합니다.
- **입력 보조 칩**:
  - 일정대로 납입했을 때의 오늘 기준 원금 제안 (`일정대로 납입했다면 ...`)
  - 정액적립식 단리·세후(이자소득세 15.4%) 기준 예상 만기 금액 계산 (`단리·세후(15.4%) 예상 ...`)
- **Jetpack Glance 홈 화면 위젯**:
  - 실제 위젯 크기에 따라 3가지 레이아웃 자동 전환:
    - **Row** (높이 `< 100dp`): 한 줄 요약(이름, 금액, 너비 `>= 170dp`일 때 진행률·D-Day)
    - **Small** (기본): 이름, D-Day, 현재/만기 금액, 진행 바, 진행률, 납입 회차
    - **Wide** (너비 `>= 280dp`): Small 정보 + 우측 상세 정보(만기 금액, 월 납입, 연 이율, 다음 납입일/만기일)
  - 위젯 추가 및 길게 눌러 표시할 적금 재설정(`reconfigurable`), 앱 상단 바에서 위젯 고정(`위젯 추가`) 지원
- **자정 자동 갱신**: `WorkManager`(`MidnightRefreshWorker`)를 통해 매일 자정 직후(00:01) 위젯의 D-Day, 납입 회차, 예상 금액을 갱신합니다.
- **테마 지원**: Android 12 이상에서는 Material You 동적 색상을 사용하고, 미만 버전에서는 라이트/다크 커스텀 초록 팔레트를 적용합니다.

## 기술 스택 (Android)

- **언어 / 빌드**: Kotlin `2.4.21`, Gradle `9.6.0`, Android Gradle Plugin `9.5.1`
- **SDK**: `compileSdk = 37` (`compileSdkMinor = 2`, `android-37.2`), `minSdk = 26`, `targetSdk = 36`, Java 17 바이트코드 타겟 (CI는 Temurin JDK 21)
- **UI**: Jetpack Compose + Material 3 (`compose-bom 2026.11.01`)
- **위젯**: Jetpack Glance (`glance-appwidget`, `glance-material3` `1.2.0`)
- **데이터 저장 / 직렬화**: DataStore Preferences `1.2.0`, `kotlinx-serialization-json` `1.13.0`
- **백그라운드 작업**: WorkManager `2.10.0`
- **테스트**: JUnit `4.13.2`, `glance-appwidget-testing`, Instrumented `WidgetSnapshotTest`

## 디렉터리 구조

```text
savings-widget/
├── .github/workflows/
│   └── android.yml                        # 단위 테스트, Debug APK, 위젯 스냅샷 CI
├── android/
│   ├── app/src/
│   │   ├── main/java/com/hvboq/savingswidget/
│   │   │   ├── MainActivity.kt
│   │   │   ├── data/
│   │   │   │   └── SavingsRepository.kt   # 앱·위젯 공유 DataStore 저장소
│   │   │   ├── model/
│   │   │   │   ├── Format.kt              # 금액·한글 단위·이율·진행률·D-Day 포맷
│   │   │   │   ├── Savings.kt             # 적금 모델 및 JSON 직렬화
│   │   │   │   └── SavingsCalculator.kt   # 납입일·예상 원금·단리 세후 계산
│   │   │   ├── ui/
│   │   │   │   ├── Components.kt          # 천 단위 쉼표 금액 입력, 날짜 선택 필드
│   │   │   │   ├── SavingsApp.kt          # 목록/편집 화면 전환 및 날짜 갱신
│   │   │   │   ├── SavingsEditScreen.kt   # 적금 등록·수정 화면
│   │   │   │   ├── SavingsListScreen.kt   # 적금 목록 화면
│   │   │   │   ├── SavingsViewModel.kt
│   │   │   │   └── Theme.kt               # 동적 색상 및 라이트/다크 팔레트
│   │   │   └── widget/
│   │   │       ├── SavingsAppWidget.kt         # Glance 위젯 UI (Small/Wide/Row)
│   │   │       ├── SavingsWidgetConfigActivity.kt # 위젯 적금 선택·재설정 화면
│   │   │       ├── SavingsWidgetReceiver.kt
│   │   │       └── WidgetUpdater.kt       # 위젯 전체 갱신 및 자정 WorkManager 스케줄러
│   │   ├── test/java/com/hvboq/savingswidget/
│   │   │   ├── model/FormatTest.kt
│   │   │   ├── model/SavingsCalculatorTest.kt
│   │   │   └── widget/SavingsWidgetContentTest.kt
│   │   └── androidTest/java/com/hvboq/savingswidget/
│   │       └── WidgetSnapshotTest.kt      # RemoteViews PNG 스냅샷 테스트
│   ├── gradle/libs.versions.toml          # 버전 카탈로그
│   └── scripts/widget-snapshots.sh        # 에뮬레이터/기기 위젯 스냅샷 추출 스크립트
├── AGENTS.md                              # AI 코딩 에이전트용 프로젝트 가이드
├── CLAUDE.md                              # AGENTS.md 참조 파일
└── README.md
```

## 개발 환경 및 실행 방법

### 사전 요구 사항

- **JDK**: 17 이상 (CI 기준 Temurin JDK 21)
- **Android SDK**: `platforms;android-37.2` 설치 필요
- **SDK 경로 설정**: `ANDROID_HOME` 환경변수를 지정하거나 `android/local.properties`(Git 추적 제외)에 아래 내용을 추가합니다.

```properties
sdk.dir=/path/to/Android/sdk
```

### 주요 명령어

모든 Gradle 및 스크립트 명령은 `android/` 디렉터리에서 실행합니다.

```bash
cd android

# 단위 테스트 실행
./gradlew testDebugUnitTest

# 디버그 APK 빌드 (출력: android/app/build/outputs/apk/debug/)
./gradlew assembleDebug

# Lint 검사
./gradlew lintDebug

# 위젯 스냅샷 PNG 캡처 (에뮬레이터 또는 기기 연결 필요)
# 출력: small, wide, row, matured, empty × light/dark 총 10종 PNG
./scripts/widget-snapshots.sh [출력_폴더]   # 기본값: android/build/widget-snapshots
```

## CI

[`.github/workflows/android.yml`](.github/workflows/android.yml)이 `main` 브랜치 push, PR(`android/**` 또는 워크플로우 파일 변경 시), 수동 실행(`workflow_dispatch`)에서 동작합니다.

1. **Unit tests & APK (`build`)**: `./gradlew --stacktrace testDebugUnitTest assembleDebug`를 실행하고 단위 테스트 리포트(`android-unit-test-reports`)와 디버그 APK(`savings-widget-debug-apk`)를 아티팩트로 업로드합니다.
2. **Widget snapshots (`widget-snapshots`)**: API 35(`x86_64`, `google_apis`) Android 에뮬레이터에서 `./scripts/widget-snapshots.sh build/widget-snapshots`를 실행해 위젯 스냅샷 PNG(`android-widget-snapshots`)를 생성·업로드합니다.
