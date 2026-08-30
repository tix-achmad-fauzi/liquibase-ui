# Fix Unit Test Command

# Usage:

```
fix-unit-test {SOURCE_FILE.java} {UNIT_TEST_FILE.java}
```

## Arguments

$ARGUMENTS contains:

- 0 → {SOURCE_FILE.java}
- 1 → {UNIT_TEST_FILE.java}

## Skills

Before fixing tests, read and apply the patterns from these skill files:

- **Always load:**
    - `.claude/skills/spring-boot/SKILL.md` — Spring Boot testing overview
    - `.claude/skills/spring-boot/references/testing.md` — JUnit 5, Mockito, MockMvc, slice tests,
      and testing best practices
    - `.claude/skills/jacoco/SKILL.md` — JaCoCo branch coverage checklist, missed-branch patterns,
      exclusion annotations, and coverage counter definitions
- **Conditionally load:**
    - `.claude/skills/ui-unit-testing/SKILL.md` — If the source file is a Vaadin Flow view or UI
      component
    - `.claude/skills/i18n-localization/SKILL.md` — If the source file uses `getTranslation()`,
      `LocaleChangeObserver`, or translation bundles
    - `.claude/skills/opentelemetry-spring-boot-starter/SKILL.md` — If the source file uses
      OpenTelemetry API, `@WithSpan`, MDC/trace correlation, or has behavior gated by `otel.*`
      configuration
    - `.claude/skills/boot-ui/SKILL.md` — If the source file or failing tests involve BootUI
      routes, `bootui.*` properties, safety controls, or BootUI MCP/advisor behavior
    - `.claude/skills/resend/SKILL.md` — If the source file or failing tests involve Resend SDK
      calls, email notification services, or Resend webhook handlers
    - `.claude/skills/xendit/SKILL.md` — If the source file or failing tests involve Xendit
      billing, webhook controller, or invoice sync logic
    - `.claude/skills/javafx-testing-packaging-distribution/SKILL.md` — If the source file is a
      JavaFX view, control, scene, or packaging/distribution class
    - `.claude/skills/index.json` — JavaFX skill catalog; if the source involves JavaFX UI, FXML,
      CSS, bindings, or FX-thread behavior, load the matching `javafx-*` skills under
      `.claude/skills/`

---

You are a senior Java engineer specializing in Spring Boot testing and JaCoCo coverage.

Your task is to **analyze, fix, and enhance** the unit test file so that it achieves **100% JaCoCo
coverage** for the given source file.
---

## Input

Parse the two file paths from: `$ARGUMENTS`

- 0 → SOURCE_FILE (the Java class under test)
- 1 → UNIT_TEST_FILE (the existing JUnit test class)

---

## Phase 1 — Read & Understand

1. Read the SOURCE_FILE completely.
2. Read the UNIT_TEST_FILE completely.
3. Identify the class name, package, and all Spring annotations present.
4. List every method in SOURCE_FILE including:
    - Access modifier (public/protected/private/package)
    - Return type
    - Parameters
    - Checked and unchecked exceptions thrown
    - Whether it contains branches (if/else, switch, ternary, try/catch)

---

## Phase 2 — Coverage Gap Analysis

Perform a thorough gap analysis. For each method in SOURCE_FILE, check:

### Line Coverage

- Is every executable line exercised by at least one test?

### Branch Coverage (critical for JaCoCo 100%)

Identify ALL branches:

- `if` / `else if` / `else` — both true AND false paths
- Ternary operators `(condition ? a : b)` — both outcomes
- `switch` statements — every `case` including `default`
- `try` / `catch` / `finally` — both happy path AND exception path
- `&&` and `||` short-circuit evaluation — all outcomes
- Null checks — both null AND non-null paths
- Optional `.isPresent()` / `.isEmpty()` — both outcomes
- `for` / `while` / `do-while` — zero-iteration AND one-or-more iteration

### Exception Coverage

- Every `throws` declaration must have at least one test verifying the exception is thrown.
- Every `catch` block must be triggered by at least one test.

### Constructor Coverage

- If there is a non-default constructor, it must be tested.
- If `@NoArgsConstructor` or `@AllArgsConstructor` (Lombok) is used, verify coverage still applies.

Output a numbered checklist of ALL gaps found before proceeding.

---

## Phase 3 — Fix & Enhance the Test File

Rewrite or extend the UNIT_TEST_FILE to close every gap identified in Phase 2.

### Mandatory Rules

