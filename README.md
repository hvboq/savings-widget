# 적금 위젯 (Savings Widget)

매월 납입하는 적금의 예상 원금, 목표 진행률, 다음 납입일과 만기 D-Day를 앱과 위젯에서 확인할 수 있습니다.

| 디렉터리 | 플랫폼 | 상태 |
| --- | --- | --- |
| `android/` | Android (Kotlin · Jetpack Compose · Glance) | 구현 완료 |
| `ios/` | iOS (Swift · SwiftUI · WidgetKit) | 구현 완료 |

## 앱에서 할 수 있는 일

- **포트폴리오 확인과 정렬·삭제** — 목록 상단의 요약 카드에서 전체 금액과 목표, 진행률, 예상 세후 이자, 가까운 일정을 확인합니다. 전체·진행중·만기 필터와 4종 정렬(`기본순`·`만기 임박순`·`금액순`·`진행률순`), 스와이프 삭제 및 확인 다이얼로그를 지원합니다. 두 앱 모두 시스템 라이트·다크 설정을 따르는 Cupertino 디자인을 사용합니다.
- **적금 등록·수정과 납입 인사이트** — 시작일·만기일을 지정하거나 6·12·24·36개월 기간을 선택합니다. 최대 13자리 금액과 소수 3자리 연 이율을 입력하면 일정대로 납입했을 때의 원금과 단리·세후(15.4%) 예상 만기 금액을 제안합니다. 하단에서 목표 마일스톤(25%·50%·75%·만기) 예정일과 다가오는 3회 납입 일정을 함께 확인합니다.
- **3단 실시간 위젯 미리보기** — 편집 중인 값으로 Android는 한 줄·소형·와이드, iOS는 Small·Medium·Large 미리보기를 실시간 갱신합니다.
- **예상 금액 확인** — 현재 금액을 기록한 기준일 이후의 납입분만 더합니다. 시작일과 같은 날짜가 없는 달은 말일을 사용하고 만기일에는 납입하지 않습니다. 만기일부터는 등록한 만기 금액을 표시합니다.

## 위젯

| 플랫폼 | 크기와 동작 |
| --- | --- |
| Android 단일 적금 | Glance가 높이 100dp 미만이면 **Row**, 그 외에 너비 280dp 이상이면 **Wide**, 나머지는 **Small**을 표시합니다. 위젯 추가·재설정 화면에서 적금을 선택하며 지원하는 런처에서는 앱에서도 위젯 고정을 요청할 수 있습니다. |
| Android 적금 모아보기 | 전체 적금의 합계 금액·진행률·진행/만기 건수를 **Row**·**Small**·**Wide**로 요약합니다. Wide 우측 패널에는 보유 금액순 상위 적금이 표시되며 각 행을 탭하면 해당 적금을 바로 편집합니다. |
| iOS 단일 적금 | 홈 화면 Small·Medium·Large와 잠금 화면 Circular·Rectangular·Inline, 총 6개 패밀리입니다. AppIntents로 적금을 선택하고 위젯을 탭하면 해당 적금을 편집합니다. |
| iOS 포트폴리오 | 홈 화면 Small·Medium·Large에서 전체 적금을 요약합니다. Medium과 Large의 목록은 보유 금액순이며 행을 탭하면 해당 적금을 편집합니다. |

저장·삭제 후 모든 위젯을 즉시 갱신합니다. 날짜·시간 변경 시 Android는 WorkManager로 다음 날 00:01 갱신을 예약하고 `TIME_SET`·`TIMEZONE_CHANGED`·`DATE_CHANGED`·`MY_PACKAGE_REPLACED` 브로드캐스트에도 즉시 반응하며, iOS는 WidgetKit 타임라인에 다음 날 00:01 항목을 미리 넣습니다. 양 플랫폼 모두 개별 적금은 `savingswidget://savings/<id>`, 빈 위젯은 `savingswidget://add`, 포트폴리오 요약은 `savingswidget://portfolio` 딥링크로 연결됩니다.

## 기술 스택과 구조

Android는 Compose Material 3, Glance, Preferences DataStore, kotlinx.serialization, WorkManager를 사용합니다. 최소 API 26, 대상 API 36, 컴파일 SDK 37.2이며 JVM 타깃은 17입니다. Gradle 버전은 Wrapper에서, 플러그인·라이브러리 버전은 버전 카탈로그에서 관리합니다.

