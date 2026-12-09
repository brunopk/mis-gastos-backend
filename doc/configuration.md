# Configuration

Configuration is split across three property files:

- [`application.yaml`](/src/main/resources/application.yaml): base configuration
- [`application-local.yaml`](/src/main/resources/application-local.yaml): overrides for the **local** environment
- [`application-prod.yaml`](/src/main/resources/application-prod.yaml): overrides for the **production** environment

Environment-specific properties are overridden through Spring profiles.

## Environment variables

Some properties reference **environment variables**. They must be defined before starting the application.

| Variable                               | Description                                                                                                                                                                                                                                               |
|----------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `DB_JDBC_URL`                          | MariaDB JDBC URL. Must follow: `jdbc:mariadb://<HOSTNAME>:3306/<DATABASE>?serverTimezone=UTC`. For local development, this variable **must not** be defined because it is already configured in `application-local.yaml`.                                 |
| `DB_USER`                              | MariaDB username. Should use a **new dedicated** MariaDB user. Refer to [`/doc/db.md`](/doc/db.md). For local development, this variable **must not** be defined.                                                                                         |
| `DB_PASS`                              | MariaDB password for `DB_USER`. For local development, this variable **must not** be defined.                                                                                                                                                             |
| `GOOGLE_CLIENT_ID`                     | Google OAuth client ID used to access Google APIs (for example Google Tasks and Gmail) on behalf of the user. See [Google credentials configuration](/doc/google.md#google-credentials-configuration).                                                    |
| `GOOGLE_CLIENT_SECRET`                 | Google OAuth client secret associated with `GOOGLE_CLIENT_ID`. See [Google credentials configuration](/doc/google.md#google-credentials-configuration).                                                                                                   |
| `GOOGLE_AUTHORIZED_ACCOUNT`            | Google email account authorized to perform actions on Mis Gastos Backend.                                                                                                                                                                                 |
| `GOOGLE_FIREBASE_SERVICE_ACCOUNT_JSON` | Path to the Firebase service account JSON file used for push notifications. Refer to [Push notifications with Firebase](/doc/google.md#push-notifications-with-firebase).                                                                                 |
| `GOOGLE_TASKS_TASK_LIST_ID`            | Used in [`RecurrentSpendTaskRunnerImpl.java`](/src/main/java/com/bruno/misgastos/tasks/RecurrentSpendTaskRunnerImpl.java). It can be obtained from `http://localhost:8080/google/tasks/task-lists` (replace `localhost` with the corresponding hostname). |
| `MIS_GASTOS_ADMIN_JWT_CLIENT_ID`       | Client ID for the *admin* user used by [scripts](/scripts). Uses the [Client Credentials flow](/doc/security.md#client-credentials-flow).                                                                                                                 |
| `MIS_GASTOS_ADMIN_JWT_CLIENT_SECRET`   | Client secret associated with `MIS_GASTOS_ADMIN_JWT_CLIENT_ID`. Uses the [Client Credentials flow](/doc/security.md#client-credentials-flow).                                                                                                             |
| `MIS_GASTOS_SUCCESS_AUTH_URL`          | URL used to redirect users after a successful authentication. Typically points to [Mis Gastos Web](https://github.com/brunopk/mis-gastos-web). `http://localhost:5173/` is the default value for the local environment.                                   |


In production, it is recommended to define the variables in `/root/mis-gastos-backend.env`:

```dotenv
SPRING_PROFILES_ACTIVE=prod
DB_JDBC_URL=jdbc:mariadb://<HOSTNAME>:3306/<DATABASE>?serverTimezone=UTC
DB_USER=root
DB_PASS=root
GOOGLE_CLIENT_ID=123456-xxx.apps.googleusercontent.com
GOOGLE_CLIENT_SECRET=xxx
GOOGLE_AUTHORIZED_ACCOUNT=your_mail@gmail.com
GOOGLE_FIREBASE_SERVICE_ACCOUNT_JSON=/path/to/json
GOOGLE_TASKS_TASK_LIST_ID=xxx
MIS_GASTOS_ADMIN_JWT_CLIENT_ID=admin
MIS_GASTOS_ADMIN_JWT_CLIENT_SECRET=admin
MIS_GASTOS_SUCCESS_AUTH_URL=http://example.com
```

Replace each variable with the corresponding value.