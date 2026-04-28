# Enrollment Stress Test Guide

수강신청 API 서버를 로컬에서 실행하고, MySQL/Redis/Prometheus/Grafana/k6 기반으로 성능 테스트를 구성하기 위한 가이드입니다.

## 구성 개요

성능 테스트 환경은 다음 흐름으로 동작합니다.

1. Spring Boot 애플리케이션이 `local` profile로 실행된다.
2. 애플리케이션은 MySQL과 Redis에 연결하고, 테스트용 초기 데이터를 생성한다.
3. Actuator가 `/actuator/prometheus`로 JVM, HTTP, HikariCP 등 메트릭을 노출한다.
4. Prometheus가 `host.docker.internal:8080/actuator/prometheus`를 주기적으로 수집한다.
5. Grafana가 Prometheus datasource와 dashboard provisioning을 통해 지표를 시각화한다.
6. k6는 별도 Docker Compose profile로 실행하며, 결과를 InfluxDB로 전송하도록 설정되어 있다.

## 포트 정리

| 구분 | 서비스 | 기본 포트 | 설정 위치 | 설명 |
|------|--------|-----------|-----------|------|
| API 서버 | Spring Boot | `8080` | Spring Boot 기본값 | API, Swagger, Actuator 엔드포인트 |
| Database | MySQL | `3306` | `docker-compose.yml`, `MYSQL_PORT` | 애플리케이션 데이터 저장소 |
| Cache/Lock | Redis | `6379` | `docker-compose.yml`, `REDIS_PORT` | 분산 락, 대기열 처리 |
| Metrics | Prometheus | `9090` | `docker-compose.yml` | 애플리케이션 메트릭 수집 |
| Dashboard | Grafana | `3000` | `docker-compose.yml` | Prometheus 메트릭 대시보드 |
| Load Test | k6 | `6565` | `docker-compose.yml` | k6 실행 컨테이너 포트 |
| Load Test Result | InfluxDB | `8086` | `docker-compose.yml` | k6 결과 저장소 |

주요 URL:

| 항목 | URL |
|------|-----|
| API Base URL | `http://localhost:8080` |
| Swagger UI | `http://localhost:8080/swagger-ui.html` |
| Health Check | `http://localhost:8080/actuator/health` |
| Prometheus Metrics | `http://localhost:8080/actuator/prometheus` |
| Prometheus UI | `http://localhost:9090` |
| Grafana UI | `http://localhost:3000` |

## 애플리케이션 설정 흐름

### 1. 공통 설정

`src/main/resources/application.yml`은 모든 profile에 공통으로 적용된다.

- 애플리케이션 이름: `enrollment-stress-test`
- 기본 profile: `${SPRING_PROFILES_ACTIVE:local}`
- Actuator 노출 엔드포인트: `health`, `info`, `metrics`, `prometheus`
- Prometheus metrics export 활성화
- JWT 기본값
- Redis lock wait/lease time
- 수강신청 정책값

기본 profile이 `local`이므로 별도 환경 변수를 주지 않으면 `application-local.yml`이 함께 로딩된다.

### 2. Local profile 설정

`src/main/resources/application-local.yml`은 로컬 성능 테스트에 사용하는 기본 설정이다.

| 항목 | 기본값 |
|------|--------|
| MySQL host | `localhost` |
| MySQL port | `3306` |
| MySQL database | `enrollment_stress_test` |
| MySQL user | `enrollmentTest_user` |
| MySQL password | `enrollmentTest_password` |
| Redis host | `localhost` |
| Redis port | `6379` |
| JPA ddl-auto | `create-drop` |
| 초기 데이터 생성 | `enabled: true` |

초기 데이터 생성량:

| 데이터 | 수량 |
|--------|------|
| 학과 | `12` |
| 교수 | `100` |
| 강좌 | `500` |
| 학생 | `10000` |
| batch size | `1000` |

### 3. Prod profile 설정

`src/main/resources/application-prod.yml`은 운영형 profile 설정이다.

- MySQL, Redis 연결 정보는 환경 변수로 반드시 주입한다.
- JPA ddl-auto는 `validate`로 동작한다.
- SQL 로그는 비활성화되어 있다.

## 환경 변수

로컬에서는 별도 `.env` 파일이 없어도 기본값으로 실행 가능하다. 값을 바꾸고 싶으면 프로젝트 루트에 `.env`를 만들거나 shell 환경 변수로 주입한다.

