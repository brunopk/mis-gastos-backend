# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

Java 21 + Maven, Spring Boot. MariaDB is required (see [`doc/db.md`](/doc/db.md)).

- SQL:
  - Schema: [`sql/v2/create_db.sql`](/sql/v2/create_db.sql)
  - Test data: `sql/v2/test_data_*.sql`
  - [`sql/v1`](/sql/v1) is legacy
- Run locally: `SPRING_PROFILES_ACTIVE=local mvn spring-boot:run`
  - Do NOT define `DB_JDBC_URL`, `DB_USER` or `DB_PASS` locally
  - [`application-local.yaml`](/src/main/resources/application-local.yaml) already sets them
- Build JAR: `mvn package`
- Lint: `mvn checkstyle:check` (config in [`checkstyle.xml`](/checkstyle.xml))
- Tests:
  - All: `mvn test`
  - Single test: `mvn test -Dtest=ClassName#method`

Configuration (Spring profiles, required env vars): see [`doc/configuration.md`](/doc/configuration.md)

## Architecture

Package root: `com.bruno.misgastos`. Request flow: `controllers` → `services` → `respositories` → `entities`.

- `controllers`: REST endpoints (Spend, Incomes, Main, Autocomplete, Google, Task)
- `services`: business logic, interface + `*Impl`
  - `services/google`: Google Tasks, Gmail, Firebase push and auth-token handling
- `respositories`: Spring Data JPA repositories, one per entity
- `entities`: JPA entities mapped to the tables in [`sql/v2/create_db.sql`](/sql/v2/create_db.sql)
- `dto`: API request/response records
  - `dto/rest/google/tasks`: DTOs for the Google Tasks REST API
- `config`: Spring configuration (security, tasks, Firebase, web MVC)
- `tasks`: Mis Gastos scheduled task runners (`TaskRunner` + implementations)
- `rest/`: raw REST clients (e.g. REST client for Google Tasks)
- `exceptions`: `ApiException` and subclasses
- `enums`: e.g. `ErrorCode`, `TaskType`
- `utils`: helpers (`DtoMapper`, `TaskDispatcher`, `EncryptionUtils`, `GoogleUtils`, `ThymeleafUtils`, `Constants`, `ErrorMessages`)

Root package: `Application`, `CustomExceptionHandler`, `OAuth2LoginSuccessHandler`

### Security

