# 기여 가이드 (Contributing)

## 한국어

`vaporlocomotive-dev/savings-widget`에 기여해 주셔서 감사합니다. PR을 열기 전에 아래 개발·검증 규칙을 확인해 주세요.

### 로컬 빌드와 테스트

#### Android (`android/`)
JDK 17 이상(CI 기준 Temurin 21)과 Android SDK(`ANDROID_HOME` 또는 `android/local.properties`)가 필요합니다.

```sh
cd android
./gradlew testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin lintDebug
```

#### iOS (`ios/`)
macOS, Xcode, iOS 17 이상 시뮬레이터 및 XcodeGen(`brew install xcodegen`)이 필요합니다.

```sh
cd ios
xcodegen generate
destination='platform=iOS Simulator,name=iPhone 16 Pro,OS=18.3.1'
xcodebuild build -project SavingsWidget.xcodeproj -scheme SavingsWidget -destination "$destination" CODE_SIGNING_ALLOWED=NO
xcodebuild test -project SavingsWidget.xcodeproj -scheme SavingsWidget -destination "$destination" CODE_SIGNING_ALLOWED=NO
```

### Kotlin / Swift 패리티 유지

두 플랫폼은 [`shared/test-vectors/savings-parity.json`](shared/test-vectors/savings-parity.json)의 골든 테스트 벡터(`depositDates`, `status`, `estimateFinalAmount`, `estimateDepositFinalAmount`, `format`)를 공유합니다.
- 납입일·진행률·만기 금액·표시 형식·JSON 직렬화·딥링크 규칙을 변경할 때는 Android(Kotlin)와 iOS(Swift) 양쪽 구현, 골든 벡터, 양 플랫폼 패리티 테스트를 함께 갱신해 주세요.
- 세부 도메인 규칙과 파일 구조는 [AGENTS.md](AGENTS.md)를 참고하세요.

### 생성 파일 및 시크릿 커밋 금지

아래 항목은 절대 커밋하지 마세요.
- XcodeGen 생성 산출물: `ios/SavingsWidget.xcodeproj/`, 생성된 Info.plist·entitlements, `DerivedData/`
- 로컬 환경·서명 파일: `android/local.properties`, `android/keystore.properties`, `*.jks`, `*.keystore`, `*.p12`, `*.mobileprovision`, Play/App Store Connect API 키
- 실제 금융·계좌 정보가 포함된 스크린샷이나 로그

### 커밋 및 PR 컨벤션

- UI 문구, 주석, 커밋 메시지, PR 설명은 간결한 한국어로 작성합니다.
- 변경 범위를 명확하게 유지하고, 관련 테스트와 린트 통과 여부를 PR 템플릿 체크리스트에 표시해 주세요.
- 위젯 레이아웃을 변경한 경우 가능하면 라이트·다크 미리보기 또는 스냅샷 확인 결과를 함께 남겨 주세요.

### 보안 취약점 제보

보안 취약점은 공개 이슈나 PR로 제보하지 마시고 [보안 정책(SECURITY.md)](SECURITY.md)에 따라 비공개 보안 권고로 제보해 주세요.

---

## English

Thank you for contributing to `vaporlocomotive-dev/savings-widget`. Please review these guidelines before opening a pull request.

### Local Build & Tests
- **Android**: Run `./gradlew testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin lintDebug` inside `android/`.
- **iOS**: Run `xcodegen generate`, then `xcodebuild build` and `xcodebuild test` for scheme `SavingsWidget` with `CODE_SIGNING_ALLOWED=NO` inside `ios/`.

### Cross-Platform Parity
- Android (Kotlin) and iOS (Swift) share golden test vectors in `shared/test-vectors/savings-parity.json`. Update both implementations, the shared vectors, and parity tests together whenever calculation, formatting, persistence, or deep-link behavior changes.

### Never Commit Generated Files or Secrets
- Do not commit `ios/SavingsWidget.xcodeproj/`, generated Info.plist/entitlements, `DerivedData/`, `android/local.properties`, `android/keystore.properties`, keystores, certificates, provisioning profiles, or API keys.

### Conventions & Security
- Write UI copy, comments, and commit messages in concise Korean (English summaries are welcome for community docs).
- For security vulnerabilities, do **not** open a public issue; follow [SECURITY.md](SECURITY.md) to report privately.