| 변수 | 기본값 | 사용 위치 |
|------|--------|-----------|
| `SPRING_PROFILES_ACTIVE` | `local` | Spring profile |
| `MYSQL_HOST` | `localhost` | 애플리케이션 datasource |
| `MYSQL_PORT` | `3306` | 애플리케이션, Docker port |
| `MYSQL_DATABASE` | `enrollment_stress_test` | 애플리케이션, Docker MySQL |
| `MYSQL_USER` | `enrollmentTest_user` | 애플리케이션, Docker MySQL |
| `MYSQL_PASSWORD` | `enrollmentTest_password` | 애플리케이션, Docker MySQL |
| `MYSQL_ROOT_PASSWORD` | `root` | Docker MySQL |
| `REDIS_HOST` | `localhost` | 애플리케이션 Redis |
| `REDIS_PORT` | `6379` | 애플리케이션, Docker port |
| `JWT_SECRET` | development 기본값 | JWT 서명 키 |
| `JWT_EXPIRATION_MS` | `3600000` | JWT 만료 시간 |
| `REDIS_LOCK_WAIT_TIME` | `5` | Redis lock 대기 시간 |
| `REDIS_LOCK_LEASE_TIME` | `10` | Redis lock lease 시간 |
| `ENROLLMENT_QUEUE_TTL_HOURS` | `1` | 대기열 TTL |

예시:

```bash
SPRING_PROFILES_ACTIVE=local
MYSQL_PORT=3306
MYSQL_DATABASE=enrollment_stress_test
MYSQL_USER=enrollmentTest_user
MYSQL_PASSWORD=enrollmentTest_password
REDIS_PORT=6379
```

## 실행 순서

### 1. 인프라 실행

MySQL, Redis, Prometheus, Grafana를 실행한다.

```bash
docker compose up -d mysql redis prometheus grafana
```

컨테이너 이름:

| 서비스 | 컨테이너 이름 |
|--------|---------------|
| MySQL | `enrollment-test-mysql` |
| Redis | `enrollmentTest-redis` |
| Prometheus | `stress-test-prometheus` |
| Grafana | `stress-test-grafana` |

### 2. 애플리케이션 실행

```bash
./gradlew bootRun
```

애플리케이션이 실행되면 `application.yml`의 기본 profile 설정에 따라 `local` profile로 구동되고, `application-local.yml`의 datasource/redis/initializer 설정이 적용된다.

### 3. 메트릭 수집 확인

애플리케이션 실행 후 다음 주소에서 메트릭을 확인한다.

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/actuator/prometheus
```

Prometheus target은 `prometheus/prometheus.yml`에 정의되어 있다.

```yaml
scrape_configs:
  - job_name: spring-application
    metrics_path: /actuator/prometheus
    static_configs:
      - targets:
          - host.docker.internal:8080
```

Docker 컨테이너 내부에서 host의 Spring Boot 서버를 바라봐야 하므로 target은 `localhost:8080`이 아니라 `host.docker.internal:8080`을 사용한다.

### 4. Grafana 확인

Grafana는 `http://localhost:3000`에서 접근한다.

- anonymous access가 활성화되어 있다.
- 기본 datasource는 `Prometheus`이다.
- dashboard provisioning 경로는 `/etc/grafana/dashboards`이다.
- 로컬 파일 기준 dashboard 위치는 `grafana/dashboards/`이다.

## k6 성능 테스트

k6와 InfluxDB는 기본 실행 대상이 아니라 `k6` Docker Compose profile에 묶여 있다.

테스트 스크립트 위치:

```text
.k6/test.js
```

Compose 설정은 이 파일을 k6 컨테이너의 `/scripts/test.js`로 마운트하고 다음 명령을 실행한다.

```bash
k6 run /scripts/test.js
```

k6 실행:

```bash
docker compose --profile k6 up k6
```

k6 결과 출력 설정:

```text
K6_OUT=influxdb=http://influxdb:8086/k6
```

InfluxDB는 `k6` database를 사용하며, Compose profile 실행 시 k6와 함께 실행된다.

## 종료 및 초기화

컨테이너 중지:

```bash
docker compose down
```

볼륨까지 삭제해서 MySQL, Redis, Prometheus, Grafana 데이터를 초기화:

```bash
docker compose down -v
```

## 점검 체크리스트

성능 테스트 전 확인할 항목:

- Docker가 실행 중인지 확인한다.
- `docker compose up -d mysql redis prometheus grafana`가 성공했는지 확인한다.
- Spring Boot 애플리케이션이 `8080` 포트에서 실행 중인지 확인한다.
- `http://localhost:8080/actuator/prometheus`가 응답하는지 확인한다.
- Prometheus Targets 화면에서 `spring-application`이 `UP` 상태인지 확인한다.
- Grafana에서 Prometheus datasource와 dashboard가 로딩되는지 확인한다.
- k6 실행 전 `.k6/test.js`에 실제 부하 테스트 시나리오가 작성되어 있는지 확인한다.