iOS는 iOS 17 이상을 지원합니다. SwiftUI 앱과 WidgetKit 확장이 App Group의 UserDefaults를 통해 Codable JSON을 공유합니다. XcodeGen 명세로 앱·확장·XCTest 타깃을 생성합니다.

```text
.github/workflows/                     # android.yml, ios.yml
android/
├── app/src/main/                      # 앱, 도메인 모델, 단일·포트폴리오 Glance 위젯 및 리소스
├── app/src/test/                      # JVM 단위 테스트
├── app/src/androidTest/               # 위젯 스냅샷 및 실기기 검증 계측 테스트
├── gradle/libs.versions.toml
└── scripts/widget-snapshots.sh
ios/
├── project.yml                        # XcodeGen 명세
├── Shared/                            # 날짜, 계산, 포맷, 저장소, 팔레트 및 위젯·딥링크 모델
├── App/                               # 목록, 정렬, 요약 카드, 편집, 마일스톤 인사이트 및 3단 미리보기
├── Widget/                            # 단일·포트폴리오 위젯, 타임라인 및 인텐트
└── Tests/                             # XCTest
shared/test-vectors/savings-parity.json # Android와 iOS의 공용 골든 패리티 벡터
```

두 플랫폼의 패리티 테스트는 같은 JSON에서 납입일, 적금 상태, 예상 만기 금액, 표시 형식의 입력과 기대값을 읽습니다. 계산 규칙과 테스트별 역할은 [AGENTS.md](AGENTS.md)에 정리했습니다.

## 로컬 빌드와 테스트

### Android

JDK 17 이상(CI는 Temurin 21)과 Android SDK 플랫폼 `android-37.2`가 필요합니다. `ANDROID_HOME`에 SDK 설치 경로를 지정하고 저장소 루트에서 실행합니다.

```sh
cd android
./gradlew testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin lintDebug
```

JVM 단위 테스트 60개를 실행하고 디버그 APK를 `app/build/outputs/apk/debug/`에 생성합니다. 계측 테스트(`WidgetSnapshotTest` 2개, `AppDeviceVerificationTest` 3개)는 위 명령에서 컴파일합니다. 위젯 스냅샷이 필요하면 에뮬레이터나 실기기에서 `./scripts/widget-snapshots.sh build/widget-snapshots`를 실행합니다. 단일·포트폴리오 10개 상태(소형·와이드·한 줄·만기·빈 상태)를 라이트·다크로 렌더링해 PNG 20개를 추출합니다.

### iOS

macOS에 Xcode, iOS 17 이상 시뮬레이터와 XcodeGen(`brew install xcodegen`)을 설치합니다. 아래는 iPhone 16 Pro 및 iOS 18.3.1을 사용한 예입니다. 다른 환경에서는 `xcodebuild -showdestinations -project SavingsWidget.xcodeproj -scheme SavingsWidget`으로 생성한 프로젝트의 사용 가능한 목적지를 확인합니다.

```sh
cd ios
xcodegen generate
destination='platform=iOS Simulator,name=iPhone 16 Pro,OS=18.3.1'
xcodebuild build -project SavingsWidget.xcodeproj -scheme SavingsWidget -destination "$destination" CODE_SIGNING_ALLOWED=NO
xcodebuild test -project SavingsWidget.xcodeproj -scheme SavingsWidget -destination "$destination" CODE_SIGNING_ALLOWED=NO
```

`SavingsWidget` 스킴은 앱과 위젯 확장을 빌드하고 `SavingsWidgetTests`의 XCTest 56개를 실행합니다.

## CI

- **Android** — `main` push 및 PR에서 `android/**`, `shared/**`, Android 워크플로우 파일 변경 시 실행하며 수동 실행도 지원합니다. 단위 테스트 리포트와 디버그 APK를 업로드한 뒤 API 35 에뮬레이터에서 위젯 스냅샷을 생성해 업로드합니다. [Android 워크플로우](.github/workflows/android.yml)
- **iOS** — push 및 PR에서 `ios/**`, `shared/**`, iOS 워크플로우 파일 변경 시 실행합니다. macOS 러너의 Homebrew XcodeGen으로 프로젝트를 생성하고, 사용 가능한 최신 iOS 런타임부터 iPhone을 찾아 UDID로 서명 없이 빌드·테스트합니다. [iOS 워크플로우](.github/workflows/ios.yml)
