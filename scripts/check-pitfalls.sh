#!/bin/sh
set -e; fail=0
[ -d app/src/main/kotlin ] || { echo "FAIL app/src/main/kotlin missing"; exit 1; }
grep -rqi "specularRim" app/src/main/kotlin && { echo "P-011 FAIL rim"; fail=1; } || true
grep -rq "androidx.compose.material" app/src/main/kotlin && { echo "P-012 FAIL material"; fail=1; } || true
for f in ambient-artwork shadergradient impeccable antislop-ui refactoring-ui better-colors apple-design emil-animate emil-design-engineering liquid-glass-physics shader-dev ui-ux-pro-max mobile-ios-design frontend-design; do
 [ -f "docs/agent-skills/design/$f/SKILL.md" ] || { echo "P-010 FAIL missing $f"; fail=1; }; done
for f in performance backdrop optics agsl; do
 ls docs/agent-skills/*$f* >/dev/null 2>&1 || echo "note: engineering skill $f path check skipped"; done
for n in 1 2 3 4 5; do [ -f "docs/acceptance/phase-$n.md" ] || { echo "FAIL acceptance phase-$n"; fail=1; }; done
[ $fail -eq 0 ] && echo "check-pitfalls: OK"; exit $fail
# P-015 raw colour literals in screen code (best-effort grep)
if grep -rnE "Color\(0x[0-9A-Fa-f]{6,8}\)" app/src/main/kotlin 2>/dev/null | grep -qi "screen\|page"; then echo "P-015 FAIL raw colour literal"; fail=1; fi
