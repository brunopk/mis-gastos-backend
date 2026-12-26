# Troubleshooting

This guide covers common problems when running the Mis Gastos backend locally.

## The API does not start

1. Confirm that dependencies are installed with `yarn install`.
2. Check that the values in `config.yaml` match your local environment.
3. Make sure the port used by the API is not already in use by another process.
4. Read the first error in the terminal output, as later errors often follow from it.

## Database connection errors

1. Confirm that the database service is running.
2. Check the host, port, database name and credentials in your configuration.
3. If you use Docker, confirm that the containers can reach each other on the same network.
4. Try connecting with a database client using the same settings to separate network problems from application problems.

## Requests fail in the web app

1. Confirm that the backend is running and reachable from the browser.
2. Check that the web app points to the correct API address.
3. Open the browser developer tools and note the status code and response body.
4. Check the backend logs at the same time, since they usually show the failing route or query.

## Reporting a problem

If the problem continues, open an issue with the command you ran, the full error message, your operating system, and the relevant part of your configuration with secrets removed.
