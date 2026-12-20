# AGENTS.md

`android/`는 Kotlin 앱과 Glance 홈 화면 위젯, `ios/`는 SwiftUI 앱과 WidgetKit 확장입니다. 각 플랫폼의 빌드 명령은 해당 디렉터리에서 실행합니다. 두 플랫폼은 `shared/test-vectors/savings-parity.json`의 입력과 기대값을 공유합니다.

## Android 파일 맵

소스 루트는 `android/app/src/main/java/com/hvboq/savingswidget/`입니다.

| 경로 | 책임 |
| --- | --- |
| `model/Savings.kt`, `model/SavingsCalculator.kt`, `model/Format.kt` | `Savings`, 5종 유형(`SavingsType`), 자유적금 방식(`FreeDepositMode`), 과세안(`TaxType`), ISO 날짜 직렬화, JSON, 납입 일정·상태·적금/정기예금 세후 만기 금액 계산, 금액·진행률·날짜·남은 기간(`remainingPeriod`) 표시. 순수 JVM 로직으로 유지합니다. |
| `data/SavingsRepository.kt` | 앱과 위젯이 공유하는 Preferences DataStore(`savings`)에 `savings_json`을 저장합니다. |
| `MainActivity.kt`, `ui/SavingsApp.kt`, `ui/SavingsViewModel.kt`, `ui/SavingsDeepLink.kt` | 목록·편집 화면 전환, `singleTop` 딥링크 파싱·소비(`FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` 무시), `LifecycleResumeEffect` 날짜 갱신, 저장소 구독, 저장·삭제 후 위젯 갱신, 위젯 고정 요청을 담당합니다. |
| `ui/SavingsPortfolio.kt`, `ui/SavingsListScreen.kt` | 포트폴리오 요약, 전체·진행중·만기 필터, 4종 정렬 메뉴(`기본순`·`만기 임박순`·`금액순`·`진행률순`), 2종 위젯 추가 메뉴(`단일 적금 위젯`·`적금 모아보기 위젯`), 스와이프 삭제 확인 다이얼로그, 적금 카드와 빈 목록을 표시합니다. |
| `ui/SavingsEditScreen.kt`, `ui/SavingsInsights.kt`, `ui/Components.kt`, `ui/WidgetPreview.kt` | 6종 빠른 프리셋(`SavingsPreset`, 스킵 가능), 5종 유형 선택, 자유적금 방식·주택청약 만기 토글·청년 정부기여금·4종 과세안(일반·세금우대·비과세·스킵), 기간·금액 제안, 수평 인셋 그룹 입력(13자리 금액·소수 3자리 이율), 날짜 선택, 목표 마일스톤(25%·50%·75%·만기/목표)·다가오는 3회 납입 인사이트 및 3단 실시간 미리보기(`한 줄`·`소형`·`와이드`)를 담당합니다. |
| `ui/Theme.kt`, `ui/CupertinoComponents.kt` | Cupertino 라이트·다크 색상과 타이포그래피, 그룹 카드·구분선·세그먼트 컨트롤·삭제 확인 다이얼로그를 정의합니다. |
| `widget/SavingsAppWidget.kt`, `widget/SavingsPortfolioAppWidget.kt`, `widget/WidgetColors.kt` | `SizeMode.Exact` 기반 단일 적금 위젯과 적금 모아보기 포트폴리오 위젯(각각 `Row`·`Wide`·`Small`), `fontScale` 대응 글꼴 크기 조정(`fittedFontSize`·`widgetSp`), 딥링크 인텐트 및 위젯 팔레트를 정의합니다. |
| `widget/SavingsWidgetConfigActivity.kt` | 단일 위젯 추가 및 재설정 시 표시할 적금을 선택합니다. |
| `widget/SavingsWidgetReceiver.kt`, `widget/SavingsPortfolioWidgetReceiver.kt`, `widget/WidgetUpdater.kt` | 2종 위젯 리시버와 `TIME_SET`·`TIMEZONE_CHANGED`·`DATE_CHANGED`·`MY_PACKAGE_REPLACED` 브로드캐스트 갱신, 위젯 존재 시 `MidnightRefreshWorker`로 다음 날 00:01 갱신 예약 및 마지막 위젯 제거 시 취소를 담당합니다. |

## iOS 파일 맵

