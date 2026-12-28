# AllRight 모바일 (Android)

현대 파츠 통합 ERP **AllRight**의 지점 현장 정비사용 Android 앱.
정비 현장에서 부품 바코드·QR을 스캔해 도착 입고와 출고를 바로 처리하고, 지점 재고와 발주를 확인한다.

- 사용자: 지점 소속 현장 정비사(`BRANCH` + 현장 근무 `MOBILE`). 본사·지점 사무직은 웹([allright-erp.com](https://allright-erp.com))을 쓴다
- 서버: Gateway 뒤의 MSA(User · Item · Inventory · Sales · Notification)
- 배포 서버: `https://api.allright-erp.com/`

## 목차

- [주요 기능](#주요-기능)
- [시연 영상](#시연-영상)
- [화면](#화면)
- [기술 스택](#기술-스택)
- [구조](#구조)
- [실행 방법](#실행-방법)
- [테스트](#테스트)
- [연동 API](#연동-api)
- [협업 규칙](#협업-규칙)

## 주요 기능

| 기능 | 화면 ID | 내용 |
|---|---|---|
| 로그인 | `AU-01`, `AU-02` | 사번 로그인, 첫 로그인 임시 비밀번호 변경, 로그인 상태 유지, 현장 정비사만 사용 |
| 홈 | `M-HOME` | 입고 대기 건수, 입고·출고 스캔, 최근 활동 3건, 알림 수, 오프라인 안내 |
| 입고 스캔 | `M-SCAN-IN` | 도착한 부품 바코드로 입고 대기 발주를 찾아 줄별 도착 수량·차이 사유로 도착 확정 |
| 출고 스캔 | `M-SCAN-OUT` | 부품 바코드로 지점 현재고 확인 후 수량·사용 사유·작업번호로 출고 등록 |
| 재고 | `M-INVENTORY` | 부족·없음·정상 탭, 부품명·코드 검색, 바코드로 부품 상세 열기, 최근 이동 5건 |
| 발주 | `M-ORDER`, `M-ORDER-LIST`, `M-ORDER-DETAIL` | 발주 요청(부품 검색·긴급도·도착 희망일), 상태별 현황, 상세와 요청 취소 |
| 내 작업 이력 | `M-WORKLOG` | 내가 한 입고·출고 이력, 검색·구분·기간(최대 365일), 작업 상세 |
| 알림 | `M-NOTI` | 발주 승인·재고 부족 알림, 읽음·모두 읽음, 누르면 발주 상세·재고 상세로 이동 |
| 마이 | `M-MY` | 내 정보, 최근 작업 5건, 비밀번호 변경, 로그인 기록, 로그아웃 |

스캔은 기기 안에서 EAN-13 · Code 128 · QR을 읽는다. 카메라 권한을 거절하거나 카메라가 없으면 수동 입력으로 넘어가고, 수동 입력은 대소문자와 하이픈을 맞추지 않아도 된다(`brkpadrr001` → `BRK-PAD-RR-001`). 하이픈 자리는 사용 중인 부품 목록으로 정해서, 사용 중지 부품은 하이픈까지 정확히 입력해야 찾는다.

## 시연 영상

권한별로 앱이 어떻게 동작하는지 보여 주는 영상. 원본은 [Google Drive 폴더](https://drive.google.com/drive/folders/1-KTud95Gx4CtCRgHYc97gY6UNMQgv6nW?usp=sharing)에 있다.

| 영상 | 내용 | 길이 | 원본 |
|---|---|:---:|:---:|
| 전체 | 아래 세 영상을 이은 전체 흐름 | 2:00 | [Drive](https://drive.google.com/file/d/1IXuj4HWz6Jkr3FWl8WzFI6WUO3OEd_r2/view) |
| 지점장 | 사무직 계정의 앱 로그인 제한과 웹 사용 안내 | 0:09 | [Drive](https://drive.google.com/file/d/1UOmY-8unD9hj8aqT9AdF-IzhzdJ2hYa7/view) |
| 신규 정비사 | 임시 비밀번호로 첫 로그인, 비밀번호 변경, 마이 | 0:21 | [Drive](https://drive.google.com/file/d/1YpIY9Se4jOi995qowC4_Zaxoe7-gvihJ/view) |
| 정비사 | 입고·출고 스캔, 재고 확인, 발주 요청, 알림, 작업 이력 | 1:24 | [Drive](https://drive.google.com/file/d/1fdIMSg7mTJc5j0Mf-4fcMZFT8KGM2jt4/view) |

### 전체

https://github.com/user-attachments/assets/3b892f8d-1808-4719-b9b8-5223b5de914f

### 지점장: 로그인 제한

https://github.com/user-attachments/assets/97b3e700-068d-43c2-88f5-e9ce6f8f17c0

### 신규 정비사: 첫 로그인

https://github.com/user-attachments/assets/fc16e71b-2c3c-4329-9bfc-4325ac4894d7

### 정비사: 입고부터 작업 이력까지

https://github.com/user-attachments/assets/b0f79799-dc8e-4aa9-8044-41764376dfa9

## 화면

배포 서버로 찍은 실기기(Galaxy S23) 화면. 현장 정비사의 하루 흐름 순서다.

| 로그인 | 홈 | 발주 요청 | 요청 확인 |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/01-login.jpg" width="200" alt="로그인: 사번·비밀번호, 로그인 상태 유지"> | <img src="docs/images/02-home.jpg" width="200" alt="홈: 인사 카드와 입고 대기, 입고·출고 스캔, 최근 활동"> | <img src="docs/images/03-order-request.jpg" width="200" alt="발주 요청: 받는 곳, 도착 희망일, 긴급도, 요청 부품"> | <img src="docs/images/04-order-confirm.jpg" width="200" alt="발주 요청 확인 창"> |

| 승인 알림 | 입고 바코드 스캔 | 도착 확인 | 도착 확정 |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/05-notification.jpg" width="200" alt="알림: 발주 승인 알림"> | <img src="docs/images/06-scan-in-camera.jpg" width="200" alt="입고 스캔: 카메라로 부품 바코드 인식"> | <img src="docs/images/07-arrival-check.jpg" width="200" alt="도착 확인: 발주 부품별 도착 수량"> | <img src="docs/images/08-arrival-done.jpg" width="200" alt="도착 확정 완료"> |

| 재고 바코드 스캔 | 재고 상세 | 출고 바코드 스캔 | 출고 확인 |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/09-inventory-scan.jpg" width="200" alt="재고 검색의 부품 스캔"> | <img src="docs/images/10-stock-detail.jpg" width="200" alt="재고 상세: 현재고와 최근 이동"> | <img src="docs/images/11-scan-out-camera.jpg" width="200" alt="출고 스캔: 카메라로 부품 바코드 인식"> | <img src="docs/images/12-outbound-check.jpg" width="200" alt="출고 확인: 수량, 현재고, 사용 사유"> |

| 출고 등록 | 내 작업 이력 | 마이 | 사무직 로그인 제한 |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/13-outbound-done.jpg" width="200" alt="출고 등록 완료"> | <img src="docs/images/14-worklog.jpg" width="200" alt="내 작업 이력: 날짜별 입고·출고"> | <img src="docs/images/15-my.jpg" width="200" alt="마이: 내 정보와 최근 작업"> | <img src="docs/images/16-login-blocked.jpg" width="200" alt="사무직 로그인 제한 안내"> |

## 기술 스택

| 분류 | 기술 | 고른 이유 |
|---|---|---|
| 언어·UI | Kotlin 2.2, Jetpack Compose (BOM 2026.02.01), Material 3 | 상태만 바꾸면 화면이 따라오는 선언형 UI. Android 공식 권장 |
| 구조 | MVVM + `StateFlow` (`ViewModel` + `UiState`) | 화면 회전에도 상태 유지, ViewModel만 따로 테스트 |
| 의존성 주입 | Hilt 2.60 | 저장소를 목업(Fake)과 서버(Remote)로 바꿔 끼우기(`@Binds`) |
| 서버 통신 | Retrofit 3 + kotlinx.serialization, OkHttp 5 | 인터셉터로 토큰을 붙이고, Authenticator로 401 때 한 번만 재발급 |
| 저장 | DataStore | "로그인 상태 유지"일 때만 토큰을 파일에 저장(백업 제외) |
| 화면 이동 | Navigation Compose 2.9 | 타입 있는 경로(`@Serializable`), 하단 탭별 상태 저장 |
| 스캔 | CameraX 1.7 + ML Kit 바코드(Play 서비스판) | 기기 안에서 인식, 모델이 Play 서비스에 있어 APK가 늘지 않음 |
| 테스트 | JUnit 4, kotlinx-coroutines-test, MockWebServer, Compose UI Test | 실제 응답 JSON으로 저장소 검증, 가짜 저장소로 ViewModel 검증 |
| 빌드 | AGP 9.5, Gradle 9.6, R8 | release는 라이브러리만 축소(앱 코드는 그대로), APK 54MB → 16MB |

minSdk 31(Android 12), targetSdk 37.

## 구조

```
app/src/main/java/com/allright/app
├── core/                공통
│   ├── network/         apiCall(실패를 ApiException으로), ErrorCode, NetworkModule, NetworkMonitor(오프라인)
│   │   └── auth/        AuthInterceptor, TokenAuthenticator, TokenStore, TokenSession
│   ├── designsystem/    AllRight 컴포넌트(버튼·배지·검색창·탭·다이얼로그·토스트)와 테마(색·글꼴)
│   └── model/           화면이 쓰는 모델(User, Stock, SalesOrder, Item, Notification …)
├── data/                서버와의 경계. 도메인별 Api + Repository(인터페이스) + Fake/Remote 구현
│   └── user/ item/ inventory/ salesorder/ notification/
├── feature/             화면. Screen(Compose) + ViewModel + UiState
│   └── auth/ splash/ home/ scan/ inventory/ order/ worklog/ notification/ my/
└── navigation/          AllRightApp(하단 탭·토스트), AllRightNavHost(경로), Route
```

**한 화면의 흐름** — 의존 방향은 `feature → data → core`. 화면은 Retrofit을 모르고 저장소 인터페이스만 본다.

```
XxxScreen (Compose)  ──이벤트──▶  XxxViewModel  ──▶  XxxRepository (인터페이스)
        ▲                            │                  ├─ FakeXxxRepository   (목업)
        └──── StateFlow<UiState> ◀───┘                  └─ RemoteXxxRepository → XxxApi(Retrofit) → apiCall { }
```

**토큰 인증**

```
요청 ─▶ AuthInterceptor: "Authorization: Bearer <access>" + 세션 번호(TokenSession)
     ◀─ 401
     ─▶ TokenAuthenticator(한 번에 하나):
          그 사이 로그아웃·다른 계정 로그인 → 다시 보내지 않음
          다른 요청이 이미 재발급 → 새 토큰으로 다시 보냄
          아니면 refresh 1번 → 새 access·refresh 저장 → 다시 보냄
          refresh도 401 → 토큰 지움 → 로그인 화면
```

**스캔**

```
CameraX Preview ──────────────▶ 미리보기(EMBEDDED)
CameraX ImageAnalysis(최신 프레임만) ─▶ ML Kit(EAN-13·Code 128·QR) ─▶ BarcodeDebouncer(같은 값 1초)
  ─▶ ViewModel ─▶ 부품 조회(원문 → 대문자·하이픈 형식 → 부품 코드 목록) ─▶ 입고 발주 찾기 / 출고 현재고 / 재고 상세
```

출고는 요청마다 작업 키(`Idempotency-Key`)를 붙이고, 응답을 받지 못하면 입력을 잠가 같은 내용으로만 다시 등록한다. 서버가 같은 키를 한 번만 처리해 재고가 두 번 빠지지 않는다.

## 실행 방법

### 준비물

- Android Studio(최신), Android SDK 37
- JDK: 터미널에서 `./gradlew`를 실행하려면 Java가 하나 있어야 한다(빌드에 쓸 JDK는 Gradle이 `gradle/gradle-daemon-jvm.properties`대로 자동으로 받는다). JDK가 없으면 Android Studio에 들어 있는 JDK를 쓴다
  ```bash
  # macOS. 다른 OS는 Android Studio 설치 폴더의 jbr
  export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
  ```
- Android 12(API 31) 이상 기기 또는 에뮬레이터
- 로컬 서버로 실행하려면 서버 레포 `infra`의 `local/docker-compose.yaml`로 Gateway(`8080`)까지 띄운다

### 로컬 서버 (debug)

debug 빌드는 `http://localhost:8080/`(Gateway)에 붙는다. 기기의 `localhost:8080`을 이 컴퓨터로 이어 준다.

```bash
adb reverse tcp:8080 tcp:8080
./gradlew installDebug
```

에뮬레이터와 USB로 연결한 폰 모두 같다. 기기가 여러 대면 `ANDROID_SERIAL=<기기 일련번호>`를 앞에 붙인다.

### 배포 서버 (release)

release 빌드는 `https://api.allright-erp.com/`에 붙고 debug 키로 서명한다. HTTPS만 허용한다.

```bash
./gradlew installRelease
```

### 서버 주소 바꾸기

빌드할 때 `allright.baseUrl`로 주소를 고른다(끝은 `/`). debug는 HTTP를 `localhost`와 `10.0.2.2`(에뮬레이터에서 본 이 컴퓨터)에만 허용하고, release는 HTTPS만 허용한다. 다른 컴퓨터의 HTTP 서버(예: `http://192.168.0.10:8080/`)는 막히므로 `adb reverse`로 `localhost`에 잇거나 HTTPS 주소를 쓴다.

```bash
./gradlew installDebug -Pallright.baseUrl=https://api.allright-erp.com/
```

debug와 release는 앱 ID가 같아 덮어 설치된다. 다른 서버용 빌드로 바꿔 설치하기 전에는 앱에서 **로그아웃**한다(이전 서버의 로그인 정보가 남지 않게).

### 테스트 계정

서버 시드의 지점 현장 정비사 계정으로 로그인한다. 계정과 비밀번호는 팀에 문의한다(이 문서에는 적지 않는다).

## 테스트

```bash
./gradlew testDebugUnitTest          # 단위 테스트
./gradlew connectedDebugAndroidTest  # 기기 테스트(기기·에뮬레이터 연결)
./gradlew lintDebug                  # lint
```

- 단위 테스트: ViewModel(가짜 저장소), 저장소(MockWebServer로 실제 응답·오류·401 재발급), 부품 코드·바코드 디바운서
- 기기 테스트: 탭 상태 정리(`NavControllerExtTest`), 수량 입력(`QuantityStepperTest`)
- 스캔 시험표: [`docs/images/scan-test-sheet.png`](docs/images/scan-test-sheet.png)를 모니터에 띄워 EAN-13 · Code 128 · QR 인식을 확인한다. ④⑤⑥ 바코드 숫자는 Item 서버에 등록된 3종만 조회되고, 나머지는 부품 코드로 조회된다

## 연동 API

모두 Gateway(`/api/v1/...`)를 거친다.

| 서비스 | API |
|---|---|
| User | `POST /user/auth/app/login`, `POST /user/auth/app/logout`, `POST /user/auth/initial-password`, `POST /user/auth/app/refresh`, `GET /user/users/me`, `PATCH /user/users/me/password`, `GET /user/users/me/login-histories` |
| Item | `GET /item/items/lookup?code=`, `GET /item/items` |
| Inventory | `GET /inventory/mobile/summary`, `GET /inventory/stocks`, `GET /inventory/stocks/summary`, `GET /inventory/stocks/{sku}/{warehouseCode}`, `GET /inventory/stocks/items/{sku}`, `GET /inventory/warehouses`, `GET /inventory/stock-movements/me`, `POST /inventory/field/outbound` |
| Sales | `GET /sales/sales-orders`, `GET /sales/sales-orders/summary`, `GET /sales/sales-orders/{soNumber}`, `POST /sales/sales-orders`, `POST /sales/sales-orders/{soNumber}/cancel`, `POST /sales/sales-orders/{soNumber}/receive` |
| Notification | `GET /notification/notifications`, `GET /notification/notifications/unread-count`, `PATCH /notification/notifications/{id}/read`, `PATCH /notification/notifications/read-all` |

서버 API 문서: [Swagger](https://api.allright-erp.com/swagger-ui/index.html)

## 협업 규칙

- 흐름: 이슈 → `dev`에서 브랜치 → 커밋 → `dev`로 PR → 머지(Create a merge commit) → 주기적으로 `dev` → `main` 릴리스 PR
- 브랜치: `type/이슈번호-동사-기능` (예: `feat/71-add-inventory-barcode-search`)
- 커밋: `type: 한국어 설명 (#이슈번호)` (예: `feat: 재고 검색에서 바코드로 부품 조회 추가 (#71)`)
  - type: `feat` `fix` `docs` `style` `refactor` `test` `chore` `ci` `build` `perf` `revert` `release`
- PR: `.github/pull_request_template.md` 양식, `dev` 대상은 `- #번호`, 릴리스(`dev` → `main`)는 `- closes #번호`
- 리뷰: CodeRabbit이 PR마다 자동 리뷰. 평소 사용에서 생기는 문제는 실패하는 테스트부터 써서 고친다
