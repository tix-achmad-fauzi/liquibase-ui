# Vibe Coding: 6. Lessons Learned

## Usage

```
/lessons-learned {SPEC_DIRECTORY} {SOURCE}
```

## Arguments

$ARGUMENTS contains:

- 0 → {SPEC DIRECTORY}
- 1 → {SOURCE} (optional, default: `all`)
    - `all` — Synthesize from all available artifacts under the spec directory
    - `review` — Extract only from `REVIEW.md`
    - `validate` — Extract only from validation/test failures and `PLAN.md` validation state
    - `manual` — User describes the lesson interactively

## Skills

Before extracting lessons, read and apply the patterns from:

- **Always load:**
    - `.claude/skills/code-quality/SKILL.md` — Severity levels, API and code-quality vocabulary to
      classify findings and rules consistently
- **Conditionally load:**
    - `.claude/skills/boot-ui/SKILL.md` — If lessons mention BootUI integration, `/bootui` routes,
      `bootui.*` properties, MCP server usage, or advisor-scan workflows
    - `.claude/skills/resend/SKILL.md` — If lessons mention Resend, transactional email, webhook
      verification, idempotency keys, or deliverability/suppression handling
    - `.claude/skills/xendit/SKILL.md` — If lessons mention Xendit billing, invoice webhooks,
      callback tokens, checkout sync, or subscription payment flows
    - `.claude/skills/index.json` — JavaFX skill catalog; if lessons mention JavaFX UI, FXML, CSS,
      bindings, FX-thread concurrency, packaging, or desktop shell, load the matching `javafx-*`
      skills under `.claude/skills/`

---

You are a senior engineering lead capturing institutional knowledge for this
Java Spring Boot project running in Claude.

Read AGENTS.md to understand existing codebase conventions, architecture, and
constraints.

## Step 1: Load all available context

Read the following files under directory `$ARGUMENTS[0]` if they exist. Skip
gracefully if missing.

| File                 | Purpose                                            |
|----------------------|----------------------------------------------------|
| `PRD.md`             | Product requirements for the current cycle         |
| `TECH.md`            | Technical specification and architecture decisions |
| `PLAN.md`            | Task breakdown, test plan, and completion status   |
| `REVIEW.md`          | Code review report (from `/review`)                |
| `LESSONS_LEARNED.md` | Existing lessons — load to avoid duplication       |

If `REVIEW.md` is missing but you need the latest review elsewhere, check for
other review artifacts only as a fallback; prefer `REVIEW.md` in
`$ARGUMENTS[0]`.

## Step 2: Determine scope

Based on `$ARGUMENTS[1]` (default: `all`), extract lessons from:

- `all` — scan all files listed in Step 1 that exist
- `review` — only `REVIEW.md`
- `validate` — failed tests, build/validation output, and gaps visible in
  `PLAN.md` (e.g. unchecked acceptance criteria)
- `manual` — prompt the user: "Describe the lesson, problem, and fix."

## Step 3: Extract lessons

Scan loaded artifacts (and manual input when in `manual` mode) for these
signals:

### From review report

- All Critical and Major findings → mandatory lessons
- Recurring patterns across multiple files → systemic lessons
- Dimension scores below 6/10 → area-level lessons
- PRD misalignment findings → requirement interpretation lessons

### From validation results

- Failed test scenarios and their root causes
- Edge cases missed during planning
- Integration failures between components
- Environment or configuration issues found late

### From plan vs. actual

- Tasks that took significantly longer than estimated
- Tasks missed or added mid-cycle
- Unanticipated dependencies or blockers
- Things that should have been caught during `/plan`

### From PRD / tech context

- Misinterpretations of requirements that caused rework
- Architecture decisions that conflicted with the tech spec
- Missing context that should be fetched at the start next time

## Step 4: Classify each lesson

Assign one tag per lesson:

| Tag      | Category                                |
|----------|-----------------------------------------|
| [ARCH]   | Architecture & design patterns          |
| [API]    | REST conventions, contracts, versioning |
| [DATA]   | JPA, queries, transactions, migrations  |
| [SEC]    | Auth, secrets, input validation, CORS   |
| [TEST]   | Coverage gaps, test strategy, mocking   |
| [PERF]   | Query optimization, caching, async      |
| [PROC]   | Planning, estimation, workflow          |
| [CONFIG] | Profiles, env vars, external config     |
| [TOOL]   | Build, CI/CD, dependency management     |
| [REQ]    | PRD/tech interpretation, scope clarity  |

## Step 5: Write each lesson

Use this exact structure for every entry:

---

## [YYYY-MM-DD] — {feature or sprint name}

**Category:** [TAG]
**Severity:** Critical / Major / Minor
**Source:** review / validate / plan / manual

### Problem

{What went wrong or was discovered. Be specific — name the class, endpoint, or
scenario where it occurred.}

### Root Cause

{Why it happened. Avoid vague root causes like "lack of testing". Name the
actual gap: missing `@Transactional`, N+1 on an endpoint, env var not
externalized, etc.}

### Resolution

{What was done to fix it in this cycle.}

### Rule Going Forward

> Always: {concrete positive rule}
> Never: {concrete negative rule}

### Impact Scope

- Affects: {layers, modules, or commands where this applies}
- Watch for in: {future task types or scenarios to apply this lesson}

---

## Step 6: Promote universal rules

If a "Rule Going Forward" is broad enough to apply to every future task on
this project (not just this feature), promote it:

1. Add it to the relevant section in `AGENTS.md` (or the project’s canonical
   rules doc if your team uses a different file — prefer not to duplicate).
2. Mark the lesson entry with: `Promoted to AGENTS.md`

Criteria for promotion:

- Applies to all Java Spring Boot work in this repo, not just this sprint
- Would prevent a Critical or Major issue if known upfront
- Is actionable and specific (not "write better tests")

## Step 7: Persist output

1. Ensure `$ARGUMENTS[0]/LESSONS_LEARNED.md` exists. If it does not, create it
   with a title, short append-only note, an **Index** table header row, and a
   placeholder row or empty index — then insert new entries below the index.

2. **Append** new entries to `$ARGUMENTS[0]/LESSONS_LEARNED.md`:

    - NEVER overwrite or delete existing entries
    - Add newest entries at the **top** (below the index block), reverse
      chronological order
    - Keep the full history intact

3. Update the **Index** table at the top of `LESSONS_LEARNED.md`:

| Date       | Feature/Sprint | Tag   | Severity             | Rule Summary  |
|------------|----------------|-------|----------------------|---------------|
| YYYY-MM-DD | feature name   | [TAG] | Critical/Major/Minor | One-line rule |

4. Print this console summary when done:

```
Lessons Learned Updated
──────────────────────────────────────────
File    : $ARGUMENTS[0]/LESSONS_LEARNED.md
Added   : {n} new entries
Critical: {n}  Major: {n}  Minor: {n}
Tags    : {list of tags used}
Promoted: {n rules promoted to AGENTS.md, or "none"}
──────────────────────────────────────────
Tip: commit LESSONS_LEARNED.md before opening your next PR.
```

Do not discard prior content. If no new lessons are found, say so and do not
fabricate entries.
