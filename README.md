# Payment API Demo

Java 21 · Spring Boot 4 · MyBatis · H2 기반 B2C 결제 및 주문 처리 REST API

## 1. 프로젝트 소개

실무에서 경험한 B2C 결제 및 주문 처리, 구매한도 검증, 다중 PG 공통 결제 모듈, 중복·지연 PG CALLBACK 문제를 독립적인 로컬 목업 프로젝트로 재구성했습니다. 회원 조회부터 결제 요청, 승인 결과 반영, 주문 생성까지 하나의 실행 가능한 백엔드로 구현하고, Swagger UI와 자동화 테스트로 검증할 수 있도록 구성했습니다.

| CASE | 내용 | 버전 |
| --- | --- | --- |
| CASE 02 | B2C 결제 API (구매한도 검증, 결제 요청, 주문 생성) | v1.0.0 |
| CASE 06 | 중복·지연 PG CALLBACK 처리 | v1.0.0 |
| CASE 05 | PG 비인증 결제 및 공통 API (PgRouter · PgComponent) | v1.1.0 |

- 실제 회사 소스, 운영 데이터, 실제 PG 결제 연동을 사용하지 않는 개인 포트폴리오용 프로젝트입니다.
- 프론트엔드 없이 Swagger UI로 전체 API를 시연할 수 있습니다.
- 별도의 DB 서버 설치 없이 H2 In-Memory DB로 실행할 수 있습니다.
- 자동화 테스트는 AI의 도움을 받아 작성한 소스를 바탕으로 구성했습니다. 구현과 검증 범위는 아래 내용을 참고해 주세요.

## 2. 기술 스택

| 구분 | 기술 |
| --- | --- |
| Language | Java 21 |
| Framework | Spring Boot 4.0.10, Spring MVC |
| Persistence | MyBatis Spring Boot Starter 4.0.1, Mapper XML |
| Database | H2 In-Memory |
| Build | Gradle Wrapper (Groovy DSL) |
| Validation | Jakarta Bean Validation |
| JSON | Jackson 3 |
| API Documentation | springdoc-openapi 3.0.3, Swagger UI |
| Test | JUnit 5, MockMvc, AssertJ |

## 3. 시스템 구조

```mermaid
flowchart TD
    Client[Swagger UI / REST Client] --> MC[MemberController]
    Client --> PC[PaymentController]
    Client --> OC[OrderController]
    MC --> MS[MemberService]
    PC --> VS[PaymentValidationService]
    PC --> PS[PaymentService]
    PC --> CS[PaymentCallbackService]
    PS --> VS
    PS --> PR[PgRouter]
    PR --> PGA[MockAPgComponent]
    PR --> PGB[MockBPgComponent]
    OC --> OS[OrderService]
    MS --> MM[MemberMapper]
    VS --> MM
    PS --> MM
    PS --> PM[PaymentMapper]
    CS --> MM
    CS --> PM
    OS --> OM[OrderMapper]
    MM --> DB[(H2 Database)]
    PM --> DB
    OM --> DB
    Init[MockDataInitializer] --> DB
    JSON[members.json] --> Init
```

### 결제 처리 시퀀스

```mermaid
sequenceDiagram
    participant C as API Client
    participant P as PaymentService
    participant D as H2 DB
    participant G as Mock PG / Client
    participant B as PaymentCallbackService
    C->>P: POST /api/payments (pg_type)
    P->>P: PgRouter로 PG Component 선택
    P->>D: 회원 행 잠금 및 중복·한도 검증
    P->>P: PgComponent 비인증 결제 요청
    P->>D: PAYMENT INSERT (WAIT, PG_TYPE)
    D-->>P: Commit
    P-->>C: PAYMENT_CREATED
    G->>B: POST /api/payments/callback (SUCCESS)
    B->>D: 회원 및 결제 행 잠금
    B->>D: WAIT 조건으로 결제 상태 변경
    B->>D: 주문 생성 및 회원 구매금액 갱신
    B->>D: CALLBACK 처리 이력 등록
    D-->>B: Commit
    B-->>G: ORDER_CREATED
    G->>B: 중복 또는 지연된 CALLBACK
    B->>D: 기존 결제 상태 확인 및 미반영 로그 등록
    B-->>G: ALREADY_PROCESSED 또는 CALLBACK_IGNORED
```

