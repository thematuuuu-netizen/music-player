# AGENTS.md — standing rules (read first, every session)

1. Receipt before work: verify branch, HEAD, full SHA; report them.
   A session is identified by the branch it can push to.
2. Every skill named in a task must exist as a file in this repo.
   Absent skill = report it, never improvise a substitute silently.
3. Conflict order: user decisions > performance law > skill defaults.
4. Green CI proves compilation only. Acceptance is the user's phone
   screenshots and frame numbers.
5. Honesty: never claim a file/skill was added without path+commit;
   label claims as claims; state what a test does not prove.
6. Numbers live in one place: `docs/specs/design-tokens.json` and
   `docs/specs/*.md`. Prompts name tokens, never restate values.
7. Evidence over attribution: report file:line, test output, diff.
   Never claim which skill "produced" a decision.
8. Stage by stage: finish, run `scripts/check-pitfalls.sh`, commit,
   push, report, then next stage.
9. No images reach the agent; requirements are exact specifications.
10. Deleted stays deleted (see KNOWN-PITFALLS IDs).
