# AGENTS.md

`android/`는 Kotlin 앱과 Glance 홈 화면 위젯, `ios/`는 SwiftUI 앱과 WidgetKit 확장입니다. 각 플랫폼의 빌드 명령은 해당 디렉터리에서 실행합니다. 두 플랫폼은 `shared/test-vectors/savings-parity.json`의 입력과 기대값을 공유합니다.

## Android 파일 맵

소스 루트는 `android/app/src/main/java/com/hvboq/savingswidget/`입니다.

| 경로 | 책임 |
| --- | --- |
| `model/Savings.kt`, `model/SavingsCalculator.kt`, `model/Format.kt` | `Savings`, ISO 날짜 직렬화, JSON, 납입 일정·상태·세후 만기 금액 계산, 금액·진행률·날짜 표시. 순수 JVM 로직으로 유지합니다. |
| `data/SavingsRepository.kt` | 앱과 위젯이 공유하는 Preferences DataStore(`savings`)에 `savings_json`을 저장합니다. |
| `MainActivity.kt`, `ui/SavingsApp.kt`, `ui/SavingsViewModel.kt`, `ui/SavingsDeepLink.kt` | 목록·편집 화면 전환, `singleTop` 딥링크 파싱·소비(`FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` 무시), `LifecycleResumeEffect` 날짜 갱신, 저장소 구독, 저장·삭제 후 위젯 갱신, 위젯 고정 요청을 담당합니다. |
| `ui/SavingsPortfolio.kt`, `ui/SavingsListScreen.kt` | 포트폴리오 요약, 전체·진행중·만기 필터, 4종 정렬 알약(`기본순`·`만기 임박순`·`금액순`·`진행률순`), 스와이프 삭제 확인 다이얼로그, 적금 카드와 빈 목록을 표시합니다. |
| `ui/SavingsEditScreen.kt`, `ui/SavingsInsights.kt`, `ui/Components.kt`, `ui/WidgetPreview.kt` | 적금 편집, 기간·금액 제안, 13자리 금액·소수 3자리 이율 입력, 날짜 선택, 목표 마일스톤(25%·50%·75%·만기)·다가오는 3회 납입 인사이트 및 3단 실시간 미리보기(`한 줄`·`소형`·`와이드`)를 담당합니다. |
| `ui/Theme.kt`, `ui/CupertinoComponents.kt` | Cupertino 라이트·다크 색상과 타이포그래피, 그룹 카드·구분선·세그먼트 컨트롤·삭제 확인 다이얼로그를 정의합니다. |
| `widget/SavingsAppWidget.kt`, `widget/SavingsPortfolioAppWidget.kt`, `widget/WidgetColors.kt` | `SizeMode.Exact` 기반 단일 적금 위젯과 적금 모아보기 포트폴리오 위젯(각각 `Row`·`Wide`·`Small`), `fontScale` 대응 글꼴 크기 조정(`fittedFontSize`·`widgetSp`), 딥링크 인텐트 및 위젯 팔레트를 정의합니다. |
| `widget/SavingsWidgetConfigActivity.kt` | 단일 위젯 추가 및 재설정 시 표시할 적금을 선택합니다. |
| `widget/SavingsWidgetReceiver.kt`, `widget/SavingsPortfolioWidgetReceiver.kt`, `widget/WidgetUpdater.kt` | 2종 위젯 리시버와 `TIME_SET`·`TIMEZONE_CHANGED`·`DATE_CHANGED`·`MY_PACKAGE_REPLACED` 브로드캐스트 갱신, 위젯 존재 시 `MidnightRefreshWorker`로 다음 날 00:01 갱신 예약 및 마지막 위젯 제거 시 취소를 담당합니다. |

## iOS 파일 맵