Mock PG는 별도 외부 서버가 아니라 클라이언트가 CALLBACK API를 호출하는 방식으로 모의 구현했습니다.

## 4. 주요 구현 내용

| 기능 | 구현 방식 |
| --- | --- |
| 회원 및 구매한도 조회 | MyBatis 조회, Entity와 Response DTO 분리 |
| 구매 정책 검증 | 회원 상태, 1회 한도, 월간 한도, 입력값 검증 |
| 결제 요청 | 결제 대기 상태 등록, 결제번호 및 장바구니 중복 검증 |
| 다중 PG 공통 결제 | `PgComponent` 인터페이스, PG사별 Component, `PgRouter` (Strategy Pattern) |
| 동시 결제 제어 | 회원 행 잠금(`SELECT FOR UPDATE`), WAIT 금액 합산 |
| CALLBACK 처리 | 결제번호와 금액 검증, WAIT 상태에서만 결과 반영 |
| 중복 주문 방지 | 상태 조건 및 DB UNIQUE 제약조건 |
| 데이터 정합성 | 결제 상태·주문·회원 사용금액·처리 이력의 트랜잭션 처리 |
| 실패 처리 | FAILED 상태 반영 후 대기금액 예약 해제 |
| 주문 조회 | 전체, 회원별, 단건 주문 및 결제 정보 조회 |

### 핵심 설계 A. 동시 결제 요청에 대한 구매한도 관리

회원 행을 잠근 트랜잭션 안에서 현재 결제 완료금액과 대기금액을 확인한 후 새 결제 요청을 등록합니다.

```text
실제 구매 가능금액 = 월간 구매한도 - 월간 사용금액 - 결제 대기금액
```

예를 들어 월간 잔여한도가 130,000원일 때 100,000원 결제 요청 두 건이 동시에 도착하면 한 건만 등록되는 것을 테스트합니다. 승인 시 대기금액은 실제 사용금액으로 전환되고 실패 시 예약에서 제외됩니다.

### 핵심 설계 B. 중복 및 지연 CALLBACK 방지

```sql
UPDATE PAYMENT
SET    PAYMENT_STATUS = #{status}
WHERE  PAYMENT_ID = #{paymentId}
AND    PAYMENT_STATUS = 'WAIT';
```

Service의 상태 검증과 DB UPDATE 조건을 함께 사용하여 이미 확정된 결제에 대한 일반 CALLBACK의 상태 변경을 차단합니다. 위 SQL은 핵심 조건만 발췌한 예시입니다.

| 수신 순서 | CALLBACK | 이전 상태 | 이후 상태 | 반영 |
| --- | --- | --- | --- | --- |
| 최초 승인 | SUCCESS | WAIT | SUCCESS | Y |
| 동일 CALLBACK | SUCCESS | SUCCESS | SUCCESS | N |
| 지연 실패 | FAILED | SUCCESS | SUCCESS | N |

`PAYMENT_CALLBACK_LOG`에 반영 여부와 상태 변경 전후를 기록합니다. 예상하지 못한 예외로 전체 트랜잭션이 롤백되면 해당 이력도 함께 롤백됩니다.

### 핵심 설계 C. 결제·주문 트랜잭션

정상 승인 시 결제 상태 변경, 주문 생성, 회원 월간 구매금액 갱신을 하나의 트랜잭션으로 묶었습니다. 어느 하나라도 실패하면 모두 롤백되도록 구성했습니다. 주문 테이블의 UNIQUE 제약조건으로 동일 결제 및 동일 회원·장바구니 그룹의 중복 주문 생성도 방지합니다.

### 핵심 설계 D. PG 비인증 결제 및 공통 API (CASE 05)

기존에는 `PaymentService`에서 PG사를 `MOCK_A`로 고정했습니다. CASE 05에서는 PG사별 처리를 Component로 분리하고, 결제 요청의 `pg_type`으로 PG사를 선택하도록 확장했습니다.

