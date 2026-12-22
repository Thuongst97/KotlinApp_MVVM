# agent-skill

Skills for AI agents (Claude Code and other agents that read the `SKILL.md` format).

| Skill | What it does |
|---|---|
| [`compose-ux-test-from-figma`](compose-ux-test-from-figma/SKILL.md) | Verifies a Jetpack Compose app against its Figma design: inventories UI, UX and flows, writes test scenarios, proves coverage with computed numbers, writes the Compose tests, builds and runs them, and reports defects. Built for in-car (Android Automotive OS) apps |

## How it works

```
Figma + source ─► inventory (UI / UX / FLOW) ─► scenarios ─► coverage proof ─► you review
                                                                                  │
          defects + verified coverage ◄─ triage ◄─ build and run ◄─ Compose tests ◄┘
```

You get a report that says, for every item in the design, whether it is verified by a test, checked by hand, failing, or not covered and why. See the [sample report](compose-ux-test-from-figma/examples/climate-demo/coverage.md).

The numbers are computed by a script from the raw Figma dumps, the test sources and the test results. A Figma node or prototype connection that nobody accounted for is an error, and a test that has not run never counts as verified.

## Layout of the skill

```
compose-ux-test-from-figma/
├─ SKILL.md                            # entry point: 8 phases with gates, rules
├─ references/
│  ├─ 01-figma-inventory.md            # reading Figma, UI/UX/FLOW items, completeness
│  ├─ 02-source-and-testability.md     # Composables, state, finders with and without testTag
│  ├─ 03-scenarios.md                  # scenario design, flow graph, unhappy paths
│  ├─ 04-coverage.md                   # what each number means, statuses, limits
│  ├─ 05-writing-compose-tests.md      # each kind of test, imports, common mistakes
│  ├─ 06-build-and-run.md              # build, AAOS multi-user, results, Robolectric
│  └─ 07-automotive-checklist.md       # displays, day/night, rotary, driving, vehicle signals
├─ scripts/
│  ├─ ux_coverage.py                   # validates the spec, computes coverage (Python 3.9+, no packages)
│  └─ run-ux-tests.sh                  # builds; with a serial, installs and runs with --user current
├─ templates/                          # inventory, scenarios, @Covers annotation
└─ examples/climate-demo/              # worked example: spec, tests, generated report
```

The example uses the ClimateDemo app in this repository, whose own interface is not in English. The example therefore includes English strings (`debug-res/`) that replace the app's strings in debug builds.

## Installing the skill for Claude Code

Claude Code reads project skills from `.claude/skills/<name>/SKILL.md` and personal skills from `~/.claude/skills/<name>/SKILL.md`. Pick **one** option.

Personal (available in every project on this machine):

```bash
mkdir -p ~/.claude/skills && cp -r agent-skill/compose-ux-test-from-figma ~/.claude/skills/
```

Project, as a symlink (edits in `agent-skill/` take effect immediately):

```bash
mkdir -p .claude/skills && ln -s ../../agent-skill/compose-ux-test-from-figma .claude/skills/compose-ux-test-from-figma
```

Project, as a copy:

```bash
mkdir -p .claude/skills && cp -r agent-skill/compose-ux-test-from-figma .claude/skills/
```

Then start a new Claude Code session and ask, for example:

> Read the Figma frames at https://www.figma.com/design/XXXX/Climate?node-id=12-345. Plan the UI, UX and flow tests, show me the coverage against Figma, then write and run the Compose tests.

or invoke `/compose-ux-test-from-figma` directly.

## Requirements

- The **Figma MCP server** connected, with view access to the design file. Without it, the skill asks for screenshots and a spec table instead, and reports completeness as unproven.
- JDK 17+, the Android SDK, Python 3.9+.
- A device or emulator to run the tests on the target. Without one, they can run on the JVM with Robolectric if you agree to add it to the project.

## What has been verified

With AGP 9.5.3, Kotlin 2.4.21 and Compose BOM 2026.12.00:

- The 22 example tests **pass** against ClimateDemo on the JVM (Robolectric 4.18.1, SDK 34).
- 11 bugs were injected into a scratch copy of the app (wrong sizes, fonts, gaps, wording, colors, descriptions, enabled state, step value). Each was caught by at least one test.
- `ux_coverage.py` was tried with broken input: forgotten node, missing connection, unknown IDs, missing reasons, ignored and commented-out tests, failed and interrupted runs.
- `run-ux-tests.sh` was run in build-only mode, and its device path against a **simulated** `adb`.

Not verified yet:

- Nothing has been run on a real car, head unit or AAOS emulator.
- The Figma steps follow the MCP server's tool descriptions, but have not been run on a real design file. The example's Figma data is synthetic.
