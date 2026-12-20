## 요약 / Summary
<!-- 변경 목적과 핵심 내용을 간결하게 정리해 주세요. -->

## 영향 플랫폼 / Affected Scope
- [ ] Android (`android/`)
- [ ] iOS (`ios/`)
- [ ] 공용 패리티 벡터 (`shared/test-vectors/savings-parity.json`)
- [ ] CI · Fastlane · 문서 (`.github/`, `fastlane/`, `*.md`)

## 관련 이슈 / Related Issues
<!-- 예: Closes #123 -->

## 검증 체크리스트 / Verification Checklist
- [ ] 계산·포맷·저장·딥링크 변경 시 Kotlin/Swift 패리티와 `shared/test-vectors/savings-parity.json`을 함께 검증했습니다. (해당 시)
- [ ] Android 검증 완료: `./gradlew testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin lintDebug` (해당 시)
- [ ] iOS 검증 완료: `xcodegen generate` 및 `xcodebuild build/test ... CODE_SIGNING_ALLOWED=NO` (해당 시)
- [ ] 위젯 표시·미리보기·라이트/다크 스냅샷 영향을 확인했습니다. (해당 시)
- [ ] Fastlane·워크플로·셸 스크립트 구문 및 린트를 확인했습니다. (해당 시)
- [ ] 생성 파일(`ios/SavingsWidget.xcodeproj/` 등) 및 시크릿·키스토어·개인 금융 정보가 포함되지 않았습니다.
