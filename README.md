# Mis Gastos Backend

## Requirements

- [Alloy](/doc/alloy.md)
- [Loki](/doc/loki.md)
- [Grafana](/doc/grafana.md)
- [MariaDB](/doc/db.md)
- Java 21 JRE
- Maven

<br>

> Maven and the JRE can be installed with [SdkMan!](https://sdkman.io/).
>
> The JRE can also be installed with the APT package manager.

## Installation

1. Generate the JAR file with Maven :
      ```bash
      mvn package   
      ```
   
      > By default, the JAR file is generated in the `target/` folder.
2. Create the `/root/mis-gastos-backend.env` file for environment variables : 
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
   
      Replace each variable with the corresponding value, refer to [`/doc/configuration.md`](/doc/configuration.md).
   
3. Create the `/etc/systemd/system/mis-gastos-backend.service` unit file for the Linux service : 
      ```unit
      [Unit]
      Description=Mis Gastos Backend server
   
      [Service]
      Type=simple
      ExecStart=java -jar /root/mis-gastos-backend-0.0.1.jar
      User=root
      Restart=on-failure
      RestartSec=2
      EnvironmentFile=/root/mis-gastos-backend.env
   
      [Install]
      WantedBy=multi-user.target
      ```
   
      Replace `mis-gastos-backend-0.0.1.jar` with the corresponding JAR.

## Configuration

Configuration is split across Spring property files, with environment variables required at startup.

Refer to [`/doc/configuration.md`](/doc/configuration.md) for the property files and the table of environment variables.

## Development

### Requirements

- [MariaDB](/doc/db.md)
- Java 21 JRE
- Maven

### Configuration

For **development**, the configuration file is [`application-local.yaml`](/src/main/resources/application-local.yaml).

> For local development, `DB_JDBC_URL`, `DB_USER`, and `DB_PASS`, **must not** be defined, since these values are already specified in `application-local.yaml`.

### Running Mis Gastos Backend

To start the server :
    
```bash
SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
```

Optionally, to run some Spring tasks that use Google Tasks, for instance to create tasks on Google to notify about spending, it is necessary to configure credentials as described in [this](doc/google.md) documentation.

To use Checkstyle for linting: 

```bash
mvn checkstyle:check
```

For more development tips, follow `doc/development.md`.

### OpenSpec

This project uses [OpenSpec](https://github.com/Fission-AI/OpenSpec/) for development, for more information refer to the [OpenSpec](/doc/development.md#openspec) section in [`/doc/development.md`](/doc/development.md).

For a comprehensive development guide including architecture, commands, testing, and linting, see [`CLAUDE.md`](CLAUDE.md).

## Additional information

- Refer to [`/doc/configuration.md`](/doc/configuration.md) for more information about property files and environment variables.
- Refer to [`/doc/security.md`](/doc/security.md) for more information about the authentication flows used by Mis Gastos Backend.
- Refer to [`/doc/tasks.md`](/doc/tasks.md) for more information about scheduled tasks.
- Refer to [`/doc/development.md`](/doc/development.md) for more development related information (OpenSpec, properties, etc.)

## Links

- [SdkMan!](https://sdkman.io/)
- [OAuth 2.0 and the Google OAuth Client Library for Java](https://developers.google.com/api-client-library/java/google-oauth-java-client/oauth2)
- [Google Tasks Java Quickstart](https://developers.google.com/workspace/tasks/quickstart/java)
- [Google API Client Libraries for Java](https://developers.google.com/api-client-library/java)
- [What is Systemctl? An In-Depth Overview](https://www.liquidweb.com/blog/what-is-systemctl-an-in-depth-overview/)
- [Fission-AI/OpenSpec/](https://github.com/Fission-AI/OpenSpec/)