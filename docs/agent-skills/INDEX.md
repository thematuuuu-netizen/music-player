# Skill index by phase

Full paths only. Read only the current phase's skills, in full.
Every phase also reads `docs/KNOWN-PITFALLS.md`,
`docs/specs/performance.md` (see `AGENTS.md`), and Ponytail.
`scripts/check-pitfalls.sh` fails if a path below does not exist or
a design skill is missing from this file.

## Every phase
- `docs/agent-skills/ponytail/SKILL.md`

## Distilled design skill format

Each `docs/agent-skills/design/<name>/SKILL.md` starts with:

```
source: <repo or URL> @ <commit or version>
verified: <YYYY-MM-DD>
conflicts: <rules that clash with the product brief, and who wins>
applies-when: <phases / situations>
not-when: <situations where it must not be used>
```

Then the distilled rules. Keep each file under about 150 lines.

## Phases

### Phase 1 — covers / library
- `docs/agent-skills/design/ambient-artwork/SKILL.md`
- `docs/agent-skills/design/shadergradient/SKILL.md`
- `docs/agent-skills/design/better-colors/SKILL.md`

### Phase 2 — tab bar
- `docs/agent-skills/design/liquid-glass-physics/SKILL.md`
- `docs/agent-skills/design/apple-design/SKILL.md`
- `docs/agent-skills/performance/SKILL.md`
- `docs/agent-skills/backdrop/SKILL.md`
- `docs/agent-skills/optics/SKILL.md`

### Phase 3 — navigation
- `docs/agent-skills/design/mobile-ios-design/SKILL.md`
- `docs/agent-skills/design/refactoring-ui/SKILL.md`
- `docs/agent-skills/design/impeccable/SKILL.md`
- `docs/agent-skills/design/ui-ux-pro-max/SKILL.md`

### Phase 4 — Now Playing
- `docs/agent-skills/design/emil-animate/SKILL.md`
- `docs/agent-skills/design/emil-design-engineering/SKILL.md`
- `docs/agent-skills/design/antislop-ui/SKILL.md`
- `docs/agent-skills/design/frontend-design/SKILL.md`

### Phase 5 — artwork / gradient
- `docs/agent-skills/design/ambient-artwork/SKILL.md`
- `docs/agent-skills/design/shadergradient/SKILL.md`
- `docs/agent-skills/design/shader-dev/SKILL.md`
- `docs/agent-skills/agsl-SKILL.md`