| 경로 | 책임 |
| --- | --- |
| `ios/project.yml` | iOS 17 이상용 `SavingsWidget` 앱, 앱에 포함되는 `SavingsWidgetExtension`, `SavingsWidgetTests` 타깃과 `SavingsWidget` 스킴을 정의합니다. URL 스킴과 App Group도 여기에서 설정합니다. |
| `ios/Shared/CalendarDate.swift`, `Savings.swift` | 현지 달력 날짜와 ISO 날짜 직렬화, Codable 모델 및 `SavingsJson`을 정의합니다. |
| `ios/Shared/SavingsCalculator.swift`, `Format.swift` | Android와 동등한 일정·금액·상태 계산과 한국어 표시 형식을 구현합니다. |
| `ios/Shared/SavingsStore.swift` | 앱에서 `items`를 관찰하고 위젯·인텐트에서는 정적 `loadAll()`로 현재 목록을 한 번 읽습니다. |
| `ios/Shared/CupertinoPalette.swift`, `SavingsWidgetSupport.swift` | 팔레트, `SavingsDeepLink` 파싱, 적금 선택 폴백, 위젯 URL, 자정 갱신 시각, `WidgetSavingsRecord`, `WidgetPortfolioSnapshot`을 제공합니다. |
| `ios/App/SavingsWidgetApp.swift`, `SavingsListView.swift`, `SavingsSummaryCard.swift` | 앱 진입점, 목록·필터·4종 정렬·스와이프 삭제·딥링크 처리, 포트폴리오 요약 카드, `SavingsScheduleInsight`(목표 마일스톤·다가오는 납입) 모델을 제공합니다. |
| `ios/App/SavingsEditView.swift`, `GroupedAmountField.swift`, `CupertinoWidgetPreviewCard.swift` | 편집 폼, 자릿수 구분 금액·소수 3자리 이율 입력, 목표 마일스톤(25%·50%·75%·만기)·다가오는 3회 납입 일정 및 Small·Medium·Large 3단 실시간 미리보기입니다. |
| `ios/Widget/SavingsWidgetBundle.swift`, `SavingsSingleWidget.swift`, `SavingsPortfolioWidget.swift` | 단일 적금 6개 패밀리와 포트폴리오 3개 패밀리를 등록하고 렌더링합니다. |
| `ios/Widget/SavingsWidgetComponents.swift`, `SavingsWidgetIntents.swift` | 공용 위젯 뷰와 샘플, 현재·다음 날 00:01 타임라인 항목, 적금 선택 인텐트(`SelectSavingsIntent`)와 엔티티 조회를 제공합니다. |
| `ios/Tests/` | `AmountInputTests`, `CrossPlatformParityTests`, `FormatTests`, `SavingsAppFeaturesTests`, `SavingsCalculatorTests`, `SavingsStoreTests`, `SavingsWidgetExtensionTests` 총 7개 파일로 계산·표시·저장소·입력·앱 기능(정렬·딥링크·마일스톤·미리보기)·위젯 지원 로직·공용 벡터를 XCTest로 검증합니다. |

## 핵심 도메인 규칙

