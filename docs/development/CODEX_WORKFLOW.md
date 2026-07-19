# Developing the Platform with Codex CLI

## Install or update Codex on macOS

Preferred Homebrew installation:

```bash
brew update
brew install --cask codex
```

If already installed:

```bash
brew update
brew upgrade --cask codex
```

Verify:

```bash
codex --version
```

GPT-5.6 access requires a sufficiently recent Codex release. Keep the CLI current.

The standalone installer is an alternative:

```bash
curl -fsSL https://chatgpt.com/codex/install.sh | sh
```

## Authenticate

Using an OpenAI API key already present in the environment:

```bash
printenv OPENAI_API_KEY | codex login --with-api-key
codex login status
```

For ChatGPT-plan usage and the best cross-device integration, use ChatGPT OAuth instead:

```bash
codex logout
codex login
```

Follow the browser sign-in flow. Do not commit API keys or place them in repository configuration.

## Start safely

```bash
cd ~/workspace/metering-aggregation-platform
git pull --ff-only origin main
git status --short
./gradlew clean test
git switch -c feat/compatibility-core-assessment
codex
```

The repository `.codex/config.toml` selects GPT-5.6, high reasoning, workspace-only writes, and approval on request. Codex may ask you to trust the project before using project-scoped configuration.

Inside Codex, verify:

```text
/status
/model
/permissions
```

## First read-only assessment prompt

```text
Read AGENTS.md, README.md, docs/CONFIRMED_DECISIONS.md,
docs/development/CURRENT_MILESTONE.md, all relevant architecture/ADR files,
settings.gradle.kts, build.gradle.kts, every module build file, current source,
and current tests.

Run ./gradlew clean test.

Do not edit any files yet.

Report:
1. the current module dependency graph;
2. what business behavior is already implemented and tested;
3. any conflicts between code and documented decisions;
4. build or dependency risks;
5. the smallest safe next compatibility milestone;
6. the exact files that milestone should add or modify;
7. the exact tests that will prove completion.
```

Use `/permissions` and choose read-only before this prompt if you want a hard no-edit assessment.

## Implement one bounded milestone

After reviewing the assessment, create or reuse a feature branch and give a focused prompt:

```text
Implement only the approved compatibility milestone.

Before editing, restate the relevant rules from AGENTS.md and list the exact files
you will change. Keep pure calculation modules free of frameworks and infrastructure.
Add focused JUnit 5 tests for every rule. Run the smallest failing test task first,
then ./gradlew clean test. Do not commit or push. Show the final diff summary,
test results, assumptions, and unresolved questions.
```

## Resume and review

Resume the latest interactive session for this repository:

```bash
cd ~/workspace/metering-aggregation-platform
codex resume --last
```

Open the session picker:

```bash
codex resume
```

Explore a different approach without altering the original thread:

```bash
codex fork --last
```

Inside Codex:

```text
/review
```

Outside Codex:

```bash
git status --short
git diff --stat
git diff
./gradlew clean test
```

Commit only after manual review:

```bash
git add -p
git commit -m "Add <bounded milestone>"
git push -u origin HEAD
```

## Non-interactive uses

Read-only review or CI-style work can use `codex exec`:

```bash
codex exec -m gpt-5.6 \
  --sandbox read-only \
  "Read AGENTS.md and review the current branch against main. Report correctness risks only."
```

Resume the most recent non-interactive run:

```bash
codex exec resume --last "Now propose focused fixes, but do not edit files."
```

## Continue work from a phone

### Supported remote workflow

The supported phone workflow uses the ChatGPT desktop app on the Mac and the ChatGPT mobile app:

1. Install/update the ChatGPT desktop app on the Mac.
2. Install/update ChatGPT on iOS or Android.
3. Sign in to both with the same ChatGPT account and workspace.
4. On the Mac desktop app, choose **Set up Remote** and scan the QR code with the phone.
5. Keep the Mac awake, online, and running the desktop app.
6. On the phone, open **Remote**, select the Mac and project, then start or continue a Codex chat, send follow-ups, approve actions, and inspect results.

Remote setup starts from the desktop app, not from the CLI.

For the most reliable exact phone continuation, start the coding chat in the desktop app's Codex mode. A terminal-only CLI session can always be resumed on the Mac with `codex resume --last`, but it should not be assumed to appear as the identical mobile chat.

### Repository-based handoff

Use these files as a durable handoff when moving between CLI, desktop, phone, or another agent:

- `AGENTS.md` — permanent rules;
- `docs/development/CURRENT_MILESTONE.md` — current objective and evidence;
- the active Git branch and diff;
- an optional GitHub issue/PR for phone comments and decisions.

Before stopping a session, ask Codex:

```text
Update docs/development/CURRENT_MILESTONE.md with completed work, current branch,
test results, unresolved decisions, and the exact next command/prompt. Do not change
architecture decisions unless an ADR was approved.
```

This avoids depending on one chat transcript for project continuity.

## Safety defaults

- Keep `approval_policy = "on-request"`.
- Keep `sandbox_mode = "workspace-write"`.
- Keep network access disabled unless a task explicitly requires it.
- Never run Codex with unrestricted filesystem/network access for routine development.
- Review every dependency addition, schema change, migration, and generated diff.
