# EXTENZA — Decision Log

Record material project decisions here. The master plan remains authoritative; this log captures dated decisions and their rationale.

## 2026-12-23 — Establish autonomous development workflow

- **Decision:** Use an evidence-led, highly automated development workflow with delegated routine technical decisions.
- **Rationale:** Reduce repeated user input while preserving traceability, quality, and control over consequential actions.
- **Approved scope:** Repository inspection, planning, routine technical choices, documentation, in-scope implementation, testing, safe repair, and progress reporting.
- **Approval gates:** Spending, credentials/security-sensitive access, legal commitments, public release/deployment, destructive or materially irreversible actions, material scope changes, and significant unresolved security risks.
- **Automation approach:** Establish repository records first; configure CI only after the actual Android stack and build commands are selected; treat scheduled CI as distinct from an always-running autonomous coding agent.
- **Status:** Operating baseline recorded in `docs/AUTONOMOUS_DEVELOPMENT_WORKFLOW.md`.
