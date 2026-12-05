# AGENTS.md

이 문서는 AI 코딩 에이전트가 `savings-widget` 저장소에서 일관되고 안전하게 작업하기 위한 기준을 정의합니다.

## 1. 저장소 구조

- 플랫폼별 최상위 폴더를 두는 모노레포 구조입니다.
  - `android/`: Android 앱 및 홈 화면 위젯 (`com.hvboq.savingswidget`)
  - `ios/`: 추후 추가 예정 (`.gitignore`에 XcodeGen `ios/project.yml` 관련 규칙만 선반영됨)
- Android 관련 빌드·테스트·스크립트 작업은 모두 `android/` 디렉터리에서 수행합니다.

## 2. Android 아키텍처 및 파일 맵

소스 루트: `android/app/src/main/java/com/hvboq/savingswidget/`

- `model/` (순수 JVM 로직, **Android 프레임워크 의존성 금지**)
  - `Savings.kt`: `Savings` 데이터 클래스, `LocalDateSerializer`(ISO-8601 문자열), `SavingsJson`(`ignoreUnknownKeys = true`, 파싱 실패/null 시 빈 리스트 반환)
  - `SavingsCalculator.kt`: 납입일 계산(`depositDates`), 상태 계산(`status`), 일정상 납입 원금(`scheduledPrincipal`), 단리 세후 예상 만기 금액(`estimateFinalAmount`)
  - `Format.kt`: 천 단위 쉼표(`grouped`), `won`, `compactWon`, `koreanUnits`, `rateNumber`/`rate`, `percent`, `dDay`, `shortDate`, `fullDate`
- `data/`
  - `SavingsRepository.kt`: 앱과 위젯이 공유하는 단일 Preferences DataStore(`name = "savings"`, 키 `"savings_json"`)
- `ui/` (Jetpack Compose + Material 3)
  - `SavingsApp.kt`: 별도 Navigation 라이브러리 없이 `editingId` 상태로 목록/편집 화면 전환, `LifecycleResumeEffect`로 앱 복귀 시 `today` 갱신
  - `SavingsViewModel.kt`: `SavingsRepository` 구독 및 저장/삭제 후 `WidgetUpdater.refresh()` 호출, 위젯 고정 요청(`requestPinGlanceAppWidget`)
  - `SavingsListScreen.kt`: 적금 목록 카드, 빈 상태 안내, 상단 바 위젯 추가 버튼
  - `SavingsEditScreen.kt`: 적금 등록/수정/삭제 폼, 6/12/24/36개월 기간 칩, 일정 원금/예상 만기 금액 제안 칩
  - `Components.kt`: `AmountField`(최대 13자리, `ThousandsSeparatorTransformation`), `DateField`
  - `Theme.kt`: `LightColors`, `DarkColors`, `SavingsTheme`(Android 12+ 동적 색상 / 미만 커스텀 초록 팔레트)
- `widget/` (Jetpack Glance + WorkManager)
  - `SavingsAppWidget.kt`: `SizeMode.Exact` 기반 위젯(`RowContent` / `WideContent` / `SmallContent`), `SavingsWidgetTheme`, `fittedFontSize()`
  - `SavingsWidgetConfigActivity.kt`: 위젯 추가·재설정(`reconfigurable`) 시 표시할 적금 선택 화면
  - `SavingsWidgetReceiver.kt`: 위젯 업데이트 시 자정 갱신 예약(`onUpdate`), 마지막 위젯 제거 시 취소(`onDisabled`)
  - `WidgetUpdater.kt`: `WidgetUpdater.refresh()` 및 `MidnightRefreshWorker`(매일 00:01 실행 후 다음 날 작업 체이닝)

## 3. 핵심 도메인 불변 규칙

1. **iOS 계산 규칙 동등성**: `SavingsCalculator.kt`의 모든 계산 규칙은 추후 추가될 iOS `SavingsCalculator.swift`와 동일하게 유지해야 합니다.
2. **납입일 규칙**:
   - 시작일부터 `startDate.plusMonths(k)`로 매월 같은 날짜를 계산합니다(해당 달에 없는 날짜는 말일로 클램핑, 예: `1/31 → 2/28`).
   - 만기일 당일과 그 이후는 납입일이 아닙니다(`!date.isBefore(maturityDate)`에서 중단).
   - 무한 루프 방지를 위해 `MAX_DEPOSITS = 1200` 제한을 둡니다.
3. **예상 원금 계산**:
   - `estimatedPrincipal = currentAmount + monthlyAmount * count(depositDate > currentAmountDate && depositDate <= today)`
   - 편집 화면 저장 시 `currentAmountDate = today`로 기록하고, 수정 화면 진입 시 현재 금액 입력 필드는 `SavingsCalculator.status(initial, today).estimatedPrincipal`로 초기화합니다.
