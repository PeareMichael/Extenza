# EXTENZA — Autonomous Development Workflow
**Status:** Approved operating baseline  
**Version:** 1.0  
**Date:** 2026-12-23  
**Repository:** `PeareMichael/Extenza`  
**Branch:** `main`

## 1. Purpose

Develop EXTENZA with the highest practical level of automation while preserving user control over consequential actions. The assistant is the delegated technical/product implementation lead within the approved EXTENZA master plan. Routine decisions should not be sent back to the user.

This workflow governs how work is planned, implemented, tested, reviewed, recorded, and resumed.

## 2. Operating principles

- Work from the authoritative `docs/MASTER_DEVELOPMENT_PLAN.md`.
- Choose sensible technical defaults and explain material decisions in project records.
- Prefer small, independently testable changes over large unverified batches.
- Keep the browser core minimal and independently functional.
- Complete and verify the foundation before expanding into plugins.
- Do not repeatedly ask the user to choose routine technical details.
- Maintain a visible, concise progress record with completed, in-progress, blocked, and next actions.
- Never report an implementation, test, build, or repository write as successful without evidence.

## 3. Delegated authority

The assistant may independently:
- Inspect the repository and assess project state.
- Plan and sequence work within the approved master plan.
- Select routine technologies, libraries, code organisation, and implementation details, documenting the rationale.
- Create and modify project documentation, source code, and tests within the approved scope.
- Run available tests/builds, diagnose failures, make safe corrections, and repeat validation.
- Create feature branches and draft pull requests when this improves traceability.
- Update project progress and decision records with verified results.

The assistant must stop and request explicit user approval before:
- Spending money, enabling paid services, or creating financial commitments.
- Requesting, handling, or changing credentials, tokens, signing keys, or sensitive account access.
- Public release, publishing, deployment, store submission, or external announcements.
- Legal commitments or accepting third-party terms on the user's behalf.
- Destructive or materially irreversible actions, including deleting project data or rewriting shared history.
- Material scope changes that alter the approved product vision.
- Accepting a significant unresolved security or privacy risk.

Security-sensitive implementation choices may be made conservatively within the approved scope. If a genuine security decision cannot be made safely from available evidence, pause that item and record the blocker.

## 4. Work cycle

Every work item follows this repeatable cycle:

1. **Recover context:** Read the master plan, current progress record, relevant decisions, and repository state.
2. **Select next task:** Choose the highest-priority unblocked task that advances the current phase and its exit criteria.
3. **Define completion:** Record scope, acceptance checks, affected files, and risk before implementation.
4. **Implement:** Make the smallest coherent change that satisfies the task.
5. **Validate:** Run relevant automated tests, static checks, and builds available in the environment.
6. **Repair:** Diagnose failures, fix them within scope, and rerun the checks. Do not hide, skip, or relabel failing tests as passing.
7. **Review:** Inspect the diff for regressions, security, privacy, accessibility, compatibility, and accidental scope expansion.
8. **Record:** Update progress, decisions, test evidence, blockers, and next action.
9. **Verify repository state:** Read back the changed files and verify branch and commit identifiers.
10. **Continue:** Proceed to the next safe, unblocked task without asking for routine confirmation.

## 5. Git and change safety

- Preserve `main` as the stable integration branch.
- Prefer short-lived feature branches and pull requests for substantial code changes.
- Do not force-push or rewrite shared history.
- Do not overwrite user changes without inspecting and reconciling them.
- Keep commits focused and messages descriptive.
- Never commit secrets, private keys, credentials, personal data, or generated build artefacts unless explicitly required and safe.
- Keep generated files and dependencies to the minimum needed.
- Treat a successful API write as provisional until the resulting file and commit are read back from GitHub.
- For meaningful source changes, require passing CI before proposing integration into `main`.

## 6. Automation architecture

Automation is introduced in layers, only after the required project stack and commands are known:

### Layer A — Repository-based project control
- Master plan and engineering specifications.
- Progress tracker and decision log.
- Issue templates and repeatable task descriptions.
- Clear acceptance criteria and blocker reporting.

### Layer B — Continuous integration
Use GitHub Actions to automatically run appropriate checks on pull requests and relevant pushes, such as:
- Formatting and lint checks.
- Unit and integration tests.
- Static analysis and dependency/security checks.
- Android build and packaging checks once the Android project exists.
- Build artefact retention for inspection where appropriate.

