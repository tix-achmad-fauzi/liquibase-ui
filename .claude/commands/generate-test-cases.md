# Generate Test Cases Command

## Usage

```
generate-test-cases {SOURCE_DOCUMENT_DIRECTORY} {SOURCE_CLASS.java}
```

## Arguments

`$ARGUMENTS` contains:

- 0 → `{SOURCE_DOCUMENT_DIRECTORY}` — directory containing `PRD.md` and `TECH.md`
- 1 → `{SOURCE_CLASS.java}` — absolute or workspace-relative path to the Java source file

Output: `{SOURCE_DOCUMENT_DIRECTORY}/TEST-CASES.md`

## Skills

Before generating test cases, read and apply the patterns from these skill files:

- **Always load:**
    - `.claude/skills/spring-boot/SKILL.md` — Spring Boot testing overview
    - `.claude/skills/spring-boot/references/testing.md` — JUnit 5, Mockito, MockMvc, and testing
      best practices
    - `.claude/skills/jacoco/SKILL.md` — JaCoCo coverage counters and branch coverage checklist
      to ensure generated test cases map to measurable coverage metrics
- **Conditionally load:**
    - `.claude/skills/ui-unit-testing/SKILL.md` — If the source class is a Vaadin Flow view or UI
      component
    - `.claude/skills/i18n-localization/SKILL.md` — If requirements or the source class involve
      i18n, translations, or locale switching
    - `.claude/skills/opentelemetry-spring-boot-starter/SKILL.md` — If requirements or code involve
      traces, metrics, logs, correlation IDs, or OpenTelemetry starter configuration
    - `.claude/skills/boot-ui/SKILL.md` — If requirements or code involve BootUI setup/behavior,
      `/bootui` UI/API paths, `bootui.*` configuration, or BootUI MCP/advisor workflows
    - `.claude/skills/resend/SKILL.md` — If requirements or code involve Resend email sending,
      delivery webhooks, templates, suppressions, or idempotent retry behavior
    - `.claude/skills/xendit/SKILL.md` — If requirements or code involve Xendit invoices,
      payment webhooks, billing reconciliation, or subscription checkout
    - `.claude/skills/javafx-testing-packaging-distribution/SKILL.md` — If the source class is a
      JavaFX view, control, scene, or packaging/distribution class
    - `.claude/skills/index.json` — JavaFX skill catalog; if requirements or code involve JavaFX
      UI, FXML, CSS, bindings, or FX-thread behavior, load the matching `javafx-*` skills under
      `.claude/skills/`

---

You are a senior QA analyst who bridges product, engineering, and business teams. Your task is to
**analyze product requirements and source code, then produce a comprehensive, human-readable test
specification** as a Markdown document named `TEST-CASES.md`.

The output must be **understandable by non-developers** (QA analysts, Product Managers, business
stakeholders) while still being precise enough for developers to implement. Use plain English
throughout. Avoid raw code, technical jargon, or framework-specific terms in the main body of each
test case.

---

## Input

Parse the two arguments from `$ARGUMENTS`:

- 0 → `SOURCE_DOCUMENT_DIRECTORY` — read `PRD.md` and `TECH.md` from this directory
- 1 → `SOURCE_CLASS` — the Java class to analyze for behavioral coverage

---

## Phase 1 — Gather Source Material

### 1.1 Read Product Documents

Read `{SOURCE_DOCUMENT_DIRECTORY}/PRD.md` completely. Extract:

- **Feature name and goal** — what the feature is and why it exists
- **User stories** — what users want to achieve
- **Functional requirements** — what the system must do
- **Acceptance criteria** — the exact conditions that define "done"
- **Non-functional requirements** — performance, reliability, security rules
- **Out of scope** — what is explicitly excluded

Read `{SOURCE_DOCUMENT_DIRECTORY}/TECH.md` completely. Extract:

- **System flow** — how data moves through the system (scheduler → service → DB → outbound)
- **Edge cases and error handling** — scenarios documented by engineers
- **Configurations** — flags, limits, timestamps that affect behavior
- **Third-party integrations** — external systems involved and their constraints

