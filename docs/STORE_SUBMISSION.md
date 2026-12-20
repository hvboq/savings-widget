# 스토어 등록 가이드 (Google Play & Apple App Store)

`savings-widget`을 Google Play Console 및 Apple App Store Connect에 등록하기 전에 확인할 기술 구성, 심사 설문 답변, 서명·업로드 절차를 정리한 가이드입니다.

---

## 1. 사전 확인 (공통)

- **개인정보 처리방침 URL 호스팅**
  - 저장소 루트의 [PRIVACY_POLICY.md](../PRIVACY_POLICY.md)에서 `<YOUR_SUPPORT_EMAIL>`을 실제 연락처 이메일로 바꾼 뒤, GitHub Pages 또는 공개 웹페이지 URL로 게시합니다.
  - Google Play Console(**앱 콘텐츠 > 개인정보처리방침**)과 App Store Connect(**앱 정보 > 개인정보 처리방침 URL**) 양쪽에 동일한 공개 URL을 입력합니다.
- **버전 번호 일치 확인**
  - 기본 릴리스 버전 이름은 양 플랫폼 모두 `1.0.0`으로 맞춰져 있습니다(`android/app/build.gradle.kts`, `ios/project.yml`).
  - 스토어 업로드 시마다 빌드 번호(`versionCode` / `CURRENT_PROJECT_VERSION`)를 이전 업로드보다 큰 양의 정수로 증가시킵니다.

---

## 2. Google Play Console (Android)

### 적용된 최신 API 및 심사 요건
- **타깃 SDK**: `compileSdk = 37` (`37.2`), `targetSdk = 37`, `minSdk = 26`
- **릴리스 최적화**: `isMinifyEnabled = true`, `isShrinkResources = true` (R8 활성화 및 `mapping.txt` 자동 생성)
- **백업·데이터 추출 규칙**: `android:allowBackup="false"`, `android:dataExtractionRules="@xml/data_extraction_rules"`, `android:fullBackupContent="@xml/backup_rules"` (5개 도메인 제외 및 암호화 없는 전송 비활성화)
- **최신 Android UI**: Edge-to-Edge 시스템 바, API 35+ 전용 테마(`values-v35`), 예측 뒤로가기(`android:enableOnBackInvokedCallback="true"`)

### 데이터 보안(Data Safety) 설문 답변
- 사용자 데이터를 수집하거나 공유하나요? → **아니요(No)** (모든 적금 기록은 온디바이스 Preferences DataStore에만 저장되며 네트워크 권한 `INTERNET`도 선언하지 않음)
- 계정을 통한 데이터 삭제 기능 → 계정 기능 없음

### 아티팩트 빌드 및 업로드
1. `android/keystore.properties` 또는 `ANDROID_KEYSTORE_*` 환경변수로 업로드 키스토어를 준비합니다(Play App Signing 사용 권장).
2. 서명된 AAB와 R8 난독화 해제 파일(`mapping.txt`)을 생성합니다.
   ```sh
   cd android
   bundle exec fastlane build_release format:aab version_name:1.0.0 version_code:1
   # 산출물:
   # - android/build/fastlane/SavingsWidget-v1.0.0-release.aab
   # - android/build/fastlane/SavingsWidget-v1.0.0-mapping.txt
   ```
3. Play Console에 첫 AAB를 수동 업로드하거나, 서비스 계정 JSON 키를 연결해 내부 테스트 트랙으로 업로드합니다.
   ```sh
   cd android
   GOOGLE_PLAY_JSON_KEY_FILE=/path/to/play-key.json bundle exec fastlane deploy_play track:internal version_name:1.0.0 version_code:1
   ```
   (`deploy_play`는 `result[:mapping]`이 존재할 경우 `mapping.txt`도 함께 업로드합니다.)
4. 스토어 등록 정보(한국어 기본 템플릿: [android/fastlane/metadata/android/ko-KR/](../android/fastlane/metadata/android/ko-KR/)):
   - 앱 아이콘 `512×512 PNG`, 그래픽 이미지(Feature Graphic) `1024×500 PNG/JPG`, 휴대전화 스크린샷 최소 2장 이상을 콘솔에 등록합니다.

---

## 3. Apple App Store Connect (iOS)

### 적용된 최신 API 및 심사 요건
- **Xcode / SDK / Swift**: Xcode `27+`, 최소 지원 버전 `iOS 17.0`, `SWIFT_VERSION = 6.0`, `@Observable` `SavingsStore`
- **Privacy Manifest (`ITMS-91053` 대응)**:
  - 앱 번들([ios/App/PrivacyInfo.xcprivacy](../ios/App/PrivacyInfo.xcprivacy)) 및 위젯 확장 번들([ios/Widget/PrivacyInfo.xcprivacy](../ios/Widget/PrivacyInfo.xcprivacy)) 모두 포함
  - `NSPrivacyTracking = false`, `NSPrivacyCollectedDataTypes = []`, `NSPrivacyAccessedAPICategoryUserDefaults` 사유 **`1C8F.1`**(구버전 App Group `UserDefaults` 마이그레이션) 및 **`CA92.1`**(미서명 환경 폴백) 선언
  - 기본 저장소는 App Group 컨테이너(`group.com.hvboq.savingswidget`) 내 백업 제외 보호 파일(`isExcludedFromBackup`, `completeFileProtectionUntilFirstUserAuthentication`)을 사용합니다.
- **Info.plist 필수 키**([ios/project.yml](../ios/project.yml)):
  - `ITSAppUsesNonExemptEncryption = false` (수출 규정 면제)
  - `LSApplicationCategoryType = public.app-category.finance` (금융 카테고리)
- **App Group 및 Bundle ID 사전 등록 (Apple Developer Portal)**
  - App ID 2개 생성: `com.hvboq.savingswidget`, `com.hvboq.savingswidget.widget`
  - App Group `group.com.hvboq.savingswidget` 생성 및 두 App ID 모두에 활성화

### 앱 개인정보 보호(App Privacy) 설문 답변
- 본 앱에서 데이터를 수집하나요? → **아니요, 이 앱에서 데이터를 수집하지 않습니다**

### 아카이브 및 TestFlight 업로드
1. 최신 `SavingsWidget.xcodeproj`를 생성합니다.
   ```sh
   cd ios
   xcodegen generate
   ```
2. Xcode(`SavingsWidget.xcodeproj` → `Any iOS Device (arm64)` → **Product > Archive**) 또는 Fastlane으로 서명된 IPA를 빌드해 TestFlight로 업로드합니다.
   ```sh
   cd ios
   bundle exec fastlane deploy_testflight version_name:1.0.0 build_number:1
   ```
3. 스토어 메타데이터(한국어 기본 템플릿: [ios/fastlane/metadata/ko/](../ios/fastlane/metadata/ko/)):
   - iPhone `6.9"` / `6.5"` 스크린샷 및 지원 URL·개인정보 처리방침 URL을 App Store Connect에 입력한 뒤 심사를 제출합니다.
