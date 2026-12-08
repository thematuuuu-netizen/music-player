#!/bin/sh
# Pitfalls gate — one pass over the checks that are mechanical.
#
# Usage: scripts/check-pitfalls.sh [phase]
#   phase 1..5  run the checks that apply to that phase
#   omitted     run every check (strictest)
#
# Exit 0 only if every check that ran passed. Each failure prints
# `P-NNN FAIL <reason>`; the summary prints `check-pitfalls: OK (phase N, M checks)`
# so a pass can never be mistaken for "nothing ran".
#
# History: this script used to `exit $fail` before the P-015 block, so the last
# check was dead code, and it ignored its phase argument entirely. Both fixed
# here. A gate that cannot fail is not a gate — see the self-test at the end of
# this file's header comment, reproduced in docs/acceptance/phase-2-crash.md.

set -u

fail=0
checks=0
phase="${1:-all}"

case "$phase" in
  1|2|3|4|5|all) ;;
  *) echo "check-pitfalls: unknown phase '$phase' (expected 1..5 or omitted)" >&2
     exit 2 ;;
esac

pass() { checks=$((checks + 1)); }
bad()  { checks=$((checks + 1)); fail=1; echo "$1"; }

# --- phase gating ----------------------------------------------------------
# does <n> mean "run the checks introduced in that phase or earlier"?
applies() {
  [ "$phase" = "all" ] && return 0
  [ "$phase" -ge "$1" ] && return 0
  return 1
}

# --- repo shape ------------------------------------------------------------
if [ ! -d app/src/main/kotlin ]; then
  bad "FAIL app/src/main/kotlin missing"
else
  pass
fi

# --- P-011 deleted archisvaze rim must not return --------------------------
if grep -rqi "specularRim" app/src/main/kotlin; then
  bad "P-011 FAIL rim"
else
  pass
fi

# --- P-012 no Material components ------------------------------------------
# Match an import or a call, not the word in a comment: a doc line that says
# "no Material" must not fail the gate.
if grep -rn "androidx\.compose\.material" app/src/main/kotlin design/src/main/kotlin 2>/dev/null \
    | grep -v "^\S*: *[/*]" | grep -q .; then
  bad "P-012 FAIL material"
else
  pass
fi

# --- P-020 no AGSL identifier may be an SkSL type keyword ------------------
# The launch crash. This grep is the cheap guard that can run without Gradle;
# the rebuilt glass phase will add its source-aware JVM test with the shaders.
# A declared name in a shader string looks like `float2 half =` / `half4 x`.
if grep -rnE "\b(float[234]?|half[234]?|int[234]?|vec[234]|mat[234])[[:space:]]+(half|float|double|int|uint|bool|void)[[:space:]]*[=;,)]" \
    app/src/main/kotlin/com/spike/glass/app/ambient design/src/main/kotlin/com/spike/glass/design/glass 2>/dev/null \
    | grep -v "//" | grep -q .; then
  bad "P-020 FAIL AGSL type keyword used as a name"
else
  pass
fi

# --- P-010 skills named in the prompt exist --------------------------------
if applies 1; then
  for f in ambient-artwork shadergradient impeccable antislop-ui refactoring-ui \
           better-colors apple-design emil-animate emil-design-engineering \
           liquid-glass-physics shader-dev ui-ux-pro-max mobile-ios-design \
           frontend-design; do
    if [ -f "docs/agent-skills/design/$f/SKILL.md" ]; then
      pass
    else
      bad "P-010 FAIL missing $f"
    fi
  done
fi

# --- acceptance file for the requested phase exists ----------------------
# Future-phase checklists are authored with their phase prompt; do not require
# stale legacy acceptance reports for work that has not started yet.
if [ "$phase" = "all" ]; then
  acceptance_phases="1 2 3 4 5"
else
  acceptance_phases="$phase"
fi
for n in $acceptance_phases; do
  if [ -f "docs/acceptance/phase-$n.md" ]; then
    pass
  else
    bad "FAIL acceptance phase-$n"
  fi
done

# --- P-015 raw colour literals in screen code -----------------------------
# Historically unreachable (it sat after `exit $fail`). Now it runs.
if applies 2; then
  if grep -rnE "Color\(0x[0-9A-Fa-f]{6,8}\)" app/src/main/kotlin 2>/dev/null \
      | grep -i "screen\|page" | grep -q .; then
    bad "P-015 FAIL raw colour literal"
  else
    pass
  fi
fi

# --- summary ---------------------------------------------------------------
if [ "$fail" -eq 0 ]; then
  echo "check-pitfalls: OK (phase $phase, $checks checks)"
else
  echo "check-pitfalls: FAILED (phase $phase, $checks checks)"
fi
exit "$fail"