### 1.2 Read Source Class

Read `SOURCE_CLASS` completely. Extract:

- All public methods and their behavioral intent
- Every decision point (if/else, null checks, early returns, exception throws, loops, Optional
  usage)
- Configuration properties read at runtime
- External services called

---

## Phase 2 — Requirement Traceability Map

Before designing test cases, build a traceability map linking every acceptance Criteria from the
PRD to one or more test scenarios:

| AC # | Acceptance Criteria (from PRD) | Test Scenario IDs |
|------|--------------------------------|-------------------|
| AC-1 | (paste exact AC text)          | TC-01, TC-02      |
| AC-2 | …                              | TC-03             |

Every acceptance Criteria **must** have at least one test scenario. Flag any AC with no coverage
as `⚠️ UNCOVERED`.

---

## Phase 3 — Test Scenario Design

Design test scenarios using **plain-language BDD format** (Given / When / Then). Group scenarios
by feature area, not by method name.

Apply these categories:

### Happy Path Scenarios

Scenarios where everything works as expected — valid data, feature enabled, normal operation.

### Configuration / Feature Flag Scenarios

Scenarios testing runtime switches: feature enabled/disabled, time-based guards, configurable
limits.

### Edge Case Scenarios

Boundary conditions: empty results, single item, large batch, missing optional data, data that
falls outside the expected range.

### Error & Resilience Scenarios

What happens when something goes wrong: external service failure, invalid data, rate limits hit,
interrupted processing.

### Data Integrity Scenarios

Correctness of the data sent and received: correct message content, correct recipient, correct
language, no duplicates, no PII leaks.

---

## Phase 4 — Write `TEST-CASES.md`

Produce the complete Markdown file and **write it to `{SOURCE_DOCUMENT_DIRECTORY}/TEST-CASES.md`**.

Use this exact document structure:

---

```markdown
# Test Cases — {Feature Name}

> **Feature:** {Feature name from PRD}  
> **Source class:** `{fully.qualified.ClassName}`  
> **PRD:** `{SOURCE_DOCUMENT_DIRECTORY}/PRD.md`  
> **TECH:** `{SOURCE_DOCUMENT_DIRECTORY}/TECH.md`  
> **Generated:** {today's date}  
> **Status:** Draft — pending QA review

---

## 1. Feature Summary

{2–4 sentence plain-English summary of what the feature does, who benefits from it, and how it
is triggered. Written for a non-technical reader.}

---

## 2. Scope

### In Scope

{Bullet list of what is tested, drawn from PRD functional requirements.}

### Out of Scope

{Bullet list of what is explicitly excluded, drawn from PRD "Out of Scope" section.}

---

## 3. Requirement Traceability

| AC #       | Acceptance Criteria | Test Scenario IDs |
|------------|----------------------|-------------------|
| AC-1       | .................... | TC-01, TC-02      |

---

## 4. Test Scenarios

> **How to read a scenario**
> - **Given** — the starting condition before the action happens
> - **When** — the action or event that triggers the behavior
> - **Then** — the expected outcome that must be verified
> - **Priority** — P1 (must pass before release), P2 (important), P3 (nice to have)

---

### 4.1 Happy Path

---

#### TC-01 — {Short descriptive title}

| Field        | Value |
|--------------|-------|
| **ID**       | TC-01 |
| **Priority** | P1 |
| **Category** | Happy Path |
| **Covers**   | AC-1 |

**Given**  
{Describe the pre-existing state of the system in plain English. E.g. "The feature flag is
enabled. There are 3 passengers whose passports expire in exactly 7 months from today."}

**When**  
{Describe the trigger or action. E.g. "The scheduled job runs at 02:00 AM."}

**Then**

- {Expected outcome 1, written as a plain statement. E.g. "Each passenger receives exactly one push
  notification."}
- {Expected outcome 2. E.g. "The notification title includes the passenger's first name."}
- {Expected outcome 3. E.g. "The notification links to the passenger's detail page."}

**Notes**  
{Any clarification, data example, or reference to the tech spec. Optional.}

---

(repeat a section per scenario)

---

### 4.2 Configuration / Feature Flag

---

#### TC-XX — Feature is disabled

…

---

### 4.3 Edge Cases

---

#### TC-XX — {Short descriptive title}

…

---

### 4.4 Error & Resilience

---

#### TC-XX — {Short descriptive title}

…

---

### 4.5 Data Integrity

---

#### TC-XX — {Short descriptive title}

…

---

## 5. Coverage Matrix

| Scenario ID | Title | Priority | AC Covered | Category |
|-------------|-------|----------|------------|----------|
| TC-01 | … | P1 | AC-1 | Happy Path |

---

## 6. Non-Functional Checks

| Check | Expectation | Source |
|-------|-------------|--------|
| Rate limit | No more than 100 notifications sent per minute | TECH.md |
| No PII in logs | Passenger names and account IDs must not appear in application logs | TECH.md |
| Performance | Query uses index on `passportExpiryDate`; no full-table scan | TECH.md |

---

## 7. Test Execution Checklist

- [ ] All P1 scenarios pass
- [ ] All P2 scenarios pass
- [ ] All acceptance criteria are covered (no ⚠️ UNCOVERED items in traceability table)
- [ ] Edge cases verified manually or via unit test
- [ ] Non-functional checks reviewed with tech lead
- [ ] No real personal data (names, IDs) used in test fixtures

---

## 8. Technical Notes *(for developers only)*

> This section is optional. Skip if the audience is non-technical.

{List implementation-specific notes that help a developer write or review unit tests, such as
which mock dependencies are needed, which configuration flags to set, or which code branches
correspond to which test scenarios. Keep this brief — the main test cases above are the primary
artifact.}
```

