# EXTENZA — Resource-Conscious Development Rule

**Status:** Approved by the product owner  
**Date:** 2026-12-23  
**Applies to:** All EXTENZA development, GitHub repository operations, CI, builds, and tests

## Purpose

Conserve finite GitHub Actions/build minutes and avoid unnecessary repository writes and tool calls without weakening engineering quality, security, or verification.

## Required practices

1. **Batch GitHub saves.** Group related, ready changes and save them in one coherent multi-file Git commit wherever practical. Avoid repeated commits for intermediate edits or every small file change.
2. **Conserve Actions minutes.** Do not trigger builds or workflows after every small edit. Accumulate a coherent set of changes, inspect the combined diff, and run CI when the changes are ready for meaningful validation.
3. **Test strategically.** Choose the smallest relevant set of checks that provides reliable evidence for the changed area. Run broader validation at sensible integration and acceptance gates.
4. **Batch tool calls.** Read related files together, parallelise compatible independent reads, and avoid retrieving unchanged information repeatedly.
5. **Diagnose before rerunning.** After a failed workflow, inspect its logs, identify the actionable cause, make a targeted correction, and rerun only when the fix is ready. Do not repeatedly rerun unchanged code.
6. **Keep verification mandatory.** This rule does not authorise skipping necessary tests, security checks, acceptance criteria, or repository read-back. Never describe a deferred or unrun check as passing.
7. **Record deferred checks.** If a check is postponed to conserve resources, mark it **not run/deferred**, state why, and identify the validation point when it must be run.
8. **Respect approval gates.** Existing approval requirements for spending, paid services, credentials, public release/deployment, destructive actions, and material scope changes remain unchanged.

## Practical operating rule

**Batch changes, commit once when coherent, run CI when it can answer a meaningful question, and preserve all necessary verification evidence.**

This rule supplements the autonomous development workflow and applies by default to future EXTENZA work.
