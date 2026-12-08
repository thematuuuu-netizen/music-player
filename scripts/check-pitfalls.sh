#!/bin/sh
# Automated subset of KNOWN-PITFALLS checks. Exit non-zero on failure.
set -e
fail=0
# P-001 deleted archisvaze rim must stay deleted
if grep -rqi "archisvaze.*rim\|specularRim" app/src/main/java 2>/dev/null; then echo "P-001 FAIL rim present"; fail=1; fi
# P-002 no Material components
if grep -rq "androidx.compose.material" app/src/main/java 2>/dev/null; then echo "P-002 FAIL material"; fail=1; fi
# P-003 skills named in INDEX exist
for f in ambient-artwork shadergradient impeccable antislop-ui refactoring-ui better-colors apple-design emil-animate emil-design-engineering liquid-glass-physics shader-dev ui-ux-pro-max mobile-ios-design frontend-design; do
  [ -f "docs/agent-skills/design/$f/SKILL.md" ] || { echo "P-003 FAIL missing skill $f"; fail=1; }
done
[ $fail -eq 0 ] && echo "check-pitfalls: OK"
exit $fail
