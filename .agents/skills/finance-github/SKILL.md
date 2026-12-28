---
name: finance-github
description: Prepare reviewed Finance Control Git commits, public GitHub changes, CI or release packages.
---

# finance-github

Read CONTRIBUTING.md, SECURITY.md and docs/release.md. Check status and outgoing commits, verify the vault and recovery files are ignored, and run Gitleaks across outgoing history and the current tracked content. Use a new branch and reviewable PR when changing existing public branches. Verify GitHub receipts and CI status before claiming publication or release. Never expose signing material.