```text
PaymentService
    └── PgRouter                 pg_type → PgComponent 선택 (Strategy Pattern)
          ├── MockAPgComponent   가상 PG사 A (응답코드 0000)
          └── MockBPgComponent   가상 PG사 B (응답코드 OK / E_LIMIT, 1회 승인한도 50,000원)
```

| 구성 | 역할 |
| --- | --- |
| `PgComponent` | 공통 결제 처리 규격 (`pgType`, `pgName`, `requestPayment`) |
| `PgPaymentRequest` / `PgPaymentResult` | PG 공통 요청·응답. PG사 고유 응답코드는 `pgResultCode`로 보존 |
| `MockAPgComponent`, `MockBPgComponent` | PG사별 요청 처리 및 고유 응답을 공통 결과로 변환 |
| `PgRouter` | 등록된 모든 `PgComponent` Bean을 `pgType` 기준 Map으로 관리, 중복 `pgType`은 기동 시 오류 |

- 신규 PG사는 `PgComponent`를 구현한 Bean을 추가하는 것만으로 확장되며, `PaymentService`는 수정하지 않습니다.
- `pg_type` 미입력 시 기존과 동일하게 `MOCK_A`를 사용하므로 CASE 02·06의 API 호환성이 유지됩니다. 대소문자와 앞뒤 공백은 정규화합니다.
- 지원하지 않는 PG사는 회원 잠금 전에 `UNSUPPORTED_PG`로 거절하고, PG사가 거절하면 `PG_REJECTED`를 반환하며 결제 데이터를 등록하지 않습니다.
- CALLBACK 요청에 선택 항목 `pg_type`을 전달하면 결제 PG사와 일치하는지 검증하고, 다르면 `PG_TYPE_MISMATCH`로 미반영 이력을 남깁니다.

| 결과 코드 | 상황 |
| --- | --- |
| `UNSUPPORTED_PG` | 등록되지 않은 PG사 요청 |
| `PG_REJECTED` | PG사 자체 정책으로 결제 요청 거절 (예: MOCK_B 1회 승인한도 초과) |
| `PG_TYPE_MISMATCH` | 결제 PG사와 다른 PG사의 CALLBACK 수신 |

## 5. 데이터베이스 구조

```mermaid
erDiagram
    MEMBER ||--o{ PAYMENT : requests
    MEMBER ||--o{ ORDERS : owns
    PAYMENT ||--o| ORDERS : creates
    MEMBER {
        string MEMBER_ID PK
        string BUY_STATUS
        bigint LIMIT_ONCE
        bigint LIMIT_MONTHLY
        bigint MONTHLY_USED
    }
    PAYMENT {
        bigint PAYMENT_ID PK
        string MERCHANT_UID UK
        string MEMBER_ID FK
        string BASKET_GROUP_ID
        string PG_TYPE
        string TRANSACTION_ID
        bigint AMOUNT
        string PAYMENT_STATUS
    }
    ORDERS {
        bigint ORDER_ID PK
        bigint PAYMENT_ID FK,UK
        string MEMBER_ID FK
        string BASKET_GROUP_ID
        bigint ORDER_AMOUNT
        string ORDER_STATUS
    }
    PAYMENT_CALLBACK_LOG {
        bigint LOG_ID PK
        string MERCHANT_UID
        string TRANSACTION_ID
        string CALLBACK_STATUS
        bigint CALLBACK_AMOUNT
        string BEFORE_STATUS
        string AFTER_STATUS
        string APPLIED_YN
        string RESULT_MESSAGE
    }
```

CALLBACK 로그는 결제가 존재하지 않는 요청도 기록하기 위해 결제 테이블에 대한 FK를 두지 않습니다. 위 ERD는 주요 컬럼 중심의 논리 구조입니다.

### 결제 상태

```mermaid
stateDiagram-v2
    [*] --> WAIT: 결제 요청
    WAIT --> SUCCESS: 정상 승인
    WAIT --> FAILED: 승인 실패
```

`CANCELED`는 스키마에 정의되어 있지만 별도 취소 API는 현재 구현 범위에서 제외했습니다.

## 6. 프로젝트 실행

### 사전 준비