4. **만기 및 진행률 표시 규칙**:
   - `!today.isBefore(maturityDate)`이면 `isMatured = true`, `displayAmount = finalAmount`, `progress = 1.0`.
   - 만기 전에는 `displayAmount = estimatedPrincipal`.
   - `Format.percent(progress)`는 `floor(progress * 100 + 1e-9)`로 내림 처리해 만기 전 `100%`로 반올림되지 않게 유지합니다.
5. **단리·세후 예상 만기 금액 공식**:
   - 기본 세율 `INTEREST_TAX_RATE = 0.154`(소득세 14% + 지방소득세 1.4%).
   - `monthlyAmount * depositCount + floor(monthlyAmount * annualRatePercent * n * (n + 1) / 2400.0 * (1 - taxRate) + 1e-6)`.
6. **위젯 적금 선택 폴백 규칙**:
   - 위젯 상태(`SAVINGS_ID_KEY`)에 지정된 적금이 없거나 삭제된 경우 목록의 첫 번째 적금을 표시합니다. 이 폴백 규칙은 `SavingsAppWidget.kt`와 `SavingsWidgetConfigActivity.kt` 양쪽에서 동일하게 유지해야 합니다.
7. **데이터 변경 시 위젯 동기화**:
   - `SavingsRepository`에 데이터를 저장하거나 삭제한 뒤에는 반드시 `WidgetUpdater.refresh(context)`를 호출해야 합니다.

## 4. 빌드·테스트·검증 명령

`android/` 디렉터리에서 실행합니다. 로컬 환경에서는 `ANDROID_HOME` 환경변수 또는 `android/local.properties`(`sdk.dir=...`)가 필요합니다.

```bash
cd android

# 단위 테스트 (3개 클래스, 20개 테스트)
./gradlew testDebugUnitTest

# 디버그 APK 빌드
./gradlew assembleDebug

# Lint 검사
./gradlew lintDebug

# CI와 동일한 검증 명령
./gradlew --stacktrace testDebugUnitTest assembleDebug

# 에뮬레이터/기기에서 위젯 스냅샷 PNG 생성
./scripts/widget-snapshots.sh [출력_폴더]
```

## 5. 알려진 주의사항 및 함정

- **`./gradlew tasks` 실패 이슈**: AGP `9.5.1` 환경에서 `testOptions.unitTests.isIncludeAndroidResources`가 기본값(`false`)일 때 `:app:generateDebugComposePreviewRunfiles` 생성 단계에서 `./gradlew tasks`가 실패합니다. 태스크 목록 조회 대신 `testDebugUnitTest`, `assembleDebug`, `lintDebug` 등 필요한 태스크를 직접 지정해 실행하세요.
- **스냅샷 테스트 실행 방식**: `connectedAndroidTest`는 완료 시 앱을 제거해 내부 저장소의 `files/snapshots`도 함께 삭제됩니다. 스냅샷 PNG가 필요할 때는 반드시 `./scripts/widget-snapshots.sh`(`am instrument` + `adb exec-out run-as`)를 사용하세요.
- **DatePicker 타임존**: `Components.kt`의 Material 3 `DatePicker`는 UTC 자정 기준 epoch millis를 사용합니다. `LocalDate` 변환 시 반드시 `ZoneOffset.UTC`를 유지하세요.
- **위젯 정적 미리보기(`widget_preview.xml`)**: RemoteViews 제약(지원되는 XML 뷰만 사용 가능)을 지켜야 하며, `res/values/colors.xml` 및 `res/values-night/colors.xml`의 미리보기 색상은 `Theme.kt` 팔레트와 조화를 유지해야 합니다.
- **Glance 텍스트 크기 조절**: Glance `Text`는 auto-size를 지원하지 않으므로 금액 문자열 출력 시 `fittedFontSize()`를 사용하세요.
- **JSON 스키마 하위 호환성**: `SavingsJson`은 DataStore에 JSON 문자열로 영속화되므로, `Savings`에 새 필드를 추가할 때는 기본값을 제공해 기존 저장 데이터가 깨지지 않도록 해야 합니다.
- **릴리스 R8 설정**: 현재 `build.gradle.kts`에서 `isMinifyEnabled = false`입니다. 향후 R8을 활성화할 경우 `proguard-rules.pro`에 `kotlinx.serialization` 유지 규칙을 추가해야 합니다.

## 6. 코드·테스트·커밋 컨벤션

- **언어**: UI 문구, 주석/KDoc, 커밋 메시지는 간결한 한국어로 작성합니다.
- **스타일 및 의존성**: `kotlin.code.style=official`을 따르며, 라이브러리·플러그인 버전은 `android/gradle/libs.versions.toml`에서 중앙 관리합니다.
- **단순성 유지**: 불필요한 레이어나 추상화, 과도한 서드파티 의존성을 추가하지 않습니다.
- **테스트 동기화**:
  - `model/` 로직·포맷 변경 시 `FormatTest.kt`와 `SavingsCalculatorTest.kt`를 함께 갱신합니다.
  - 위젯 레이아웃·표시 문구 변경 시 `SavingsWidgetContentTest.kt`와 필요 시 `WidgetSnapshotTest.kt`를 함께 갱신합니다.
