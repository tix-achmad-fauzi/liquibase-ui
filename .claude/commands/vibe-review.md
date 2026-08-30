# Vibe Coding: 5. Review

## Usage

```
/review {SPEC_DIRECTORY} {SCOPE}
```

## Arguments

$ARGUMENTS contains:

- 0 → {SPEC DIRECTORY}
- 1 → {SCOPE} (optional, default: `diff`)
    - `all` — Full project review
    - `diff` — Only changed files (based on `git diff`)
    - `module:<name>` — Specific module or package (e.g., `module:payment`)
    - `file:<path>` — Single file (e.g., `file:src/main/java/com/app/UserService.java`)

## Skills

Before reviewing, read and apply the patterns from these skill files:

- **Always load:**
    - `.claude/skills/code-quality/SKILL.md` — Code review checklist, API contracts, null safety,
      exceptions, performance
    - `.claude/skills/spring-boot/SKILL.md` — Spring Boot architecture and layer boundaries
    - `.claude/skills/jpa-patterns/SKILL.md` — JPA queries, transactions, N+1, lazy loading (for
      Data layer review dimensions)
- **Conditionally load (when search queries or trigram indexes are in scope):**
    - `.claude/skills/postgresql-pg-trgm/SKILL.md` — If the task involves fuzzy/typo-tolerant
      text search, trigram similarity ranking, pg_trgm extension setup, or GIN/GiST indexes for
      LIKE/ILIKE queries
    - `.claude/skills/spring-data-redis/SKILL.md` — If the task involves Redis integration,
      caching (@Cacheable), pub/sub, distributed locks, RedisTemplate, or Lettuce client
      configuration
    - `.claude/skills/i18n-localization/SKILL.md` — If the task involves i18n, translation
      properties, `getTranslation()`, `LocaleChangeObserver`, locale switching, or RTL support
    - `.claude/skills/opentelemetry-spring-boot-starter/SKILL.md` — If the task involves
      OpenTelemetry traces/metrics/logs, correlation IDs, `otel.*` config, instrumentations,
      exporters, declarative or programmatic starter configuration
    - `.claude/skills/boot-ui/SKILL.md` — If the scope includes BootUI integration or behavior,
      `/bootui` and `/bootui/api/**` routes, `bootui.*` safety/panel settings, or MCP/advisor
      workflow implementation
    - `.claude/skills/resend/SKILL.md` — If the scope includes Resend clients, email send/batch
      paths, idempotency keys, domain/From handling, or Resend webhook verification
    - `.claude/skills/xendit/SKILL.md` — If the scope includes XenditClient, BillingService,
      invoice webhooks, callback token verification, or billing status sync
    - `.claude/skills/index.json` — JavaFX skill catalog; if the scope includes JavaFX UI (scenes,
      stages, FXML, CSS, bindings, controls, FX-thread concurrency, packaging, or desktop shell),
      load the matching `javafx-*` skills under `.claude/skills/`

---

Read PRD.md, TECH.md and PLAN.md from directory $ARGUMENTS[0] of this project before starting
anything. Also read AGENTS.md to understand the codebase conventions and constraints.

## Scope resolution

Resolve the review scope based on $ARGUMENTS[1]:

- If scope is `diff` or not provided: run `git diff main --name-only` or
  `git diff HEAD~1 --name-only` to get changed files
- If scope is `all`: scan `src/main/java` recursively
- If scope is `module:<name>`: find all files under the matching package path
- If scope is `file:<path>`: review only that file

## Review dimensions

For each file or change in scope, evaluate the following dimensions:

### 1. Architecture & Design

- Adherence to layered architecture (Controller → Service → Repository)
- Proper use of Spring stereotypes (@Controller, @Service, @Repository, @Component)
- Separation of concerns — no business logic leaking into controllers or repositories
- Correct use of DTOs vs. Entities (never expose JPA entities directly in API responses)
- Dependency Injection best practices (prefer constructor injection over @Autowired on fields)
- Interface abstraction where appropriate

### 2. API Design (REST)

- RESTful naming conventions (nouns, not verbs; plural resources)
- Correct HTTP method usage (GET, POST, PUT, PATCH, DELETE)
- Consistent and meaningful HTTP status codes
- Request/Response payload validation using @Valid and Jakarta Bean Validation annotations
- API versioning strategy (if applicable)
- Proper use of @RequestMapping, @GetMapping, @PostMapping, etc.