| 경로 | 책임 |
| --- | --- |
| `ios/project.yml` | iOS 17 이상용 `SavingsWidget` 앱(Swift 6, 수출 규정·카테고리 Info.plist 키), `SavingsWidgetExtension`, `SavingsWidgetTests` 타깃과 `SavingsWidget` 스킴을 정의합니다. URL 스킴과 App Group도 여기에서 설정합니다. |
| `ios/App/PrivacyInfo.xcprivacy`, `ios/Widget/PrivacyInfo.xcprivacy` | 앱·위젯 확장 각각의 Apple Privacy Manifest입니다(`NSPrivacyTracking=false`, UserDefaults 사유 `1C8F.1`·`CA92.1`). |
| `ios/Shared/CalendarDate.swift`, `Savings.swift` | 현지 달력 날짜(`plusDays` 포함)와 ISO 날짜 직렬화, 5종 유형(`SavingsType`)·자유적금 방식(`FreeDepositMode`)·과세안(`TaxType`) Codable 모델(기본값 생략 9키 인코딩 유지) 및 `SavingsJson`을 정의합니다. |
| `ios/Shared/SavingsCalculator.swift`, `Format.swift` | Android와 동등한 5종 유형별 일정·금액·상태·적금/정기예금 만기 금액 계산과 한국어 표시 형식(`remainingPeriod` 포함)을 구현합니다. |
| `ios/Shared/SavingsStore.swift` | `@MainActor @Observable` 저장소로 앱에서 `items`를 관찰하고 위젯·인텐트에서는 `nonisolated static func loadAll()`로 현재 목록을 한 번 읽습니다. |
| `ios/Shared/CupertinoPalette.swift`, `SavingsWidgetSupport.swift` | 팔레트, `SavingsDeepLink` 파싱, 적금 선택 폴백, 위젯 URL, 자정 갱신 시각, `WidgetSavingsRecord`, `WidgetPortfolioSnapshot`을 제공합니다. |
| `ios/App/SavingsWidgetApp.swift`, `SavingsListView.swift`, `SavingsSummaryCard.swift` | 앱 진입점, 목록·필터·4종 정렬·스와이프 삭제·딥링크 처리, 포트폴리오 요약 카드, `SavingsScheduleInsight`(목표 마일스톤·다가오는 납입) 모델을 제공합니다. |
| `ios/App/SavingsEditView.swift`, `GroupedAmountField.swift`, `CupertinoWidgetPreviewCard.swift` | 6종 빠른 프리셋(`SavingsPreset`, 스킵 가능), 5종 유형 선택, 자유적금 방식·주택청약 만기 토글·청년 정부기여금·4종 과세안(스킵 가능) 편집 폼, 자릿수 구분 금액·소수 3자리 이율 입력, 목표 마일스톤(25%·50%·75%·만기/목표)·다가오는 3회 납입 일정 및 Small·Medium·Large 3단 실시간 미리보기입니다. |
| `ios/Widget/SavingsWidgetBundle.swift`, `SavingsSingleWidget.swift`, `SavingsPortfolioWidget.swift` | 단일 적금 6개 패밀리와 포트폴리오 3개 패밀리를 등록하고 렌더링합니다. |
| `ios/Widget/SavingsWidgetComponents.swift`, `SavingsWidgetIntents.swift` | 공용 위젯 뷰와 샘플, 현재·다음 날 00:01 타임라인 항목, 적금 선택 인텐트(`SelectSavingsIntent`)와 엔티티 조회를 제공합니다. |
| `ios/Tests/` | `AmountInputTests`, `CrossPlatformParityTests`, `FormatTests`, `SavingsAppFeaturesTests`, `SavingsCalculatorTests`, `SavingsStoreTests`, `SavingsWidgetExtensionTests` 총 7개 파일로 계산·표시·저장소·입력·앱 기능(정렬·딥링크·마일스톤·미리보기)·위젯 지원 로직·공용 벡터를 XCTest로 검증합니다. |

## 핵심 도메인 규칙

