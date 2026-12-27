# Local development

This guide collects the day to day commands for working on the API locally. See the README for the first time setup.

## Daily workflow

1. Start the database with `docker compose up -d`.
2. Install any new gems with `bundle install`.
3. Run pending migrations with `bin/rails db:migrate`.
4. Start the server with `bin/rails s`.

## Checking your changes

- Run the test suite before opening a pull request.
- Try the affected endpoints with a real request and check the response body as well as the status code.
- If you changed a migration, test it against a fresh database as well as your existing one.

## Common problems

- **Database connection refused**: confirm the database container is running and that your environment points at the local database.
- **Missing gems**: run `bundle install` again after pulling changes to the Gemfile.
- **Port already in use**: stop the other server or start Rails on a different port.

Keep local credentials out of commits. Use environment variables or ignored local config files for anything secret.