### 3. Data Layer

- Correct use of Spring Data JPA repositories
- Avoidance of N+1 query problems (check for missing @EntityGraph, fetch joins)
- Proper transaction management (@Transactional placement and propagation)
- Entity relationship modeling (correct @OneToMany, @ManyToOne, cascade types)
- Index and constraint definitions on @Entity classes
- No raw SQL unless necessary; prefer JPQL or Criteria API

### 4. Error Handling & Resilience

- Global exception handling via @ControllerAdvice / @RestControllerAdvice
- Custom exception classes with meaningful HTTP status mapping
- No swallowed exceptions (empty catch blocks)
- Proper logging at error boundaries (use SLF4J, not System.out.println)
- Graceful degradation patterns (circuit breaker, fallback) if external calls exist

### 5. Security

- No hardcoded credentials, secrets, or tokens in code
- Proper input sanitization to prevent SQL injection and XSS
- Authentication/Authorization checks (@PreAuthorize, @Secured, or Security Config)
- Sensitive data not logged (passwords, tokens, PII)
- CORS configuration is intentional and not overly permissive
- Dependency versions checked for known CVEs (flag if outdated)

### 6. Performance

- Avoid loading large datasets without pagination (use Pageable)
- Caching opportunities identified (@Cacheable where reads are frequent)
- Async processing where appropriate (@Async, message queues)
- No blocking calls inside reactive pipelines (if using WebFlux)
- Database connection pool configuration awareness

### 7. Code Quality

- Meaningful class, method, and variable naming (no abbreviations like `svc`, `mgr`, `tmp`)
- Methods follow Single Responsibility Principle (< 30 lines ideally)
- No dead code, commented-out blocks, or TODO items left in production paths
- Consistent code formatting (check for Checkstyle/Spotless compliance signals)
- Magic numbers and strings extracted into constants or enums
- Proper use of Optional<> instead of returning null

### 8. Testing Coverage

- Unit tests present for service layer logic
- Integration tests for repository and controller layers
- Use of Mockito for mocking dependencies
- Test naming follows Given_When_Then or shouldDoX_whenY convention
- No production code skipped from test coverage without justification
- Edge cases and failure paths covered

### 9. Logging & Observability

- Structured logging with appropriate levels (DEBUG, INFO, WARN, ERROR)
- Correlation/trace IDs propagated in logs (MDC context)
- Actuator endpoints configured for health and metrics
- No sensitive data in log messages

### 10. Dependency & Configuration

- No unused dependencies in pom.xml / build.gradle
- Application properties externalized correctly (no env-specific values hardcoded)
- Use of Spring profiles (@Profile, application-{env}.yml)
- Version management via BOM or dependency management block

## Output format

Generate the review report as a structured markdown document saved to
`$ARGUMENTS[0]/REVIEW.md` with the following structure:

### Header

- **Project:** [infer from context or directory name]
- **Review Scope:** [resolved scope]
- **Reviewed By:** Claude (AI Code Reviewer)
- **Date:** [today's date]
- **PRD Alignment:** [Yes / Partial / No — based on loaded context]

### Executive Summary

2-4 sentence summary of overall code health, major risks, and readiness.

- **Overall Score:** [score]/10
- **Verdict:** Approved / Approved with Changes / Requires Rework

### Findings by Severity

Organize findings into four severity tables, each with columns:
`#`, `File`, `Line`, `Issue`, `Recommendation`

- Critical (Must Fix Before Merge)
- Major (Should Fix)
- Minor (Nice to Fix)
- Suggestion (Optional Improvements)

### Dimension Scores

Table with columns: `Dimension`, `Score (/10)`, `Notes` — one row per review dimension.

### PRD & Tech Spec Alignment

List any features or behaviors in PRD/TECH that are missing, incorrectly implemented, or at risk.

### Positive Highlights

Call out 3-5 things done well to reinforce good patterns.

### Action Items

Checkbox list of actionable items derived from findings, with priority (P0/P1/P2).

### Appendix: Files Reviewed

List all files included in the review scope.

---

After generating and saving the report:

- Print a summary of Critical and Major findings to the console
- If any Critical findings exist, output: "MERGE BLOCKED — resolve Critical issues first."
- If only Minor/Suggestions, output: "LGTM with minor suggestions."

Do not fix anything yet. Present the review report and wait for
my confirmation before making any changes.
