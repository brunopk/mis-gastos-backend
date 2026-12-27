# Frequently Asked Questions

## What is mis-gastos-backend?

It is the REST API for the mis-gastos-web application. This repository contains the backend service, its configuration, SQL material, and a Dockerfile.

## Where should I start?

Read `README.md` first, then check `package.json` for the available scripts. Review `config.yaml` before running the service so that local settings match your environment.

## How do I run it locally?

Install dependencies with the package manager used by the repository, configure the service for your local database and environment, and start it with the script listed in `package.json`. The `run.sh` script and `Dockerfile` show the container based route used by the project.

## Why can the web application not reach the API?

Confirm that the backend is running, that the web application points at the correct host and port, and that any required database service is available. Check browser and server logs for CORS, authentication, and connection errors before changing code.

## How should configuration and secrets be handled?

Keep environment specific values and secrets out of committed files. Use local configuration or your deployment secret store, and remove credentials, tokens, and private expense data from logs before sharing them.

## Where is the database material?

SQL files live in the `sql` directory. Review them before applying changes to a database that contains real data, and take a backup first.

## How should I report a problem?

Search existing issues before opening a new one. Include your operating system, Node.js version, the exact command, relevant configuration with secrets removed, the error output, and the result you expected.