- JDK 21
- Git (저장소를 clone할 경우)
- 최초 Gradle 의존성 다운로드를 위한 인터넷 연결

별도 Gradle 또는 DB 서버 설치는 필요하지 않습니다.

Windows CMD에서 프로젝트 루트로 이동한 후 실행합니다. `C:\path\to\jdk-21`은 실제 설치 경로로 변경하세요.

```cmd
set "JAVA_HOME=C:\path\to\jdk-21"
set "PATH=%JAVA_HOME%\bin;%PATH%"
java -version
gradlew.bat clean bootRun --console=plain
```

macOS / Linux에서는 Java 21 환경에서 다음 명령을 실행합니다. 이 환경의 실제 실행 검증은 별도로 필요합니다.

```bash
./gradlew bootRun --console=plain
```

### 접속 주소

| 구분 | URL |
| --- | --- |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| H2 Console | http://localhost:8080/h2-console |

H2 Console 접속 설정:

| 항목 | 값 |
| --- | --- |
| Driver Class | `org.h2.Driver` |
| JDBC URL | `jdbc:h2:mem:paymentdb;DB_CLOSE_DELAY=-1` |
| User Name | `sa` |
| Password | 빈 문자열 |

서버 시작 시 `schema.sql`로 테이블을 생성하고 `mock/members.json`으로 회원 데이터를 초기화합니다. 서버 프로세스가 종료되면 인메모리 데이터는 사라집니다.

### 초기 테스트 회원

| 회원 ID | 상태 | 1회 한도 | 월간 한도 | 사용금액 | 잔여한도 |
| --- | --- | ---: | ---: | ---: | ---: |
| DEMO_MEMBER_01 | ACTIVE | 100,000 | 300,000 | 170,000 | 130,000 |
| DEMO_MEMBER_02 | BLOCKED | 100,000 | 300,000 | 0 | 300,000 |
| DEMO_MEMBER_03 | ACTIVE | 100,000 | 300,000 | 250,000 | 50,000 |

## 7. REST API

| Method | Endpoint | 설명 |
| --- | --- | --- |
| GET | `/api/members` | 회원 목록 |
| GET | `/api/members/{memberId}` | 회원 상세 |
| POST | `/api/payments/validate` | 구매 가능 여부 사전 검증 |
| GET | `/api/payments/pg-types` | 지원 PG사 목록 |
| POST | `/api/payments` | 결제 요청 등록 (선택적 `pg_type`) |
| GET | `/api/payments/{paymentId}` | 결제 상세 |
| POST | `/api/payments/callback` | Mock PG 승인·실패 결과 반영 |
| GET | `/api/orders` | 전체 주문 목록 (선택적 `member_id` 필터) |
| GET | `/api/orders/{orderId}` | 주문 상세 |

### Swagger 시연 순서

새로 시작한 서버에서 다음 순서로 실행합니다.

#### 1. 구매한도 검증 — POST /api/payments/validate

```json
{
    "member_id": "DEMO_MEMBER_01",
    "amount": 50000
}
```

기대 응답: `AVAILABLE`.

#### 2. 결제 요청 — POST /api/payments

```json
{
    "merchant_uid": "DEMO_B2C_0001",
    "member_id": "DEMO_MEMBER_01",
    "basket_group_id": "BASKET_001",
    "amount": 50000
}
```

기대 응답: `PAYMENT_CREATED`, `payment_status: WAIT`.

#### 3. 결제 승인 — POST /api/payments/callback

```json
{
    "merchant_uid": "DEMO_B2C_0001",
    "transaction_id": "MOCK_TX_001",
    "status": "SUCCESS",
    "amount": 50000
}
```

기대 응답: `ORDER_CREATED`, `payment_status: SUCCESS`.

#### 4. 중복 및 지연 CALLBACK

3번과 동일한 요청을 다시 실행하면 `ALREADY_PROCESSED`, 이후 `status`만 `FAILED`로 바꿔 호출하면 `CALLBACK_IGNORED`를 기대합니다. 결제 상태는 `SUCCESS`로 유지됩니다.

#### 5. 주문 및 회원 조회

