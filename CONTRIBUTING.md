# Contributing to mis-gastos-backend

Thank you for your interest in contributing. This repository contains the REST API used by the mis-gastos web application and can also run as a Home Assistant add-on.

## Before you start

- Search the existing issues and pull requests to check whether your idea or fix is already being discussed.
- For a large change, such as a new endpoint or a database schema change, open an issue first so the design can be agreed.
- Keep each pull request focused on one feature, fix, or documentation change.

## Setting up

1. Fork the repository and clone your fork.
2. Create a branch with a descriptive name, for example `feat/monthly-summary-endpoint` or `docs/fix-setup-steps`.
3. Install the dependencies with Yarn:

   ```bash
   yarn install
   ```

4. Copy or create the local configuration you need, following `config.yaml` and the README. Never commit real credentials, tokens, or a production database.
5. Start the development server:

   ```bash
   yarn dev
   ```

## Development guidelines

- The codebase is TypeScript running on Node.js with Express. Follow the existing structure under `src/` and keep route, service, and data access concerns separate where the current code does so.
- Run the linter and formatter before committing. The repository uses ESLint and Prettier, configured in `eslint.config.mjs` and `.prettierrc.json`.
- If you change the database schema, include the matching SQL under `sql/` and explain in your pull request how existing installations should migrate.
- If you add or change an endpoint, document the request and response shape in your pull request and update the README if the public API description changes.
- Keep the Home Assistant add-on working. If you change `config.yaml`, `run.sh`, or the `Dockerfile`, say how you tested the add-on build or startup.
- Do not commit secrets, personal expense data, or local database files.

## Submitting a pull request

1. Commit with a clear message, for example `feat: add monthly summary endpoint` or `docs: clarify local setup`.
2. Push your branch to your fork.
3. Open a pull request against the `main` branch of this repository.
4. Describe what changed, why it changed, and how you tested it, including any manual API calls you made.
5. Respond to review feedback by pushing further commits to the same branch.

## Reporting problems

When reporting a bug, include the endpoint or command that fails, the request you sent with any secrets removed, the response or error message, and your Node.js version. This makes the problem much easier to reproduce.