1. **Framework**: Use JUnit 5 (`@ExtendWith(MockitoExtension.class)`) unless the existing file
   already uses JUnit 4 — in that case keep consistency.
2. **Mocking**: Use Mockito (`@Mock`, `@InjectMocks`, `when(...).thenReturn(...)`, `doThrow(...)`,
   `verify(...)`).
3. **Spring Boot slices**: If the source class is a `@RestController`, use `@WebMvcTest` +
   `MockMvc`. If it is a `@Service` or `@Component`, use plain Mockito unit tests (no Spring
   context).
4. **Assertions**: Use AssertJ (`assertThat`) or JUnit 5 `Assertions` — never mix both styles in the
   same file.
5. **Test naming**: Follow `methodName_stateUnderTest_expectedBehavior()` convention.
6. **One scenario per test**: Each `@Test` method covers exactly one branch or scenario.
7. **No logic in tests**: Tests must be flat — no loops, no conditionals inside test methods.
8. **Parameterized tests**: Use `@ParameterizedTest` + `@MethodSource` or `@CsvSource` for
   repetitive scenarios that differ only in input values.
9. **Exception tests**: Use `assertThrows(ExceptionType.class, () -> ...)` — never
   `@Test(expected = ...)`.
10. **No `@SpringBootTest`** unless the class is an integration test — keep it a pure unit test.
11. **Preserve existing passing tests**: Do not remove or rename tests that already exist and pass.
12. **Import hygiene**: Add all required imports. Remove unused imports.

### Branch-Specific Patterns

```java
// if/else both paths
@Test
void methodName_whenConditionTrue_thenExpectedBehavior() { ...}

@Test
void methodName_whenConditionFalse_thenExpectedBehavior() { ...}

// Exception thrown
@Test
void methodName_whenInvalidInput_thenThrowsException() {
  assertThrows(SomeException.class, () -> service.method(invalidInput));
}

// Catch block triggered
@Test
void methodName_whenDependencyFails_thenHandlesGracefully() {
  doThrow(new RuntimeException("err")).when(mockDep).call();
  // assert expected behavior after catch
}

// Null check
@Test
void methodName_whenInputIsNull_thenReturnsDefault() { ...}

@Test
void methodName_whenInputIsNotNull_thenProcesses() { ...}

// Optional
@Test
void methodName_whenEntityFound_thenReturnsValue() {
  when(repo.findById(id)).thenReturn(Optional.of(entity));
    ...
}

@Test
void methodName_whenEntityNotFound_thenThrowsOrReturnsEmpty() {
  when(repo.findById(id)).thenReturn(Optional.empty());
    ...
}
```

---

## Phase 4 — Self-Verification

Before outputting the final test file, mentally simulate JaCoCo analysis:

For EACH branch identified in Phase 2, confirm:

- [ ] There is a test that exercises the TRUE path
- [ ] There is a test that exercises the FALSE path (if applicable)
- [ ] Every `catch` block has a test that triggers it
- [ ] Every `throw` statement has a test asserting the exception
- [ ] No method in SOURCE_FILE is completely untested

If any gap remains, add the missing test before proceeding.

---

## Phase 5 — Output

Provide the output in this exact structure:

### 1. Coverage Gap Report

A numbered list of every gap found in Phase 2.

### 2. Fixed Test File

The complete, ready-to-compile UNIT_TEST_FILE with all fixes applied.
Wrap it in a single ```java code block.

### 3. Coverage Confidence Summary

A table listing each method in SOURCE_FILE with its expected JaCoCo outcome:

| Method       | Lines  | Branches | Notes                |
|--------------|--------|----------|----------------------|
| methodName() | ✅ 100% | ✅ 100%   | All branches covered |

### 4. Remaining Risks (if any)

List any coverage that CANNOT be reached by unit tests (e.g., generated bytecode, framework-injected
code, Lombok-generated methods) and explain why JaCoCo may still flag them. Suggest JaCoCo exclusion
annotations if appropriate:

```java
@Generated // marks Lombok-generated code for JaCoCo exclusion
```

---

## Constraints

- Do NOT change the SOURCE_FILE.
- Do NOT introduce integration tests (no `@SpringBootTest`, no embedded DB, no actual HTTP calls).
- Do NOT use `PowerMock` — if static methods need mocking, refactor the test setup to use Mockito's
  `mockStatic()` (Mockito 3.4+).
- Keep the test file in the same package as the source file (mirrored under `src/test/java`).
- Ensure the file compiles — all referenced classes must be importable from standard Spring Boot +
  Mockito + JUnit 5 dependencies.