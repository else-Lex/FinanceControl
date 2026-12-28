---
name: finance-architecture
description: Design or review Finance Control boundaries, models, schema versions and architectural decisions.
---

# finance-architecture

Read docs/architecture.md and the current ADR. Keep Money, dates, validation and balance calculations independent of Android; put Room entities and SQL in storage and Compose state in UI. A transfer has one ID and two effects. A refund links to an expense with the same account and category. For schema changes, preserve previous data, add a migration, commit the exported Room schema, and run a test against the previous version. Finish with an executable test and updated decision notes.
