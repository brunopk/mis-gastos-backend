# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

Java 21 + Maven, Spring Boot. MariaDB required (see `doc/db.md`; schema in `sql/v2/create_db.sql`, test data in `sql/v2/test_data_*.sql`; `sql/v1` is legacy).

- Run locally: `SPRING_PROFILES_ACTIVE=local mvn spring-boot:run` (do NOT define `DB_JDBC_URL`/`DB_USER`/`DB_PASS` locally; `application-local.yaml` sets them)
- Build JAR: `mvn package`
- Lint: `mvn checkstyle:check` (config in `checkstyle.xml`)
- Tests: `mvn test`; single test: `mvn test -Dtest=ClassName#method`
- Python import script: `scripts/import_spends_from_csv.py` (authenticates with the admin client-credentials JWT)

Configuration is split across `application.yaml`, `application-local.yaml`, `application-prod.yaml`; required env vars (Google OAuth, Firebase, admin JWT, etc.) are listed in README.md.

## Architecture

Package root: `com.bruno.misgastos`. Layered: `controllers` → `services` (interface + `*Impl`) → `respositories` (sic, Spring Data JPA) → `entities`; `dto` for API payloads; `CustomExceptionHandler` maps `ApiException` subclasses/`ErrorCode` to `ErrorDto`.

- **Security** (`config/SecurityConfig`, see `doc/security.md`): two OAuth2 flows. Authorization Code with Google (for the web frontend and to obtain Google API tokens on behalf of the user, stored in `GoogleAuthToken`; only `GOOGLE_AUTHORIZED_ACCOUNT` is allowed) and Client Credentials JWT (`/oauth2/token`, Spring Authorization Server) for server-to-server/scripts.
- **Google integration**: `services/google/*` (Tasks, Gmail, Firebase push) and `rest/google/GoogleTasksApiRestClient` (raw REST client with `dto/rest/google/tasks` DTOs).
- **Scheduled tasks** (WIP, `TaskController` is in progress): `task_config` rows in the DB define tasks; `TaskConfig` bean builds a `ThreadPoolTaskExecutor` and a `TaskScheduler`, then `utils/TaskDispatcher.initializeTasks` schedules every configured task at startup. Each task type is a Spring `@Component` implementing `tasks/TaskRunner` (`validate(task)` then transactional `execute(task)`), resolved by bean name (e.g. `"RecurrentSpendTask"` → `RecurrentSpendTaskRunnerImpl`). Each execution is recorded as a `Task` entity. Pool sizes come from `mis-gastos.scheduling.*` properties. Note `taskScheduler` pool size is hardcoded to 1.
- **Domain**: spends/incomes categorized by account → category/subcategory/group/income type, with many-to-many `*_account` tables scoping which categories apply to which account. `AutocompleteService` serves option lists for the frontend ([mis-gastos-web](https://github.com/brunopk/mis-gastos-web)).
- **Observability**: logstash JSON logging → Alloy → Loki → Grafana (`doc/alloy.md`, `doc/loki.md`, `grafana/` dashboards).

## Notes

- README mentions OpenSpec skills (`openspec init` installs them into `.claude`); not currently checked in.
- `doc/development.md` references `FcmService`, which has been renamed to `FirebaseService`.
