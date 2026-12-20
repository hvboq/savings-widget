# 개인정보 처리방침 (Privacy Policy)

최종 수정일: 2026-12-20

---

## 한국어

**적금 위젯(내 적금)** 은 사용자의 개인정보를 소중히 여기며, **어떠한 개인정보도 수집·저장·전송·제3자 공유하지 않습니다.**

### 1. 수집하는 개인정보 및 저장 방식
- 본 앱은 회원가입, 로그인, 서버 연동을 제공하지 않습니다.
- 사용자가 입력하는 적금 이름, 납입 금액, 이율, 시작일·만기일 등의 정보는 **사용자의 기기 내부(온디바이스)에만 저장**됩니다.
  - Android: 앱 전용 Preferences DataStore (`allowBackup="false"`, 데이터 추출·백업 규칙에서 제외)
  - iOS: 앱과 위젯 확장 간 공유를 위한 기기 내 App Group 컨테이너(`group.com.hvboq.savingswidget`) 내 백업 제외 보호 파일(구버전 `UserDefaults` 데이터 자동 이전 포함)
- 입력 데이터는 외부 서버로 전송되거나 개발자가 열람할 수 없습니다.

### 2. 제3자 서비스·분석·광고 SDK
- 본 앱은 광고, 사용자 행동 분석, 크래시 리포팅 또는 추적 SDK를 포함하지 않습니다.
- 기기 식별자, 위치 정보, 연락처, 금융 계좌 인증 정보 등에 접근하지 않습니다.

### 3. 데이터 보관 및 삭제
- 사용자는 앱 화면에서 개별 적금 항목을 삭제할 수 있습니다.
- 앱을 기기에서 삭제하거나 기기의 앱 데이터를 초기화하면 저장된 모든 데이터가 즉시 영구 삭제됩니다.

### 4. 문의처
- 개인정보 관련 문의: `<YOUR_SUPPORT_EMAIL>` 또는 https://github.com/vaporlocomotive-dev/savings-widget

---

## English

**Savings Widget** values your privacy and **does not collect, store on external servers, transmit, or share any personal information.**

### 1. Information Collection and Storage
- The app provides no user accounts, sign-in, or cloud sync.
- Savings records you enter (account label, amounts, interest rate, start date, maturity date) are stored **strictly on your device**:
  - Android: App-private Preferences DataStore (excluded from cloud backup and device transfer via backup/data extraction rules, `allowBackup="false"`).
  - iOS: Backup-excluded protected file inside the on-device App Group container (`group.com.hvboq.savingswidget`), shared strictly between the app and its WidgetKit extension (including automatic migration of legacy `UserDefaults` data).
- No user-entered data is transmitted off your device or accessible to the developer.

### 2. Third-Party SDKs, Analytics, and Tracking
- The app contains no advertising, analytics, telemetry, crash-reporting, or tracking SDKs.
- It performs no network tracking (`NSPrivacyTracking = false`) and collects no personal data types.

### 3. Data Retention and Deletion
- You can delete individual savings entries inside the app at any time.
- Clearing app storage or uninstalling the app permanently removes all locally stored data.

### 4. Contact
- Privacy inquiries: `<YOUR_SUPPORT_EMAIL>` or https://github.com/vaporlocomotive-dev/savings-widget
