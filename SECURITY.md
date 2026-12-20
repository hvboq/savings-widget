# 보안 정책 (Security Policy)

## 한국어

### 지원 버전
| 버전 | 지원 여부 |
| --- | --- |
| `main` 브랜치 | 지원 |
| 최신 `1.x` 릴리스 | 지원 |
| 이전 버전 | 미지원 |

### 취약점 제보
보안 취약점을 발견하신 경우 공개 이슈로 등록하지 말고 GitHub 비공개 보안 권고(Private Vulnerability Reporting)를 통해 제보해 주세요.

- 제보 링크: https://github.com/vaporlocomotive-dev/savings-widget/security/advisories/new
- 제보 시 포함해 주시면 좋은 정보: 영향 플랫폼(Android/iOS)·버전, 재현 단계, 예상 영향 범위

### 보안 설계 요약
- **100% 온디바이스**: 회원가입, 로그인, 외부 서버 연동, 광고·분석 SDK가 없는 무계정·무네트워크 설계입니다.
- **Android**: 앱 전용 Preferences DataStore에 저장하며 `allowBackup="false"` 및 백업·데이터 추출 제외 규칙을 적용합니다. `INTERNET` 권한을 선언하지 않습니다.
- **iOS**: App Group 컨테이너(`group.com.hvboq.savingswidget`) 내 백업 제외 보호 파일(`isExcludedFromBackup`, `completeFileProtectionUntilFirstUserAuthentication`)에 저장합니다.

---

## English

### Supported Versions
| Version | Supported |
| --- | --- |
| `main` branch | Supported |
| Latest `1.x` release | Supported |
| Older versions | Not supported |

### Reporting a Vulnerability
If you discover a security vulnerability, please do **not** open a public issue. Instead, report it privately via GitHub Security Advisories:

- Report link: https://github.com/vaporlocomotive-dev/savings-widget/security/advisories/new
- Helpful details to include: affected platform (Android/iOS) and version, reproduction steps, and potential impact

### Security Design Summary
- **100% On-Device**: Account-free, network-free design with no sign-in, external servers, or advertising/analytics SDKs.
- **Android**: Stores data in app-private Preferences DataStore with `allowBackup="false"` and backup/data extraction exclusions. Does not declare the `INTERNET` permission.
- **iOS**: Stores data in a backup-excluded protected file (`isExcludedFromBackup`, `completeFileProtectionUntilFirstUserAuthentication`) inside the App Group container (`group.com.hvboq.savingswidget`).