- Config: `config/SecurityConfig`
- Two OAuth2 flows, described in [`doc/security.md`](/doc/security.md):
  - Authorization Code with Google: [`doc/security.md`](/doc/security.md#authorization-code-flow)
  - Client Credentials JWT: [`doc/security.md`](/doc/security.md#client-credentials-flow)
- Google tokens obtained on behalf of the user are stored in `GoogleAuthToken`

### Google integration

- `services/google/*`: Tasks, Gmail, Firebase push
- `rest/google/GoogleTasksApiRestClient`: raw REST client using `dto/rest/google/tasks` DTOs

### Scheduled tasks (WIP, `TaskController` is in progress)

- Definition: `task_config` rows in the DB define the tasks
- Scheduling:
  - The `TaskConfig` bean builds a `ThreadPoolTaskExecutor` and a `TaskScheduler`
  - `utils/TaskDispatcher.initializeTasks` schedules every configured task at startup
  - Executor pool sizes come from `mis-gastos.scheduling.*` properties
  - `taskScheduler` pool size is hardcoded to 1
- Execution:
  - Each task type is a Spring `@Component` implementing `tasks/TaskRunner`
    - `validate(task)` runs first, then the transactional `execute(task)`
    - Resolved by bean name, e.g. `"RecurrentSpendTask"` → `RecurrentSpendTaskRunnerImpl`
  - Each execution is recorded as a `Task` entity

### Domain

- Spends and incomes are categorized by account → category/subcategory/group/income type
- Many-to-many `*_account` tables scope which categories apply to which account

## Code conventions

### Services and repositories

- Each service is an interface (`FooService`) plus an implementation (`FooServiceImpl`)
- Repositories are Spring Data JPA interfaces named `*SpringDataRepository`, e.g. `SpendSpringDataRepository`

### DTOs

- Entities are never exposed by the API; each maps to a DTO (`dto` package, `*Dto` records):
  - Attributes may differ. For example, `Spend` has `taskId` but `SpendDto` does not
  - DTOs hold the validation annotations and the snake_case JSON names (`@JsonProperty("category_id")`)
  - Mapping lives in `utils/DtoMapper` (e.g. `DtoMapper.mapSpendToSpendDTO`), called from the services
- DTOs for an external REST API go in `dto/rest/<provider>/<api>/` (e.g. `dto/rest/google/tasks`), mirroring the client in `rest/<provider>/`

### Error handling

- Errors are reported by throwing `ApiException` (a `RuntimeException` with an `HttpStatus` and an `ErrorCode`). `CustomExceptionHandler` (`@ControllerAdvice`) turns every exception into an `ErrorDto`:
  - Custom exceptions (`exceptions` package):
    - `ApiException`: base class. Used directly for most errors, e.g. `ENCRYPTION_ERROR`, `INVALID_TASK_CONFIG`
    - `ResourceNotFoundException(Class<?>)`: 404 with `RESOURCE_NOT_FOUND`
    - `RestClientException(url, status, body)`: failed call to an external REST API. 500 with `REST_CLIENT_EXCEPTION`, and the client only sees a generic message
  - Framework exceptions handled there as `BAD_REQUEST`:
    - `MethodArgumentNotValidException` (bean validation)
    - `HttpMessageNotReadableException`
    - `MissingServletRequestParameterException`
    - `NoResourceFoundException`
  - Any other exception becomes a generic `INTERNAL_SERVER_ERROR`
  - New error types go in the `ErrorCode` enum

### Scheduled tasks

- Each scheduled task type is a class implementing the `tasks/TaskRunner` interface, annotated as a Spring `@Component`:
  - The bean name must match the `class_name` column of its `task_config` row
  - Methods to implement:
    - `validate(Task task)`: checks the task configuration and throws `ApiException` if it is invalid
    - `execute(Task task)`: does the work, transactional

### Maven

Conventions in [`pom.xml`](/pom.xml):

- Declare every dependency twice:
  - In `dependencies`, without `<version>`
  - In `dependencyManagement`, with the version
  - Exception: test dependencies (e.g. `spring-boot-starter-test`) only go in `dependencies`
- Group dependencies with a comment, in the same order in both blocks:
  - `<!-- Spring -->`
  - `<!-- Database -->`
  - `<!-- Google -->`
  - `<!-- Other -->`
- Versions:
  - Spring Boot starters use the `${spring-boot-starter.version}` property
  - Spring Security artifacts use the `${spring-security.version}` property
  - Any other dependency has its version inline in `dependencyManagement`
- Checkstyle (`maven-checkstyle-plugin`) runs the `check` goal in the `verify` phase and fails on errors

### Documentation and other Markdown files

- Reference files and folders as a link whose text is the path in code format, e.g. [`doc/db.md`](/doc/db.md)
- List every new file in `doc/` in the "Additional information" section of [`README.md`](/README.md)
  - Format: ``Refer to [`/doc/file.md`](/doc/file.md) for more information about <generic topic>``
  - Keep the topic generic, e.g. `... about Linux configuration`
  - List in alphabetical order by file name.
- Use the terminology defined in [`doc/glossary.md`](/doc/glossary.md) in code, docs and specs.
- In docs and OpenSpec artifacts, keep lines to 120 characters or fewer. Split a longer line into
  sub-points when it lists several items or conditions; otherwise wrap it.
- In any markdown file (docs, specs, OpenSpec `tasks.md`, `design.md`), do not refer to another part of the project in
  plain text ("decision 4", "see Risks").
  - Correct examples:
    - `[decision 4](design.md#4-apply-a-config-in-two-steps-prepare_config-then-apply_prepared)`
    - ``refer to the [Environment file](/doc/configuration.md#environment-file) section in [`/doc/configuration.md`](/doc/configuration.md)``
  - Build the anchor from the heading: lowercase, spaces to hyphens, punctuation removed
  (backticks, colons, commas, slashes; hyphens and underscores stay).
  - Use the exact heading text as the link text, or a short label for it (e.g. `decision 4`)
  - Applies to all Markdown files

## GitHub issues

When updating an "In Progress" issue that tracks an OpenSpec change (not other issues), use this format:

```markdown
Title: OpenSpec <change-name> change

OpenSpec change in `openspec/changes/<change-name>/` (branch `<branch>`).

**Last change** (<YYYY-MM-DD>, commit <hash>): <what was done, briefly>.

**Next:** <what to do> (`<command>`).
```