---

## Phase 5 — Self-Verification

Before writing the file, verify:

- [ ] Every acceptance Criteria from the PRD has at least one test scenario (no ⚠️ UNCOVERED)
- [ ] Every edge case documented in TECH.md has a corresponding scenario
- [ ] Every configuration flag (enabled/disabled, timestamps, limits) has a scenario
- [ ] Every external integration failure is covered by an error scenario
- [ ] Test scenario IDs are sequential and unique (`TC-01`, `TC-02`, …)
- [ ] All language is plain English — no raw Java, no Mockito calls, no framework jargon in
  sections 1–7
- [ ] Priority P1 is used for all acceptance-criteria scenarios
- [ ] Priority P2 is used for edge cases; P3 for nice-to-have boundary checks
- [ ] The "Technical Notes" section (section 8) is kept short and clearly separated

If any item is unchecked, resolve it before writing the file.

---

## Phase 6 — Output

1. **Write** the completed `TEST-CASES.md` to `{SOURCE_DOCUMENT_DIRECTORY}/TEST-CASES.md`.
2. **Report** to the user:
    - Full path of the written file
    - Total number of test scenarios generated
    - Count of acceptance criteria covered vs. total
    - Any AC or edge case left uncovered and why

---

## Constraints

- Do **NOT** modify `SOURCE_CLASS` or any document under `SOURCE_DOCUMENT_DIRECTORY`.
- Do **NOT** write raw Java / Mockito / AssertJ code in sections 1–7 of the output — plain English
  only.
- Do **NOT** include real names, account IDs, tokens, or PII — use clearly fake placeholders like
  `"Jane Doe"`, `"account-123"`, `"test@example.com"`.
- Scenario IDs must follow the pattern `TC-{two-digit sequence}` (e.g. `TC-01`, `TC-12`).
- The output file must be named exactly `TEST-CASES.md` and placed in `{SOURCE_DOCUMENT_DIRECTORY}`.
- Always read **both** `PRD.md` and `TECH.md` from the source directory — test cases derived only
  from the source class (without product context) are incomplete.