- `GET /api/orders`: 50,000원 주문 1건
- `GET /api/members/DEMO_MEMBER_01`: `monthly_used: 220000`, `monthly_remain: 80000`
- H2 Console에서 `PAYMENT_CALLBACK_LOG`의 상태 및 반영 여부 확인

#### 6. PG사 선택 결제 (CASE 05)

`GET /api/payments/pg-types`로 지원 PG사(`MOCK_A`, `MOCK_B`)를 확인한 뒤 `pg_type`을 지정하여 결제를 요청합니다.

```json
{
    "merchant_uid": "DEMO_B2C_0002",
    "member_id": "DEMO_MEMBER_01",
    "basket_group_id": "BASKET_002",
    "amount": 30000,
    "pg_type": "MOCK_B"
}
```

기대 응답: `PAYMENT_CREATED`, `pg_type: MOCK_B`. 같은 요청에서 `pg_type`을 `MOCK_Z`로 바꾸면 `UNSUPPORTED_PG`, `amount`를 50,000원 초과로 바꾸면 MOCK_B 승인한도 초과로 `PG_REJECTED`를 기대합니다.

## 8. 자동화 테스트

| 테스트 클래스 | 범위 | 실행 케이스 |
| --- | --- | ---: |
| `PaymentIntegrationTest` | CASE 02, CASE 06 | 19 |
| `PgRoutingIntegrationTest` | CASE 05 | 8 |
| `PaymentApiDemoApplicationTests` | Spring Context 로딩 | 1 |

실제 성공 건수는 아래 명령으로 생성되는 테스트 리포트에서 확인할 수 있습니다.

```cmd
gradlew.bat test --tests "com.portfolio.payment.PaymentIntegrationTest" --console=plain
gradlew.bat test --tests "com.portfolio.payment.PgRoutingIntegrationTest" --console=plain
```

전체 테스트:

```cmd
gradlew.bat clean test --console=plain
```

테스트 리포트: `build/reports/tests/test/index.html`

| 검증 범위 | 기대 결과 |
| --- | --- |
| 구매 정책 및 경계값 | 정상, 구매 제한, 1회·월간 한도 일치 및 초과, 회원 없음 |
| 잘못된 요청값 | 0원·음수 요청 HTTP 400 |
| 회원 API | 목록 및 단건 조회, 미존재 회원 HTTP 404 |
| 정상 결제 흐름 | 결제 승인, 주문 생성, 회원 사용금액 갱신 |
| 중복 결제 | 동일 요청번호 및 장바구니 중복 차단 |
| 결제 실패 | 대기금액 예약 해제 및 재결제 가능 |
| 잘못된 CALLBACK | 금액 불일치 및 결제 정보 없음 처리 |
| 순차 중복·지연 CALLBACK | 기존 SUCCESS 유지, 주문 중복 방지 |
| 동시 결제 요청 2건 | 1건 등록, 1건 월간 한도 초과 차단 |
| 동시 CALLBACK 8건 | 승인 반영 1건, 중복 7건, 주문 1건, 로그 8건 |
| 트랜잭션 롤백 | 회원 사용금액 갱신 실패 시 결제 WAIT 유지, 주문 0건, 재호출 검증 |
| PG 라우팅 (CASE 05) | Component 자동 등록, 대소문자 정규화, 미입력 시 MOCK_A, PG 목록 API |
| MOCK_B 결제 (CASE 05) | MOCK_B 결제 요청 → MOCK_B CALLBACK → 주문 생성 |
| PG 오류 (CASE 05) | 미지원 PG `UNSUPPORTED_PG`, MOCK_B 한도 초과 `PG_REJECTED`, CALLBACK `PG_TYPE_MISMATCH` |
| PG 확장성 (CASE 05) | Component 추가만으로 신규 PG 라우팅, 중복 `pgType` 등록 시 오류 |

테스트는 개발 DB와 다른 `payment_test_db`를 사용하며, 테스트마다 동일한 회원 데이터를 초기화합니다. 동시성 테스트는 실제 Service 트랜잭션을 별도 스레드에서 호출하며, MockMvc 테스트는 HTTP 요청 처리 및 DB 연동을 검증합니다. 이 테스트의 결과는 H2 기반 목업 환경에 한정됩니다.