1. **5종 예·적금 유형과 월 납입일** — `SavingsType`(정기적금 `regular`, 자유적금 `free`, 정기예금 `deposit`, 주택청약 `housing`, 청년·정책적금 `youth`)을 지원합니다. 월 납입일은 첫 납입일부터 `startDate.plusMonths(k)`로 매번 계산하며 해당 일이 없는 달은 말일로 맞추고 만기일 당일부터 제외합니다(`MAX_DEPOSITS = 1,200`). 무기한 주택청약(`hasMaturity = false`)은 `openEndedDepositDates`로 만기 없이 회차를 누적하며 포트폴리오 가까운 만기 집계에서 제외합니다. Android의 `LocalDate`와 iOS의 `CalendarDate`는 날짜 단위로 같은 결과를 내야 합니다.
2. **예상 원금과 자동 납입** — 자동 월 납입 유형(`usesAutoMonthlyAccrual`: 정기적금, 청년·정책적금, 주택청약, `정기적금 방식` 자유적금)은 `currentAmount + monthlyAmount × 추가 납입 횟수`(`currentAmountDate < 납입일 ≤ today`)를 계산합니다. 정기예금과 `직접 입력` 자유적금은 월 자동 증가 없이 `currentAmount`를 유지합니다. 편집을 열 때 오늘의 예상 원금을 채우고 저장 시 현재 금액의 기준일을 기록합니다.
3. **진행률·만기 표시·남은 기간** — 정기예금은 경과 일수 대비 진행률을 쓰고, 위젯·미리보기·목록에서 `Format.remainingPeriod(today, maturityDate)` 기반 남은 기간(`"1년 6개월"`, `"1개월 6일 남음"`, 만기일 당일 `"오늘 만기"`, 다음 날부터 `"만기 완료"`, 공용 `remainingPeriodLabel`)을 강조 표시합니다. 만기일부터 `displayAmount = finalAmount`(정기적금 외 유형은 `finalAmount > 0`일 때), `progress = 1`이며 `Format.percent`는 `floor(progress × 100 + 1e-9)`를 사용합니다.
4. **과세안과 예상 만기 금액** — `TaxType`(일반 `0.154`, 세금우대 `0.095`, 비과세 `0.0`, 스킵 `isSkipped=true`)을 지원합니다. 적립식은 `월 납입액 × n + 월 정부기여금 × n + floor(월 납입액 × 연 이율(%) × n × (n + 1) / 2400 × (1 - 세율) + 1e-6)`을, 거치식 정기예금(`estimateDepositFinalAmount`)은 정개월 만기 시 월할(`/ 1200`), 비정기 일수 시 일할(`/ 36500`) 단리 세후 공식을 사용합니다. 비유한·음수 이율과 `NaN`/`Infinity` 세율은 원금(+기여금)으로 폴백하고 세율은 `0..1`로 제한하며, 덧셈·곱셈과 이자 합산은 포화 산술(`saturatingAdd`·`saturatingMultiply`)로 오버플로를 방어합니다. 청년·정책적금의 예상 세후 이자는 만기 금액에서 만기 예상 원금과 총 정부기여금을 뺀 금액입니다(최소 0원).
5. **영속 데이터와 JSON 하위 호환** — 양쪽 모두 `savings_json`에 JSON 배열로 보관합니다. 기본값(`type=regular`, `freeDepositMode=direct`, `taxType=standard`, `hasMaturity=true`, `monthlyBenefit=0`)은 인코딩 시 생략해 기존 9키 포맷을 유지하고, 필드가 빠진 기존 JSON을 디코딩하면 기본값으로 복원합니다. ID가 없거나 `null`인 구버전 항목은 저장 순서와 기존 ID를 기준으로 같은 UUID를 복원해 첫 수정·삭제에 사용합니다. 알 수 없는 유형·납입 방식·과세안 값은 기본값으로 읽고(Android `coerceInputValues`, iOS `try?` 폴백), 읽을 수 없는 저장값(`SavingsJson.decodeOrNull`/`decodeOrNil`이 null)은 덮어쓰기 전에 백업하며(Android `savings_json_unreadable_backup` 키 1 MiB UTF-8 절단 상한, iOS `savings_json_unreadable_backup.json` 파일) 삭제 요청으로는 덮어쓰지 않습니다. 구조 검증(`MAX_SAVINGS_ITEMS = 1,000`, 최대 UTF-8 1 MiB, 중첩 깊이 16, 항목 내 중복 키 거부, 고립 서로게이트 거부 및 RFC 8259 JSON 공백 패리티)과 음수 금액(`currentAmount`·`monthlyAmount`·`finalAmount`·`monthlyBenefit`)·음수 `interestRate` JSON·저장소 거부, 제어·방향(bidi) 문자 제거 및 Unicode 공백(`U+3000`·`U+00A0` 등) 정제(`sanitizeDisplayText`·`isValidSavingsId`)를 양쪽 모두 적용합니다. iOS 앱·확장의 App Group은 `group.com.hvboq.savingswidget`이며, `SavingsStore`는 App Group 보호 파일(`isExcludedFromBackup`, `completeFileProtectionUntilFirstUserAuthentication`, 디렉터리 `0o700`/파일 `0o600`, `NSFileCoordinator`, POSIX `O_NOFOLLOW`, `savings_json_unreadable_backup.json` 백업, 잠금 해제 전 BFU 보존)을 우선 사용하고 미서명 환경에서는 `UserDefaults`로 폴백하며 구버전 `UserDefaults` 데이터를 안전하게 마이그레이션합니다. `SavingsStore`는 수정·삭제 전에 최신 데이터를 다시 읽고 저장 성공 후 `WidgetCenter.shared.reloadAllTimelines()`를 호출합니다. Android는 저장·삭제 후 `WidgetUpdater.refresh(context)`로 단일·포트폴리오 2종 위젯을 모두 갱신하고 자정 갱신 일정을 동기화합니다.
6. **위젯 적금 선택**은 단일 위젯에서 지정한 ID가 없거나 삭제되었으면 저장 순서의 첫 적금, 목록이 비었으면 빈 상태입니다. Android 단일 위젯·설정 화면 및 iOS의 `SavingsWidgetSupport.resolveSavings`에 같은 규칙을 적용하며, 표시 이름은 제어·방향 문자를 제거하고 최대 60자로 제한합니다. 목표 금액 미설정(`finalAmount <= 0`) 시 iOS Medium·미리보기는 `"예상 이자 0원"`을 숨기고 Large·미리보기는 `"미설정"`을 표시합니다. 포트폴리오 위젯은 전체 적금을 집계하고 보유 금액순 상위 항목을 표시하며, 무기한 청약만 남아 만기 예정일이 없을 때는 `"진행 중"` 배지를 표시합니다.
7. **양 플랫폼 딥링크**는 `savingswidget://add`(등록 화면), `savingswidget://savings/<id>`(기존 적금 편집 화면, ID는 URL 경로 한 세그먼트로 퍼센트 인코딩), `savingswidget://portfolio`(목록/포트폴리오 복귀) 규격을 공유합니다. Android는 `MainActivity`의 `singleTop`, `Intent.ACTION_VIEW` 확인, `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` 무시로 최근 앱 재실행 시 오래된 딥링크 재소비를 차단하며, 단일·포트폴리오 위젯 탭에 `widgetDeepLinkIntent`를 사용합니다. iOS는 단일 위젯과 포트폴리오 Medium·Large 각 행이 `SavingsWidgetSupport.widgetURL(for:)`, 포트폴리오 요약 영역이 `SavingsWidgetSupport.portfolioURL`을 사용합니다. 양쪽 모두 쿼리(`?`)·프래그먼트(`#`)·제어/방향 문자·고립 서로게이트·과도한 길이(URI 512 / ID 128 바이트)와 없는 ID를 무시하며(`SavingsDeepLink`의 `scheme://host+path` 정확 일치 및 iOS 엄격 UTF-8 퍼센트 디코딩 포함), iOS `SavingsListView`의 `onOpenURL`에서는 무시 시 열려 있는 편집 시트와 삭제 확인 알림을 보존합니다.
8. **패리티**를 변경할 때는 Kotlin과 Swift의 계산·표시 구현, 공용 골든 벡터, 두 플랫폼의 패리티 테스트를 함께 확인합니다. 벡터의 다섯 그룹은 `depositDates`, `status`, `estimateFinalAmount`, `estimateDepositFinalAmount`, `format`(`remainingPeriod` 포함)이며, `shared/**` 변경은 양쪽 CI의 경로 필터에 포함합니다.

