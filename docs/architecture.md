# Architecture

The Android application is a single Gradle module with three source boundaries. The `ledger` package owns currency rules, transactions, calendar dates and reports. The `storage` package maps the ledger to Room and implements atomic writes and file formats. Compose screens call the Android lifecycle model, which serializes storage access. `security` owns the device key and backup envelope.

An account stores an ISO currency and opening balance. An entry has a stable UUID and an exact signed or unsigned minor-unit value as dictated by its type. Cross-currency transfers store the sent and received amounts explicitly. Transfers are recorded as one row with two account references. A refund points to an earlier expense. Room foreign keys and repository validation prevent the associated expense from disappearing or being changed in a way that invalidates refunds. Editing and restoring use transactions. Month and budget calculations use local calendar dates and never combine currencies.

Categories are user-entered labels, tags are sets, and a savings contribution is an independent planning record. A contribution does not alter an account balance. The current schema is Room version 1. Commit exported schemas and add a concrete migration test with every schema revision. The archived MAUI prototype has no established direction, scale or currency semantics, so importing its original database requires an explicit mapping.

The app currently loads a complete ledger snapshot after mutation and bounds import size. Measure startup and large ledgers before changing query or caching strategy.
