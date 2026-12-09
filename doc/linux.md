# Linux configuration

Mis Gastos Backend runs as a `systemd` service.

## Unit file

Create `/etc/systemd/system/mis-gastos-backend.service`:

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

- Replace `mis-gastos-backend-0.0.1.jar` with the corresponding JAR.
- `EnvironmentFile` points to the file described in the [Environment file](/doc/configuration.md#environment-file) section in [`/doc/configuration.md`](/doc/configuration.md).
