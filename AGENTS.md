# Finance Control

Start by reading `Finance Control DB/START_HERE.md`, `PROJECT_CONTEXT.md`, `CURRENT_STATE.md`, `NEXT_TASK.md`, and `KNOWN_ISSUES.md`. Compare the notes with `git status --short --branch`, HEAD, and the affected code. The local vault is the project record. In a public checkout use `README.md`, `docs/roadmap.md`, and `docs/architecture.md` when the vault is absent.

Use the applicable project skills for context, Obsidian, architecture, security, testing, debugging, UI, GitHub, Space synchronization, and handoff. Their entry points are under `.agents/skills`. Update the vault and handoff before yielding, switching projects, or losing context.

The Android project is in `Finance Control`. Complete and verify one coherent change at a time. Test with synthetic data. Report actual build, device, CI, and security results. Amounts use signed integer minor units with currency-specific precision. Never sum balances across currencies or assume the direction or scale of a legacy record.

Keep the private vault, original working copy, credentials, signing files, statements, databases, and device captures with real data out of Git and Space publications. Verify the outgoing diff and history before publishing. Report concerns without reproducing secret values. Never rewrite public history or reset local work without permission.
