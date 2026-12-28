---
name: finance-testing
description: Select and run reproducible Finance Control Android unit, lint, packaging, and device checks.
---

# finance-testing

Use the commands in docs/build-and-test.md. For financial changes run unit tests and the applicable encrypted Room device test. For device changes record the actual adb serial model and API, never a personal serial in public docs. Run the synthetic fixture for screenshots. Save the command, result and report location in the vault. Finish by distinguishing tests that ran from missing device or CI coverage.