1. **월 납입일**은 첫 납입일부터 `startDate.plusMonths(k)`로 매번 계산합니다. 해당 일이 없는 달은 말일로 맞추고 만기일 당일부터 제외합니다. `MAX_DEPOSITS`는 1,200회입니다. Android의 `LocalDate`와 iOS의 `CalendarDate`는 날짜 단위로 같은 결과를 내야 합니다.
2. **예상 원금**은 `currentAmount + monthlyAmount × 추가 납입 횟수`입니다. 추가 횟수에는 `currentAmountDate < 납입일 ≤ today`인 날짜만 포함합니다. 편집을 열 때 오늘의 예상 원금을 채우고 저장 시 현재 금액의 기준일을 기록합니다.
3. **만기 표시**는 만기일부터 `displayAmount = finalAmount`, `progress = 1`입니다. 그 전에는 예상 원금을 표시하고 진행률을 0~1로 제한합니다. `Format.percent`는 `floor(progress × 100 + 1e-9)`를 사용합니다.
4. **예상 만기 금액**은 납입 횟수 `n`에 대해 `월 납입액 × n + floor(월 납입액 × 연 이율(%) × n × (n + 1) / 2400 × (1 - 세율) + 1e-6)`입니다. 기본 이자 세율은 0.154입니다.
5. **영속 데이터**는 양쪽 모두 `savings_json`에 JSON 배열로 보관합니다. iOS 앱·확장의 App Group은 `group.com.hvboq.savingswidget`입니다. `SavingsStore`는 수정·삭제 전에 최신 데이터를 다시 읽고 저장 성공 후 `WidgetCenter.shared.reloadAllTimelines()`를 호출합니다. Android는 저장·삭제 후 `WidgetUpdater.refresh(context)`로 단일·포트폴리오 2종 위젯을 모두 갱신하고 자정 갱신 일정을 동기화합니다. 스키마를 확장할 때 기존 JSON에 필드가 빠진 경우의 기본값과 디코딩을 양쪽에서 확인합니다.
6. **위젯 적금 선택**은 단일 위젯에서 지정한 ID가 없거나 삭제되었으면 저장 순서의 첫 적금, 목록이 비었으면 빈 상태입니다. Android 단일 위젯·설정 화면 및 iOS의 `SavingsWidgetSupport.resolveSavings`에 같은 규칙을 적용합니다. 포트폴리오 위젯은 전체 적금을 집계하고 보유 금액순 상위 항목을 표시합니다.
7. **양 플랫폼 딥링크**는 `savingswidget://add`(등록 화면), `savingswidget://savings/<id>`(기존 적금 편집 화면, ID는 URL 경로 한 세그먼트로 퍼센트 인코딩), `savingswidget://portfolio`(목록/포트폴리오 복귀) 규격을 공유합니다. Android는 `MainActivity`의 `singleTop`과 `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` 무시로 최근 앱 재실행 시 오래된 딥링크 재소비를 차단하며, 단일·포트폴리오 위젯 탭에 `widgetDeepLinkIntent`를 사용합니다. iOS는 단일 위젯과 포트폴리오 Medium·Large 각 행이 `SavingsWidgetSupport.widgetURL(for:)`, 포트폴리오 요약 영역이 `SavingsWidgetSupport.portfolioURL`을 사용합니다. 양쪽 모두 유효하지 않은 URL과 없는 ID는 무시하며, iOS `SavingsListView`의 `onOpenURL`에서는 무시 시 열려 있는 편집 시트와 삭제 확인 알림을 보존합니다.
8. **패리티**를 변경할 때는 Kotlin과 Swift의 계산·표시 구현, 공용 골든 벡터, 두 플랫폼의 패리티 테스트를 함께 확인합니다. 벡터의 네 그룹은 `depositDates`, `status`, `estimateFinalAmount`, `format`이며, `shared/**` 변경은 양쪽 CI의 경로 필터에 포함합니다.

## 빌드와 검증

저장소 루트에서 각 블록을 실행합니다. Android SDK 경로는 `ANDROID_HOME` 또는 로컬 `android/local.properties`의 `sdk.dir`로 지정합니다.

```sh
cd android
./gradlew --rerun-tasks testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin lintDebug
```

Android CI의 기본 빌드 명령은 `./gradlew --stacktrace testDebugUnitTest assembleDebug`입니다. 별도 API 35 에뮬레이터 작업이 계측 테스트를 실행합니다.

```sh
cd ios
xcodegen generate
destination='platform=iOS Simulator,name=iPhone 16 Pro,OS=18.3.1'
xcodebuild build -project SavingsWidget.xcodeproj -scheme SavingsWidget -destination "$destination" CODE_SIGNING_ALLOWED=NO
xcodebuild test -project SavingsWidget.xcodeproj -scheme SavingsWidget -destination "$destination" CODE_SIGNING_ALLOWED=NO
```

위 목적지는 로컬 예시입니다. 로컬 검증에 사용한 XcodeGen은 2.49.0입니다. iOS CI는 버전을 고정하지 않고 Homebrew XcodeGen을 사용하며 설치된 iPhone 시뮬레이터의 UDID를 골라 같은 스킴을 테스트합니다.