## 빌드와 검증

저장소 루트에서 각 블록을 실행합니다. Android SDK 경로는 `ANDROID_HOME` 또는 로컬 `android/local.properties`의 `sdk.dir`로 지정합니다.

```sh
cd android
./gradlew --rerun-tasks testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin lintDebug
```

Android CI의 기본 빌드 명령은 `./gradlew --stacktrace testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin lintDebug`입니다. 별도 API 35 에뮬레이터 작업이 계측 테스트를 실행합니다.

```sh
cd ios
xcodegen generate
destination='platform=iOS Simulator,name=iPhone 16 Pro,OS=18.3.1'
xcodebuild build -project SavingsWidget.xcodeproj -scheme SavingsWidget -destination "$destination" CODE_SIGNING_ALLOWED=NO
xcodebuild test -project SavingsWidget.xcodeproj -scheme SavingsWidget -destination "$destination" CODE_SIGNING_ALLOWED=NO
```

위 목적지는 로컬 예시입니다. 로컬 검증에 사용한 XcodeGen은 2.49.0입니다. iOS CI는 `ios/scripts/install-ci-xcodegen.sh`로 SHA-256 검증된 XcodeGen 2.49.0을 설치하고 설치된 iPhone 시뮬레이터의 UDID를 골라 같은 스킴을 테스트합니다.

