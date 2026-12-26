# 적금 위젯 (Savings Widget)

[![Android](https://github.com/vaporlocomotive-dev/savings-widget/actions/workflows/android.yml/badge.svg)](https://github.com/vaporlocomotive-dev/savings-widget/actions/workflows/android.yml) [![iOS](https://github.com/vaporlocomotive-dev/savings-widget/actions/workflows/ios.yml/badge.svg)](https://github.com/vaporlocomotive-dev/savings-widget/actions/workflows/ios.yml) [![CI Hygiene](https://github.com/vaporlocomotive-dev/savings-widget/actions/workflows/ci-hygiene.yml/badge.svg)](https://github.com/vaporlocomotive-dev/savings-widget/actions/workflows/ci-hygiene.yml) [![CodeQL](https://github.com/vaporlocomotive-dev/savings-widget/actions/workflows/codeql.yml/badge.svg)](https://github.com/vaporlocomotive-dev/savings-widget/actions/workflows/codeql.yml)

매월 납입하는 적금의 예상 원금, 목표 진행률, 다음 납입일과 만기 D-Day를 앱과 위젯에서 확인할 수 있습니다.

| 디렉터리 | 플랫폼 | 상태 |
| --- | --- | --- |
| `android/` | Android (Kotlin · Jetpack Compose · Glance) | 구현 완료 |
| `ios/` | iOS (Swift · SwiftUI · WidgetKit) | 구현 완료 |

## 앱에서 할 수 있는 일

- **포트폴리오 확인과 정렬·삭제** — 목록 상단의 요약 카드에서 전체 금액과 목표, 진행률, 예상 세후 이자, 가까운 일정을 확인합니다. 전체·진행중·만기 필터와 4종 정렬(`기본순`·`만기 임박순`·`금액순`·`진행률순`), 스와이프 삭제 및 확인 다이얼로그를 지원합니다. 두 앱 모두 시스템 라이트·다크 설정을 따르는 Cupertino 디자인을 사용합니다.
- **5종 예·적금 유형과 빠른 프리셋(스킵 가능)** — `정기적금`·`자유적금`(직접 입력 / 정기적금 방식)·`정기예금`·`주택청약`(만기 없음 지원)·`청년·정책적금`(월 정부기여금 지원)을 지원합니다. 청년미래적금·청년도약계좌·주택청약·청년주택드림·정기예금 1년·자유적금 6종 프리셋을 건너뛰거나 바로 적용할 수 있으며, 4종 과세안(`일반 15.4%`·`세금우대 9.5%`·`비과세 0%`·`스킵`)을 선택해 적금·정기예금 단리 예상 만기 금액을 제안받습니다.
- **적금 등록·수정과 납입 인사이트** — 시작일·만기일을 지정하거나 6·12·24·36개월 기간을 선택합니다(주택청약은 무기한 설정 가능). 최대 13자리 금액과 소수 3자리 연 이율을 입력하면 일정대로 납입했을 때의 원금과 과세안 기준 예상 만기 금액을 제안합니다. 하단에서 목표 마일스톤(25%·50%·75%·만기/목표) 예정일과 다가오는 3회 납입 일정을 함께 확인합니다.
- **3단 실시간 위젯 미리보기** — 편집 중인 값으로 Android는 한 줄·소형·와이드, iOS는 Small·Medium·Large 미리보기를 실시간 갱신합니다. 정기예금은 남은 기간(`1년 6개월`·`1개월 6일 남음` 등)을 위젯·미리보기·목록에 강조 표시합니다.
- **예상 금액 확인** — 현재 금액을 기록한 기준일 이후의 납입분만 더합니다. 시작일과 같은 날짜가 없는 달은 말일을 사용하고 만기일에는 납입하지 않습니다. 만기일부터는 등록한 만기 금액을 표시합니다.

## 위젯

| 플랫폼 | 크기와 동작 |
| --- | --- |
| Android 단일 적금 | Glance가 높이 100dp 미만이면 **Row**, 그 외에 너비 280dp 이상이면 **Wide**, 나머지는 **Small**을 표시합니다. 위젯 추가·재설정 화면에서 적금을 선택하며 지원하는 런처에서는 앱 상단 `위젯 추가` 메뉴에서 단일·포트폴리오 위젯 고정을 요청할 수 있습니다. |
| Android 적금 모아보기 | 전체 적금의 합계 금액·진행률·진행/만기 건수를 **Row**·**Small**·**Wide**로 요약합니다. Wide 우측 패널에는 보유 금액순 상위 적금이 표시되며 각 행을 탭하면 해당 적금을 바로 편집합니다. |
| iOS 단일 적금 | 홈 화면 Small·Medium·Large와 잠금 화면 Circular·Rectangular·Inline, 총 6개 패밀리입니다. AppIntents로 적금을 선택하고 위젯을 탭하면 해당 적금을 편집합니다. |
| iOS 포트폴리오 | 홈 화면 Small·Medium·Large에서 전체 적금을 요약합니다. Medium과 Large의 목록은 보유 금액순이며 행을 탭하면 해당 적금을 편집합니다. |

저장·삭제 후 모든 위젯을 즉시 갱신합니다. 날짜·시간 변경 시 Android는 WorkManager로 다음 날 00:01 갱신을 예약하고 `TIME_SET`·`TIMEZONE_CHANGED`·`DATE_CHANGED`·`MY_PACKAGE_REPLACED` 브로드캐스트에도 즉시 반응하며, iOS는 WidgetKit 타임라인에 다음 날 00:01 항목을 미리 넣습니다. 양 플랫폼 모두 개별 적금은 `savingswidget://savings/<id>`, 빈 위젯은 `savingswidget://add`, 포트폴리오 요약은 `savingswidget://portfolio` 딥링크로 연결됩니다.

## 기술 스택과 구조

Android는 Compose Material 3, Glance, Preferences DataStore, kotlinx.serialization, WorkManager를 사용합니다. 최소 API 26, 대상 API 37, 컴파일 SDK 37.2이며 JVM 타깃은 17입니다. 릴리스 빌드는 R8 코드·리소스 축소, 데이터 추출 규칙, 예측 뒤로가기를 지원합니다. Gradle 버전은 Wrapper(9.9.4, `distributionSha256Sum` 검증)에서, 플러그인(AGP 9.5.3·Kotlin 2.5.0)·빌드 클래스패스 CVE 버전 제약·라이브러리 버전은 Gradle 설정과 버전 카탈로그에서 관리합니다.

iOS는 iOS 17 이상을 지원하며 Swift 6 및 Observation(`@Observable`)을 사용합니다. SwiftUI 앱과 WidgetKit 확장이 App Group 컨테이너(`group.com.hvboq.savingswidget`)의 백업 제외 보호 파일(`isExcludedFromBackup`, `completeFileProtectionUntilFirstUserAuthentication`)로 Codable JSON을 공유하며, 구버전 `UserDefaults` 데이터를 안전하게 마이그레이션합니다. 양 타깃에 Privacy Manifest(`PrivacyInfo.xcprivacy`)와 수출 규정·카테고리 메타데이터를 포함합니다. XcodeGen 명세로 앱·확장·XCTest 타깃을 생성합니다.

```text
.github/
├── ISSUE_TEMPLATE/                    # 이슈 폼 (bug_report.yml, feature_request.yml, config.yml)
├── PULL_REQUEST_TEMPLATE.md           # PR 체크리스트 템플릿
├── dependabot.yml                     # 주간 의존성 업데이트 설정 (Actions·Gradle·Bundler)
└── workflows/                         # android.yml, ios.yml, release.yml, ci-hygiene.yml, codeql.yml
android/
├── app/src/main/                      # 앱, 도메인 모델, 단일·포트폴리오 Glance 위젯 및 리소스
├── app/src/test/                      # JVM 단위 테스트
├── app/src/androidTest/               # 위젯 스냅샷 및 실기기 검증 계측 테스트
├── fastlane/                          # Android Fastlane 설정 및 ko-KR 스토어 메타데이터
├── Gemfile
├── Gemfile.lock
├── gradle/libs.versions.toml
└── scripts/widget-snapshots.sh
CONTRIBUTING.md                        # 기여 가이드 (한/영)
docs/STORE_SUBMISSION.md               # Google Play & App Store 등록 체크리스트
ios/
├── project.yml                        # XcodeGen 명세
├── Shared/                            # 날짜, 계산, 포맷, 저장소, 팔레트 및 위젯·딥링크 모델
├── App/                               # 목록, 정렬, 요약 카드, 편집, 마일스톤 인사이트, 3단 미리보기, PrivacyInfo.xcprivacy
├── Widget/                            # 단일·포트폴리오 위젯, 타임라인, 인텐트, PrivacyInfo.xcprivacy
├── Tests/                             # XCTest
├── fastlane/                          # iOS Fastlane 설정 및 ko 스토어 메타데이터
├── scripts/install-ci-xcodegen.sh     # SHA-256 검증 XcodeGen 설치 스크립트
├── Gemfile
└── Gemfile.lock
PRIVACY_POLICY.md                      # 개인정보 처리방침 (한/영)
SECURITY.md                            # 보안 취약점 제보 정책 (한/영)
shared/test-vectors/savings-parity.json # Android와 iOS의 공용 골든 패리티 벡터
```

두 플랫폼의 패리티 테스트는 같은 JSON에서 납입일, 적금 상태, 예상 만기 금액, 표시 형식의 입력과 기대값을 읽습니다. 계산 규칙과 테스트별 역할은 [AGENTS.md](AGENTS.md)에, 스토어 심사 준비와 제출 절차는 [스토어 등록 가이드](docs/STORE_SUBMISSION.md)와 [개인정보 처리방침](PRIVACY_POLICY.md)에, 취약점 제보와 기여 절차는 [보안 정책](SECURITY.md)과 [기여 가이드](CONTRIBUTING.md)에 정리했습니다.

## 로컬 빌드와 테스트

### Android

JDK 17 이상(CI는 Temurin 21)과 Android SDK 플랫폼 `android-37.2`가 필요합니다. `ANDROID_HOME`에 SDK 설치 경로를 지정하고 저장소 루트에서 실행합니다.

```sh
cd android
./gradlew testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin lintDebug
```

JVM 단위 테스트 115개를 실행하고 디버그 APK를 `app/build/outputs/apk/debug/`에 생성합니다. 계측 테스트(`WidgetSnapshotTest` 2개, `AppDeviceVerificationTest` 4개)는 위 명령에서 컴파일합니다. 위젯 스냅샷이 필요하면 에뮬레이터나 실기기에서 `./scripts/widget-snapshots.sh build/widget-snapshots`를 실행합니다. 단일·포트폴리오 10개 상태(소형·와이드·한 줄·만기·빈 상태)를 라이트·다크로 렌더링해 PNG 20개를 추출합니다.

### iOS

macOS에 Xcode, iOS 17 이상 시뮬레이터와 XcodeGen(`brew install xcodegen`)을 설치합니다. 아래는 iPhone 16 Pro 및 iOS 18.3.1을 사용한 예입니다. 다른 환경에서는 `xcodebuild -showdestinations -project SavingsWidget.xcodeproj -scheme SavingsWidget`으로 생성한 프로젝트의 사용 가능한 목적지를 확인합니다.

```sh
cd ios
xcodegen generate
destination='platform=iOS Simulator,name=iPhone 16 Pro,OS=18.3.1'
xcodebuild build -project SavingsWidget.xcodeproj -scheme SavingsWidget -destination "$destination" CODE_SIGNING_ALLOWED=NO
xcodebuild test -project SavingsWidget.xcodeproj -scheme SavingsWidget -destination "$destination" CODE_SIGNING_ALLOWED=NO
```

`SavingsWidget` 스킴은 앱과 위젯 확장을 빌드하고 `SavingsWidgetTests`의 XCTest 112개를 실행합니다.

## CI

- **Android** — `main` push 및 PR에서 `android/**`, `shared/**`, Android 워크플로우 파일 변경 시 실행하며 수동 실행도 지원합니다. 단위 테스트 리포트·디버그 APK·린트 리포트를 업로드한 뒤 API 35 에뮬레이터에서 위젯 스냅샷을 생성하고 앱의 저장소·딥링크·화면 렌더링 계측 테스트를 실행합니다. [Android 워크플로우](.github/workflows/android.yml)
- **iOS** — `main` push 및 PR에서 `ios/**`, `shared/**`, iOS 워크플로우 파일 변경 시 실행하며 수동 실행도 지원합니다. `ios/scripts/install-ci-xcodegen.sh`로 SHA-256 검증된 XcodeGen 2.49.1을 설치해 프로젝트를 생성하고, 사용 가능한 최신 iOS 런타임부터 iPhone을 찾아 UDID로 서명 없이 빌드·테스트합니다. [iOS 워크플로우](.github/workflows/ios.yml)
- **Fastlane 테스트·빌드·릴리스** — `v*` 태그 push 또는 수동(`workflow_dispatch`) 실행 시 Ruby 4.0 및 `Gemfile.lock` 고정 의존성으로 각 플랫폼의 단위 테스트(Android JVM / iOS XCTest)를 실행한 뒤 Fastlane으로 Android(`android/build/fastlane/`)와 iOS(`ios/build/fastlane/`) 산출물을 빌드하고, 테스트 리포트와 빌드 아티팩트를 업로드합니다. 서명 시크릿이 없으면 미서명 산출물로 폴백하며, `v*` 태그 push 또는 수동 실행의 `publish_release=true`(`platform=all`·`android_build_type=release` 및 `v*` 태그 또는 `version_name` 지정) 시 체크섬 파일(`SHA256SUMS.txt`)과 릴리스 메타데이터를 포함해 GitHub Release를 생성·갱신합니다. [릴리스 워크플로우](.github/workflows/release.yml)
- **CI Hygiene** — `.github/**`, Fastlane·Gemfile, 셸 스크립트, 공용 테스트 벡터 변경 시 Fastlane Ruby 구문(`ruby -c`), YAML·JSON 유효성, 양 플랫폼 `Gemfile`/`Gemfile.lock` 바이트 일치, `bash -n`·ShellCheck, SHA-256 검증된 `actionlint`를 자동 점검합니다. [CI Hygiene 워크플로우](.github/workflows/ci-hygiene.yml)
- **CodeQL** — `main` push·PR과 주간 스케줄로 GitHub Actions, Ruby(Fastlane), Swift(iOS) 정적 보안 분석을 수행합니다. [CodeQL 워크플로우](.github/workflows/codeql.yml)

### Fastlane 로컬 실행

```sh
# Android (android/ 디렉터리)
bundle install
bundle exec fastlane test
bundle exec fastlane build_debug
bundle exec fastlane build_release           # format:both|apk|aab, version_name, version_code
bundle exec fastlane deploy_play             # track:internal|alpha|beta|production

# iOS (ios/ 디렉터리)
bundle install
bundle exec fastlane test
bundle exec fastlane build_unsigned          # XCTest 후 서명 없이 Release xcarchive.zip 생성
bundle exec fastlane build_release           # signing_mode:manual|match|automatic, export_method:app-store|ad-hoc|development
bundle exec fastlane deploy_testflight       # TestFlight 업로드
```

### GitHub Actions 시크릿

| 구분 | 시크릿 이름 | 용도 |
| --- | --- | --- |
| Android 서명 | `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` | 릴리스 APK/AAB 서명 (`release.jks` Base64) |
| Google Play | `GOOGLE_PLAY_JSON_KEY_BASE64` | Play Console 서비스 계정 JSON 키 (Base64) |
| iOS 수동 서명 | `IOS_CERTIFICATE_BASE64`, `IOS_CERTIFICATE_PASSWORD`, `IOS_APP_PROVISIONING_PROFILE_BASE64`, `IOS_WIDGET_PROVISIONING_PROFILE_BASE64` | `.p12` 인증서 및 앱·위젯 프로파일 Base64 (`IOS_TEAM_ID`는 프로파일 `TeamIdentifier:0`에서 자동 추출 가능, `IOS_APP_PROVISIONING_PROFILE_NAME`·`IOS_WIDGET_PROVISIONING_PROFILE_NAME`과 함께 선택) |
| iOS Match | `MATCH_GIT_URL`, `MATCH_PASSWORD`, `MATCH_GIT_BASIC_AUTHORIZATION`, `APPLE_ID`, `IOS_TEAM_ID` | Fastlane Match 기반 인증서/프로파일 동기화 |
| App Store Connect | `ASC_KEY_ID`, `ASC_ISSUER_ID`, `ASC_KEY_CONTENT`, `ITC_TEAM_ID` | TestFlight 업로드 및 CI Match API 인증 |