| 테스트 묶음 | 클래스별 테스트 수 | 합계 |
| --- | --- | --- |
| Android JVM | `CrossPlatformParityTest` 4, `FormatTest` 5, `SavingsCalculatorTest` 10, `SavingsUiTest` 18, `SavingsWidgetContentTest` 23 | 5개 클래스, 60개 |
| Android 계측 | `AppDeviceVerificationTest` 3 (딥링크·리시버 등록, DataStore·위젯 갱신 통합, 오프스크린 실기기 12장 렌더링), `WidgetSnapshotTest` 2 (단일·포트폴리오 10개 상태 × 라이트·다크 20장 스냅샷 + 딥링크 인텐트) | 2개 클래스, 5개 |
| iOS XCTest | `AmountInputTests` 2, `CrossPlatformParityTests` 4, `FormatTests` 6, `SavingsAppFeaturesTests` 8, `SavingsCalculatorTests` 15, `SavingsStoreTests` 5, `SavingsWidgetExtensionTests` 16 | 7개 클래스, 56개 |

## 작업 시 주의사항

- **XcodeGen** — `ios/project.yml`을 수정한 뒤 다시 생성합니다. `ios/SavingsWidget.xcodeproj/`, 앱·확장의 생성된 Info.plist와 entitlements, DerivedData는 Git 추적 대상에서 제외합니다.
- **시뮬레이터** — 로컬과 CI 모두 `CODE_SIGNING_ALLOWED=NO`로 테스트할 수 있습니다. 동일 시뮬레이터 또는 동일 DerivedData로 여러 `xcodebuild test`를 동시에 실행하면 설치나 빌드 데이터가 경합하므로 순차 실행합니다.
- **날짜 선택** — Android Material 3 DatePicker는 UTC 자정 기준이므로 `ZoneOffset.UTC`로 변환합니다. iOS는 `CalendarDate.pickerDate`의 UTC 정오와 DatePicker의 GMT 설정을 짝으로 유지합니다. 앱에서 오늘을 구할 때는 현지 시간대를 사용합니다.
- **Gradle** — AGP 9.5.1에서 단위 테스트의 Android 리소스 포함 기본값으로 `./gradlew tasks`가 Compose preview runfiles 생성 중 실패할 수 있습니다. 필요한 태스크를 직접 지정합니다.
- **스냅샷** — 전용 에뮬레이터·기기에서 `android/`의 `./scripts/widget-snapshots.sh build/widget-snapshots`를 실행합니다. 스크립트는 `WidgetSnapshotTest`를 직접 실행하고 `files/snapshots/`의 PNG 20장을 꺼냅니다(`AppDeviceVerificationTest`의 앱 스냅샷은 `files/app-snapshots/`에 분리 저장). `connectedAndroidTest`는 완료 후 앱과 내부 스냅샷을 지웁니다.
- **Glance** — 금액에는 `fittedFontSize()`, 일반 텍스트에는 `widgetSp()`를 사용해 시스템 `fontScale` 확대를 방어합니다. 정적 미리보기(`res/layout/widget_preview.xml`, `res/layout/widget_portfolio_preview.xml`)는 RemoteViews 지원 뷰로 구성하고 주·야간 리소스와 위젯 팔레트를 함께 확인합니다.
- **릴리스** — 현재 Android의 `isMinifyEnabled`는 `false`입니다. R8을 켤 때는 직렬화 모델 보존과 JSON 왕복을 릴리스 빌드에서 검증합니다.

## 변경 컨벤션

UI 문구·주석·커밋 메시지는 간결한 한국어로 작성합니다. Kotlin은 공식 스타일을 따르고 Android 의존성 버전은 `android/gradle/libs.versions.toml`에서 관리합니다. 계산·포맷 변경에는 해당 모델 테스트와 패리티 테스트를, 위젯 표시 변경에는 해당 플랫폼의 위젯 테스트와 필요한 스냅샷을 함께 검토합니다.