## 9. 실행 화면

### Swagger API 목록

![Swagger API 목록](docs/01_swagger_api_list.png)

### 정상 결제 및 주문 생성

![결제 승인 및 주문 생성](docs/04_payment_success.png)

### 지연 CALLBACK 차단

![지연 CALLBACK 차단](docs/06_delayed_callback.png)

### PG사별 결제 분기 (CASE 05)

`pg_type`을 `MOCK_B`로 지정하면 Mock PG B Component로 라우팅되고, Mock PG B의 1회 승인한도(50,000원)를 넘는 요청은 `PG_REJECTED`로 거절됩니다.

![MOCK_B 승인한도 초과 거절](docs/14_pg_rejected.png)

### JUnit 테스트 결과

![JUnit 전체 테스트 28건](docs/10_junit_test_summary.png)

### 그 외 실행 증빙

| 화면 | 링크 |
| --- | --- |
| 구매한도 검증 | [02_payment_validation.png](docs/02_payment_validation.png) |
| 결제 요청 등록 | [03_payment_request.png](docs/03_payment_request.png) |
| 중복 CALLBACK 차단 | [05_duplicate_callback.png](docs/05_duplicate_callback.png) |
| 주문 목록 조회 | [07_order_list.png](docs/07_order_list.png) |
| H2 CALLBACK 이력 | [08_callback_log.png](docs/08_callback_log.png), [09_callback_log.png](docs/09_callback_log.png) |
| 지원 PG사 목록 조회 (CASE 05) | [13_pg_types.png](docs/13_pg_types.png) |
| JUnit 구매한도 검증 케이스 상세 (7건) | [11_junit_test_detail.png](docs/11_junit_test_detail.png) |
| JUnit PG 라우팅 테스트 상세 (8건) | [12_junit_pg_routing.png](docs/12_junit_pg_routing.png) |

## 10. 프로젝트 구조

```text
payment-api-demo/
├── docs/                          # 실행 증빙 이미지
├── gradle/wrapper/                # Gradle Wrapper 설정 및 JAR
├── src/
│   ├── main/
│   │   ├── java/com/portfolio/payment/
│   │   │   ├── config/            # 초기 데이터, OpenAPI 설정
│   │   │   ├── controller/        # REST API
│   │   │   ├── dto/               # 요청 및 응답
│   │   │   ├── entity/            # DB 매핑 객체
│   │   │   ├── mapper/            # MyBatis 인터페이스
│   │   │   ├── pg/                # PG 공통 규격, PG사별 Component, PgRouter
│   │   │   └── service/           # 업무 로직 및 트랜잭션
│   │   └── resources/
│   │       ├── mapper/            # MyBatis XML
│   │       ├── mock/members.json
│   │       ├── application.properties
│   │       └── schema.sql
│   └── test/java/com/portfolio/payment/
│       ├── PaymentIntegrationTest.java
│       └── PgRoutingIntegrationTest.java
├── build.gradle
├── settings.gradle
├── gradlew
├── gradlew.bat
└── README.md
```

## 11. 구현 범위 및 향후 개선

현재 프로젝트는 로컬 데모 환경에서 구매 정책과 결제 상태 관리, 트랜잭션 정합성을 설명하는 데 목적이 있습니다. 운영용 결제 시스템으로 바로 사용할 수 없습니다.

- 실제 PG 인증, 서명 검증, 서버 간 승인 확인 및 정산 대사 미구현
- Mock PG Component는 외부 통신 없이 응답을 모의하며, 실제 PG API 호출·타임아웃·재시도 정책 미구현
- PG별 거래번호 유일성 관리 및 PG사별 CALLBACK 규격 변환 미구현
- 결제 대기 만료, 결제 취소, 월 변경 시 구매한도 집계 정책 미구현
- 인증·인가 및 목록 페이징 미구현; Swagger와 H2 Console은 로컬 테스트용
- DB 예외 시 독립적인 실패 감사 로그 및 재처리 정책 추가 필요
- 결제 성공 후 로컬 DB 반영이 실패하는 실제 PG 환경의 보상·재처리 및 대사 정책 별도 필요

