# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

Java 21 + Maven, Spring Boot. MariaDB is required (see `doc/db.md`).

- SQL:
  - Schema: `sql/v2/create_db.sql`
  - Test data: `sql/v2/test_data_*.sql`
  - `sql/v1` is legacy
- Run locally: `SPRING_PROFILES_ACTIVE=local mvn spring-boot:run`
  - Do NOT define `DB_JDBC_URL`, `DB_USER` or `DB_PASS` locally
  - `application-local.yaml` already sets them
- Build JAR: `mvn package`
- Lint: `mvn checkstyle:check` (config in `checkstyle.xml`)
- Tests:
  - All: `mvn test`
  - Single test: `mvn test -Dtest=ClassName#method`
- Python import script: `scripts/import_spends_from_csv.py`
  - Authenticates with the admin client-credentials JWT

Configuration:

- Files: `application.yaml`, `application-local.yaml`, `application-prod.yaml`
- Required env vars (Google OAuth, Firebase, admin JWT, etc.) are listed in README.md

## Architecture

Package root: `com.bruno.misgastos`.

- Layers: `controllers` → `services` → `respositories` → `entities`
  - `services` are an interface plus an `*Impl`
  - `respositories` (sic) are Spring Data JPA
- `dto`: API payloads
- `CustomExceptionHandler`: maps `ApiException` subclasses and `ErrorCode` to `ErrorDto`

### Components

- **Security** (`config/SecurityConfig`, see `doc/security.md`): two OAuth2 flows
  - Authorization Code with Google:
    - Used by the web frontend
    - Obtains Google API tokens on behalf of the user, stored in `GoogleAuthToken`
    - Only `GOOGLE_AUTHORIZED_ACCOUNT` is allowed
  - Client Credentials JWT:
    - Endpoint `/oauth2/token` (Spring Authorization Server)
    - Used for server-to-server calls and scripts
- **Google integration**:
  - `services/google/*`: Tasks, Gmail, Firebase push
  - `rest/google/GoogleTasksApiRestClient`: raw REST client using `dto/rest/google/tasks` DTOs
- **Scheduled tasks** (WIP, `TaskController` is in progress):
  - `task_config` rows in the DB define the tasks
  - The `TaskConfig` bean builds a `ThreadPoolTaskExecutor` and a `TaskScheduler`
  - `utils/TaskDispatcher.initializeTasks` schedules every configured task at startup
  - Each task type is a Spring `@Component` implementing `tasks/TaskRunner`
    - `validate(task)` runs first, then the transactional `execute(task)`
    - Resolved by bean name, e.g. `"RecurrentSpendTask"` → `RecurrentSpendTaskRunnerImpl`
  - Each execution is recorded as a `Task` entity
  - Executor pool sizes come from `mis-gastos.scheduling.*` properties
  - `taskScheduler` pool size is hardcoded to 1
- **Domain**:
  - Spends and incomes are categorized by account → category/subcategory/group/income type
  - Many-to-many `*_account` tables scope which categories apply to which account
  - `AutocompleteService` serves option lists for the frontend ([mis-gastos-web](https://github.com/brunopk/mis-gastos-web))
- **Observability**:
  - Flow: logstash JSON logging → Alloy → Loki → Grafana
  - Docs: `doc/alloy.md`, `doc/loki.md`
  - Dashboards: `grafana/`

## Notes

- README mentions OpenSpec skills
  - `openspec init` installs them into `.claude`
  - Not currently checked in
- `doc/development.md` references `FcmService`, which has been renamed to `FirebaseService`
