# Mis gastos backend

Node.js backend for Mis gastos project. It's based on [Node JS Server](https://github.com/brunopk/nodejs-server) to run as a Home Assistant add-on.

TEST (REMOVE THIS)

## Development

### Development with HMR (hot module reloading)

```bash
yarn dev
```

### Changing the log level

The log level is set in `src/logging.ts`, where the Winston logger is created with `level: 'debug'`. To change it, edit that value and restart the application. For example, use `'info'` to show less detail, or keep `'debug'` while developing.

The available levels, from most to least severe, are `error`, `warn`, `info`, `http`, `verbose`, `debug` and `silly`. Messages at the selected level and at more severe levels are shown.

## Links

- [Express](https://expressjs.com).
- [Node JS Server](https://github.com/brunopk/nodejs-server).
- [Developing an add-on](https://developers.home-assistant.io/docs/add-ons).