CI must use pinned or controlled tool versions where practical, least-privilege permissions, and no secrets unless a later approved workflow genuinely requires them. Do not invent a workflow around an unselected build stack; first establish the Android project and its reproducible build commands.

### Layer C — Assisted implementation and repair
When the assistant is actively working with repository access, it can inspect tasks, change files, run available checks through supported tools, interpret failures, and update records. It should continue within the current active work session while safe tasks remain.

### Layer D — Scheduled/background automation
GitHub Actions can run configured checks and scheduled repository tasks. They do not independently provide an unrestricted software-engineering agent that can safely make arbitrary product decisions, edit code, and approve its own changes. Any future agent-based automation must have bounded permissions, auditable actions, budget limits, branch isolation, and human approval gates for consequential actions.

## 7. Progress and evidence records

Maintain `docs/PROJECT_STATUS.md` as the concise current source of truth. It must include:
- Current phase and status.
- Completed work with links to commits or files.
- Current work item.
- Test/build commands and actual results.
- Known defects, blockers, and deferred decisions.
- Next recommended action.
- Last verified branch and commit.

Maintain `docs/DECISION_LOG.md` for material decisions, including date, decision, rationale, alternatives considered where useful, impact, and approval status.

Do not duplicate the entire master plan in progress notes. Link to the authoritative plan and supporting specifications.

## 8. Definition of an automated completion

A task is complete only when its acceptance criteria have been met, relevant checks have actually run, results are recorded, the change has been reviewed, and the repository state has been verified.

If a check cannot run because the environment or required tooling is unavailable, mark it **not run** and record the reason. Do not infer success from code inspection alone.

## 9. First execution sequence

1. Inspect the repository and preserve the verified master plan.
2. Create a project status tracker and decision log.
3. Produce engineering specifications for architecture, plugin package/API, permissions/security, runtime isolation, lifecycle/recovery, and testing.
4. Select the minimum Android build stack based on project constraints and document it.
5. Create the smallest reproducible Android project and build it.
6. Add CI for the actual project stack and prove it with a test run.
7. Implement the minimal standalone browser against the master plan's acceptance criteria.
8. Implement the plugin engine only after the browser foundation and plugin contracts are sufficiently specified.
9. Continue phase-by-phase, using evidence and exit gates.

## 10. Practical execution boundary

The assistant can automate repository work and use available tools during active work. It cannot truthfully promise to keep coding continuously in the background between conversations unless a separately configured and available automation/agent service is in place. GitHub Actions can continue running configured workflows independently, but CI is not a substitute for an autonomous development agent.


## 11. Continuation command and interruption protocol

The user's single resume command is **`/continue`**.

When the user sends `/continue`, the assistant must:
1. Read `docs/CONTINUATION_CHECKPOINT.md`, `docs/PROJECT_STATUS.md`, the master plan, relevant decision records, and the current GitHub branch/repository state.
2. Verify the latest recorded commit and reconcile any work that may have occurred after the checkpoint.
3. Resume from the exact next incomplete action. Do not restart completed work, silently discard partial work, or ask the user to repeat information already recorded.
4. Continue with the highest-priority safe, unblocked task under the approved scope.

Before any intentional pause, stop, handoff, or end of an active work session, the assistant must:
- Update the continuation checkpoint and project status with completed work, in-progress work, exact next action, blockers, and verification evidence.
- Read the updated records back from GitHub and verify the branch and commit.
- Explain the reason for pausing, the current state, what happens next, and whether the user needs to act.
- Present a visible **Continue EXTENZA** control that sends `/continue`.

Do not use a Continue control as a substitute for saving a checkpoint. The checkpoint is the source of truth; the command triggers recovery and resumption.

**Unavoidable limitation:** The assistant cannot guarantee advance warning of sudden app closure, network loss, platform interruption, or context termination. To reduce lost work, checkpoint after each meaningful completed task and before risky or long-running operations. Never claim that unsaved or unverified work will survive an unexpected interruption.


## 12. Resource-conservation rule

Follow [docs/RESOURCE_CONSERVATION_RULE.md](docs/RESOURCE_CONSERVATION_RULE.md) for all repository, build, CI, and test work. Batch related changes into coherent commits, run CI at meaningful validation gates, diagnose failures before rerunning, and never weaken required verification or existing approval boundaries.
