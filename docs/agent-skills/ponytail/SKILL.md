source: [DietrichGebert/ponytail](https://github.com/DietrichGebert/ponytail) commit `ebd8654c2c627f721eb8f9c0d1bd4090a29f9e10`, `.agents/rules/ponytail.md` and `README.md`.
verified: 2026-12-08; pinned source rule and README read; source license is MIT.
conflicts: repository rules, current prompt, user decisions, and `docs/KNOWN-BUGS.md` outrank this skill. “Smallest” never means omitting a requested feature, source citation, safety guard, test, accessibility rule, release, or phone validation.
applies-when: every phase and every code change in this rebuild.
not-when: never use this to reduce required product scope, glass fidelity, refraction, motion, measured performance work, validation, or hardware acceptance.

# Ponytail — smallest complete changes

Write the smallest complete change, not the fewest tokens. Before editing, read the task and touched code; trace callers, screens, tests, assets, data, configs and release packaging. Ask what the change may break or destroy. Keep scope to what the user requested.

Use this order and stop at the first option that fully solves the task:

1. Does this code or feature need to exist? Do not add unrequested options or future-proofing.
2. Is there a safe, existing project helper/convention? Reuse it only if it meets the current specification; legacy code is evidence, not authority when the user says rebuild.
3. Is a standard library or native platform API already right for the job?
4. Is the required dependency already installed? Do not add a dependency for a few lines.
5. Can a simple statement express it clearly? Prefer clear, direct code.
6. Otherwise, implement the minimum code that completely works.

- Finish every caller, migration, fixture and test affected by the change; laziness is not an excuse to leave the task half-done.
- Prefer deletion over unused additions. Do not create abstractions, wrappers, configuration, conversion layers, or boilerplate without a concrete need.
- Keep values in the platform's natural representation and keep the existing repository layers unless the task requires changing them.
- Comment only a non-obvious reason, briefly. A known, deliberate limitation uses: `shortcut: <the limit>, <when to upgrade>`.
- For a bug fix, search all callers before editing and repair the root cause once in shared code.
- Preserve error handling, trust-boundary validation, security and data-loss protections when code moves or merges.
- Non-trivial new logic needs a small focused test or assert-based self-check. A check that cannot fail on a known-bad example is not a guard.
- When equally small approaches differ, choose the one correct at edge cases.

Never cut validation, error handling that prevents data loss, security, accessibility, real-hardware calibration, or anything explicitly requested. Do not label an unmeasured result as measured. Read the active `docs/KNOWN-BUGS.md` before each phase and record the check and evidence for applicable entries.

## Attribution and license

Adapted from DietrichGebert's Ponytail, Copyright (c) 2026 DietrichGebert, under the MIT License. Original source: https://github.com/DietrichGebert/ponytail/tree/ebd8654c2c627f721eb8f9c0d1bd4090a29f9e10/.agents/rules/ponytail.md. The adapted rules above are distributed under the same MIT terms.

```text
MIT License

Copyright (c) 2026 DietrichGebert

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
