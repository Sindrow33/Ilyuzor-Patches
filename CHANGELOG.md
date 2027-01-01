# Changelog

## 0.3.6-dev.1

Signed experimental stability fix for ULives 1.14.6. All bridge data queries now use the app-native pooled SQLite driver; removes separate Android SQLite opening that correlated with native WAL SIGBUS failures. Preserves countdown sorting, diagnostics, pairing and signing key. Device runtime validation still required.
