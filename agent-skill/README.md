# agent-skill

Skills for AI agents (Claude Code and other agents that read the `SKILL.md` format).

| Skill | What it does |
|---|---|
| [`compose-ux-test-from-figma`](compose-ux-test-from-figma/SKILL.md) | Reads a Figma design and the Compose source, builds a UX/UI spec table, writes Compose UI tests that check the app matches the design, and builds and runs them (including on AAOS with multiple users) |

## Layout of the skill

```
compose-ux-test-from-figma/
├─ SKILL.md                          # entry point: when to use, rules, 9-step workflow
├─ references/
│  ├─ 01-reading-figma.md            # spec from the Figma MCP server, px → dp/sp, tolerances
│  ├─ 02-reading-source.md           # find Composables, state, testTags, strings, test libraries
│  ├─ 03-writing-compose-tests.md    # each test type in detail, APIs, import table, common mistakes
│  └─ 04-build-and-run.md            # build, run through Gradle or am instrument --user current
├─ templates/
│  ├─ ux-spec-template.md            # Figma → test spec table template
│  └─ ClimateUxTest.kt               # sample test that compiles against the ClimateDemo app
└─ scripts/
   └─ run-ux-tests.sh                # build; with a serial, install with --user current and run
```

The examples refer to the ClimateDemo sample app in this repository (package `com.example.climate`). The agent is told to replace those names with the ones in the target project.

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

> Read the Figma frame https://www.figma.com/design/XXXX/Climate?node-id=12-345 and write Compose tests that check the climate screen's UX/UI.

or invoke `/compose-ux-test-from-figma` directly.

## Requirements

- The **Figma MCP server** connected, with view access to the design file. Without it, the skill asks for screenshots and a spec table instead.
- JDK 17+ and the Android SDK.
- A device or emulator to **run** the UI tests. Without one, the skill only builds them and says clearly that they were not run.

## What has been verified

- `templates/ClimateUxTest.kt` (10 tests) and the API snippets in `references/03-writing-compose-tests.md` **compile** against ClimateDemo: AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.12.00 (Compose UI 1.13.1).
- `scripts/run-ux-tests.sh` was run in build-only mode, and with a serial that does not exist (it stops at the right place).
- The tests have **not** been run on a real device or emulator yet. The thresholds (luminance, pixel position) should be confirmed on the first run on AAOS.