| 테스트 묶음 | 클래스별 테스트 수 | 합계 |
| --- | --- | --- |
| Android JVM | `CrossPlatformParityTest` 5, `FormatTest` 8, `SavingsCalculatorTest` 27, `SavingsUiTest` 35, `SavingsWidgetContentTest` 40 | 5개 클래스, 115개 |
| Android 계측 | `AppDeviceVerificationTest` 4 (딥링크·리시버·targetSdk 37·백업금지 검증, 전용 DataStore의 CRUD·손상 백업, 위젯 갱신, 오프스크린 실기기 12장 렌더링), `WidgetSnapshotTest` 2 (단일·포트폴리오 10개 상태 × 라이트·다크 20장 스냅샷 + 딥링크 인텐트) | 2개 클래스, 6개 |
| iOS XCTest | `AmountInputTests` 3, `CrossPlatformParityTests` 5, `FormatTests` 8, `SavingsAppFeaturesTests` 20, `SavingsCalculatorTests` 31, `SavingsStoreTests` 17, `SavingsWidgetExtensionTests` 25 | 7개 클래스, 109개 |

## 작업 시 주의사항

- **XcodeGen** — `ios/project.yml`을 수정한 뒤 다시 생성합니다. `ios/SavingsWidget.xcodeproj/`, 앱·확장의 생성된 Info.plist와 entitlements, DerivedData는 Git 추적 대상에서 제외합니다.
- **시뮬레이터** — 로컬과 CI 모두 `CODE_SIGNING_ALLOWED=NO`로 테스트할 수 있습니다. 동일 시뮬레이터 또는 동일 DerivedData로 여러 `xcodebuild test`를 동시에 실행하면 설치나 빌드 데이터가 경합하므로 순차 실행합니다.
- **날짜 선택** — Android Material 3 DatePicker는 UTC 자정 기준이므로 `ZoneOffset.UTC`로 변환합니다. iOS는 `CalendarDate.pickerDate`의 UTC 정오와 DatePicker의 GMT 설정을 짝으로 유지합니다. 앱에서 오늘을 구할 때는 현지 시간대를 사용합니다.
- **Gradle** — AGP 9.5.3에서 단위 테스트의 Android 리소스 포함 기본값으로 `./gradlew tasks`가 Compose preview runfiles 생성 중 실패할 수 있습니다. 필요한 태스크를 직접 지정합니다.
- **스냅샷** — 전용 에뮬레이터·기기에서 `android/`의 `./scripts/widget-snapshots.sh build/widget-snapshots`를 실행합니다. 스크립트는 `WidgetSnapshotTest`를 직접 실행하고 `files/snapshots/`의 PNG 20장을 꺼냅니다(`AppDeviceVerificationTest`의 앱 스냅샷은 `files/app-snapshots/`에 분리 저장). `connectedAndroidTest`는 완료 후 앱과 내부 스냅샷을 지웁니다.
- **Glance** — 금액에는 `fittedFontSize()`, 일반 텍스트에는 `widgetSp()`를 사용해 시스템 `fontScale` 확대를 방어합니다. 정적 미리보기(`res/layout/widget_preview.xml`, `res/layout/widget_portfolio_preview.xml`)는 RemoteViews 지원 뷰로 구성하고 주·야간 리소스와 위젯 팔레트를 함께 확인합니다.
- **릴리스·보안·스토어** — Android `targetSdk = 37`, R8 코드·리소스 축소(`isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-rules.pro` 보존 규칙 및 `Log.isLoggable/v/d/i` 제거, Fastlane `mapping.txt` 업로드 연동)를 활성화했습니다. Gradle Wrapper `9.9.4`(`distributionSha256Sum` 검증)와 `android/build.gradle.kts` 빌드 클래스패스 CVE 버전 제약을 적용했습니다. `android:allowBackup="false"`, `android:taskAffinity=""`, `data_extraction_rules.xml`·`backup_rules.xml`(5개 도메인 제외 및 `disableIfNoEncryptionCapabilities="true"`), `android:enableOnBackInvokedCallback="true"`, API 35+ 테마(`values-v35`·`values-night-v35`), DataStore `ReplaceFileCorruptionHandler`, JSON 고립 서로게이트 거부 패리티, 딥링크 길이(URI 512 / ID 128)·제어/방향 문자 거부, 위젯 설정 프로바이더 소유권 검증 및 검증된 `appWidgetId` 기반 GlanceId 조회(`SavingsWidgetConfigActivity`), 위젯 리시버 액션 허용 목록·Parcelable 위생 처리·`EXTRA_APPWIDGET_IDS`/`OLD_IDS` 128건 상한·교차 리시버 `onDeleted` 보호·`goAsync` 8초 타임아웃을 적용했습니다. `android/scripts/widget-snapshots.sh`는 경로 탈출·심볼릭 링크·파일명 허용 목록을 검증합니다. GitHub Actions 워크플로는 최소 권한(`contents: read`), `persist-credentials: false`, 40자 SHA 액션 고정, `retention-days`, `release.yml` Ruby `4.0`·입력/태그/`MATCH_GIT_URL` 검증 및 `umask 077` 시크릿 처리를 적용했으며, `codeql.yml`(`actions`·`ruby`·`swift` 정적 분석), `ci-hygiene.yml`(Fastlane Ruby·YAML·JSON·Gemfile 패리티·ShellCheck·SHA-256 검증 `actionlint`), 고도화된 `.github/dependabot.yml`(주간 스케줄·쿨다운·그룹 업데이트), `CONTRIBUTING.md`, 이슈·PR 템플릿(`.github/ISSUE_TEMPLATE/`, `.github/PULL_REQUEST_TEMPLATE.md`) 및 `SECURITY.md`(취약점 제보 정책)를 유지합니다. `android/Gemfile.lock`·`ios/Gemfile.lock`(Fastlane `2.243.0`, Bundler `4.1.0`)으로 Ruby 의존성을 고정하고 `Fastfile`/`Matchfile`에 입력 검증·`https://` 전용 강제·`ensure` 임시 키체인 정리를 적용했습니다. `android/app/build.gradle.kts`는 로컬 `android/keystore.properties`를 우선 사용하고 없을 경우 `ANDROID_KEYSTORE_*` 환경변수로 폴백하며 `-PversionCode`·`-PversionName`(형식 검증 포함)을 지원합니다. iOS는 `SWIFT_VERSION = 6.0`, `MARKETING_VERSION = 1.0.0`, App Group 보호 파일(`isExcludedFromBackup`, `completeFileProtectionUntilFirstUserAuthentication`, `0o700`/`0o600`, `NSFileCoordinator`, `O_NOFOLLOW`, BFU 보존, 미서명 환경 `UserDefaults` 폴백 및 구버전 마이그레이션), 양 타깃 `PrivacyInfo.xcprivacy`, `ITSAppUsesNonExemptEncryption = false`, `LSApplicationCategoryType = public.app-category.finance`를 적용했습니다. 스토어 제출 절차와 개인정보 처리방침은 `docs/STORE_SUBMISSION.md`와 `PRIVACY_POLICY.md`, Fastlane 메타데이터는 `android/fastlane/metadata/`, `ios/fastlane/metadata/`에서 관리합니다.

## 변경 컨벤션

UI 문구·주석·커밋 메시지는 간결한 한국어로 작성합니다. Kotlin은 공식 스타일을 따르고 Android 의존성 버전은 `android/gradle/libs.versions.toml`에서 관리합니다. 계산·포맷 변경에는 해당 모델 테스트와 패리티 테스트를, 위젯 표시 변경에는 해당 플랫폼의 위젯 테스트와 필요한 스냅샷을 함께 검토합니다.
