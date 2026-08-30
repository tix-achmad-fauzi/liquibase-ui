# Create Unit Test Command

# Usage:

```
create-unit-test {SOURCE_FILE.java} {UNIT_TEST_FILE.java}
```

## Arguments

$ARGUMENTS contains:

- 0 → {SOURCE_FILE.java}
- 1 → {UNIT_TEST_FILE.java}

## Skills

Before writing tests, read and apply the patterns from these skill files:

- **Always load:**
    - `.cursor/skills/spring-boot/SKILL.md` — Spring Boot testing overview
    - `.cursor/skills/spring-boot/references/testing.md` — JUnit 5, Mockito, MockMvc, slice tests,
      and testing best practices
    - `.cursor/skills/jacoco/SKILL.md` — JaCoCo coverage counters, branch coverage checklist,
      exclusion patterns, and reading HTML/XML reports
- **Conditionally load:**
    - `.cursor/skills/ui-unit-testing/SKILL.md` — If the source file is a Vaadin Flow view or UI
      component
    - `.cursor/skills/i18n-localization/SKILL.md` — If the source file uses `getTranslation()`,
      `LocaleChangeObserver`, or translation bundles
    - `.cursor/skills/opentelemetry-spring-boot-starter/SKILL.md` — If the source file uses
      OpenTelemetry API, `@WithSpan`, MDC/trace correlation, or has behavior gated by `otel.*`
      configuration
    - `.cursor/skills/boot-ui/SKILL.md` — If the source file or behavior under test includes
      BootUI endpoints, `bootui.*` properties, BootUI safety guards, or MCP/advisor tool flows
    - `.cursor/skills/resend/SKILL.md` — If the source file uses Resend (`com.resend`), email
      send/batch helpers, idempotency keys, or Resend/Svix webhook verification
    - `.cursor/skills/xendit/SKILL.md` — If the source file uses XenditClient, BillingService,
      XenditWebhookController, or billing invoice payment handling
    - `.cursor/skills/javafx-testing-packaging-distribution/SKILL.md` — If the source file is a
      JavaFX view, control, scene, or packaging/distribution class
    - `.cursor/skills/index.json` — JavaFX skill catalog; if the source involves JavaFX UI, FXML,
      CSS, bindings, or FX-thread behavior, load the matching `javafx-*` skills under
      `.cursor/skills/`

---

## Input

Parse the two file paths from: `$ARGUMENTS`

- 0 → SOURCE_FILE (the Java class under test)
- 1 → UNIT_TEST_FILE (the output path where the new test file will be written)

---

You are a senior Java engineer specializing in Spring Boot testing and JaCoCo coverage.

Your task is to **create a brand-new unit test file from scratch** that achieves **100% JaCoCo
coverage** for the given source file.
---

## Phase 1 — Deep Source Analysis

Read SOURCE_FILE completely. Extract and document the following:

### Class Metadata

- Package declaration
- Class name and type (`@Service`, `@RestController`, `@Component`, `@Repository`, `@Configuration`,
  etc.)
- All class-level annotations
- All injected dependencies (`@Autowired`, constructor injection, `@Value` fields)
- Lombok annotations in use (`@Data`, `@Builder`, `@RequiredArgsConstructor`, etc.)

### Method Inventory

For every method (including private helpers), produce this inventory:

| Method     | Visibility | Return Type | Parameters  | Throws            | Branch Count |
|------------|------------|-------------|-------------|-------------------|--------------|
| methodName | public     | String      | (String id) | NotFoundException | 3            |

### Branch Catalog

List every decision point in the source code — this is your coverage checklist:

- Every `if` / `else if` / `else` block → TRUE path + FALSE path
- Every ternary `(cond ? a : b)` → both outcomes
- Every `switch` / `switch expression` → every `case` + `default`
- Every `try` / `catch` / `finally` → happy path + each exception path
- Every `&&` / `||` short-circuit expression → all truth-table outcomes
- Every null check (`== null`, `!= null`, `Objects.requireNonNull`) → null + non-null
- Every `Optional` → `.isPresent()` true + `.isPresent()` false
- Every `for` / `while` / `do-while` / `Stream` → zero-iteration + one-or-more
- Every early `return` statement → the condition that triggers it
- Every `throw` statement → the condition that triggers it

Output this full catalog before writing any test code.

---

## Phase 2 — Test Strategy Selection

Based on the class type identified in Phase 1, select the correct testing strategy:

### Strategy A — Pure Unit Test (for `@Service`, `@Component`, plain classes)

```java

@ExtendWith(MockitoExtension.class)
class SourceClassTest {

  @Mock
  DependencyA depA;
  @Mock
  DependencyB depB;
  @InjectMocks
  SourceClass underTest;
}
```

### Strategy B — Web Layer Test (for `@RestController`, `@Controller`)

```java

@WebMvcTest(SourceController.class)
class SourceControllerTest {

  @Autowired
  MockMvc mockMvc;
  @MockBean
  ServiceDependency service;
}
```

### Strategy C — Repository Test (for `@Repository` with custom queries)

```java

@DataJpaTest
class SourceRepositoryTest {

  @Autowired
  TestEntityManager em;
  @Autowired
  SourceRepository repository;
}
```

### Strategy D — Configuration / Bean Test (for `@Configuration`)

```java

@ExtendWith(MockitoExtension.class)
class SourceConfigTest {
  // test bean instantiation and wiring
}
```

State which strategy you selected and why.

---

## Phase 3 — Test Case Design

Using the Branch Catalog from Phase 1, design one test case per scenario.
Group tests by method. Use this naming convention strictly:

```
methodName_whenCondition_thenExpectedOutcome()
```

Produce a test plan table before writing code:

| Test Method Name                                    | Covers Branch                | Expected Outcome                |
|-----------------------------------------------------|------------------------------|---------------------------------|
| findById_whenIdExists_thenReturnsEntity             | Optional.isPresent() = true  | returns mapped DTO              |
| findById_whenIdNotFound_thenThrowsNotFoundException | Optional.isPresent() = false | throws NotFoundException        |
| save_whenInputIsNull_thenThrowsIllegalArgument      | null check = null            | throws IllegalArgumentException |
| save_whenInputIsValid_thenPersistsAndReturns        | null check = non-null        | returns saved entity            |

---

## Phase 4 — Write the Test File

Generate the complete, ready-to-compile test file following all rules below.

### Structure Template

```java
package com.example.same.

package.as.source;

// --- standard imports ---
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
// --- domain imports ---

@ExtendWith(MockitoExtension.class)          // adjust per strategy
class {SourceClass}

Test {

  // ── Mocks ────────────────────────────────────────────────────────────────
  @Mock private DependencyA depA;

  // ── Subject Under Test ───────────────────────────────────────────────────
  @InjectMocks private SourceClass underTest;

  // ── Fixtures ─────────────────────────────────────────────────────────────
  private static final String VALID_ID = "test-id-001";

  // ── Tests: methodName() ──────────────────────────────────────────────────

  @Test
  void methodName_whenCondition_thenExpectedOutcome () {
    // Arrange
    when(depA.call(any())).thenReturn(someValue);

    // Act
    var result = underTest.methodName(VALID_ID);

    // Assert
    assertThat(result).isNotNull();
    verify(depA).call(VALID_ID);
  }
}
```

### Mandatory Coding Rules

1. **JUnit 5 only** — use `@Test`, `@ParameterizedTest`, `@BeforeEach`, `@AfterEach`. No JUnit 4.
2. **Mockito for mocking** — `@Mock`, `@InjectMocks`, `when/thenReturn`, `doThrow`, `verify`,
   `ArgumentCaptor`.
3. **AssertJ for assertions** — `assertThat(...).isEqualTo(...)`. Use `assertThrows` from JUnit 5
   for exceptions.
4. **AAA layout** — every test has exactly three sections: `// Arrange`, `// Act`, `// Assert`.
5. **One scenario per test** — no branching, no loops, no conditionals inside test methods.
6. **Parameterized tests** — use `@ParameterizedTest` + `@CsvSource` or `@MethodSource` for
   data-driven scenarios.
7. **Exception assertions**:
   ```java
   var ex = assertThrows(NotFoundException.class, () -> underTest.findById("bad-id"));
   assertThat(ex.getMessage()).contains("bad-id");
   ```
8. **Void methods** — use `verify(mock).method(expectedArg)` + `verifyNoMoreInteractions(mock)`.
9. **ArgumentCaptor** for complex object assertions:
   ```java
   var captor = ArgumentCaptor.forClass(Entity.class);
   verify(repo).save(captor.capture());
   assertThat(captor.getValue().getName()).isEqualTo("expected");
   ```
10. **Static methods** — use `Mockito.mockStatic(TargetClass.class)` in a try-with-resources block.
    Do NOT use PowerMock.
11. **`@Value` fields** — inject via `ReflectionTestUtils.setField(underTest, "fieldName", value)`
    in `@BeforeEach`.
12. **No `@SpringBootTest`** — this is a unit test, no Spring context loading.
13. **No `@Autowired`** in pure unit tests — use constructor or `@InjectMocks`.
14. **Import hygiene** — add every required import, remove all unused ones.
15. **Same package** — test class package must mirror the source class package.
16. **Test class name** — must be `{SourceClassName}Test`.

### Branch-Specific Patterns

```java
// ── if/else ──────────────────────────────────────────────────────────────────
@Test
void method_whenFlagTrue_thenBranchA() { /* true path  */ }

@Test
void method_whenFlagFalse_thenBranchB() { /* false path */ }

// ── Optional ─────────────────────────────────────────────────────────────────
@Test
void method_whenEntityExists_thenReturnsDto() {
  when(repo.findById(ID)).thenReturn(Optional.of(entity));
}

@Test
void method_whenEntityMissing_thenThrows() {
  when(repo.findById(ID)).thenReturn(Optional.empty());
  assertThrows(NotFoundException.class, () -> underTest.method(ID));
}

// ── try/catch ────────────────────────────────────────────────────────────────
@Test
void method_whenDepThrows_thenHandlesGracefully() {
  doThrow(new RuntimeException("db error")).when(dep).call();
  assertThrows(ServiceException.class, () -> underTest.method(INPUT));
}

// ── null check ───────────────────────────────────────────────────────────────
@Test
void method_whenInputNull_thenThrowsIllegalArgument() {
  assertThrows(IllegalArgumentException.class, () -> underTest.method(null));
}

// ── loop zero vs non-zero ────────────────────────────────────────────────────
@Test
void method_whenListEmpty_thenReturnsEmptyResult() { /* [] input */ }

@Test
void method_whenListHasItems_thenProcessesEach() { /* [a,b] input */ }

// ── switch ───────────────────────────────────────────────────────────────────
@ParameterizedTest
@CsvSource({"ROLE_ADMIN,200", "ROLE_USER,403", "ROLE_GUEST,401"})
void method_whenRole_thenReturnsExpectedStatus(String role, int expectedStatus) { ...}
```

---

## Phase 5 — Self-Verification Checklist

Before finalizing output, run through this checklist mentally:

**Coverage completeness**

- [ ] Every public method has at least one test
- [ ] Every `if` has both a TRUE-path test and a FALSE-path test
- [ ] Every `catch` block has a test that triggers the exception
- [ ] Every `throw` statement has a test that hits it
- [ ] Every `Optional` has both `.isPresent()=true` and `.isPresent()=false` tests
- [ ] Every `switch case` including `default` has a test
- [ ] Every loop has a zero-iteration test and a non-zero-iteration test
- [ ] Every `null` check has a null test and a non-null test
- [ ] Every early `return` has a test that triggers it

**Code quality**

- [ ] File compiles — all classes imported, no missing symbols
- [ ] Test class is in the correct package
- [ ] No JUnit 4 annotations (`@RunWith`, `@Before`, `@After`)
- [ ] No `@SpringBootTest`
- [ ] All assertions use AssertJ or JUnit 5 `assertThrows`
- [ ] No logic (if/for/while) inside test methods
- [ ] AAA structure (`// Arrange`, `// Act`, `// Assert`) present in every test

If any item is unchecked, fix it before outputting.

---

## Phase 6 — Output

Deliver the response in this exact structure:

### 1. Source Analysis Summary

- Class type and selected test strategy
- Full method inventory table
- Complete branch catalog (numbered list)

### 2. Test Plan

The full test plan table from Phase 3 (method name → branch covered → expected outcome).

### 3. Generated Test File

The complete test file wrapped in a single ```java code block, ready to save at the path given by
the second argument.

### 4. JaCoCo Coverage Projection

| Method     | Line Coverage | Branch Coverage | Notes                       |
|------------|---------------|-----------------|-----------------------------|
| findById() | ✅ 100%        | ✅ 100%          | Both Optional paths covered |
| save()     | ✅ 100%        | ✅ 100%          | Null + valid input covered  |

### 5. Known Exclusions (if any)

List any coverage items that cannot be reached via unit tests (Lombok-generated code, framework
proxies, etc.) and provide the appropriate JaCoCo suppression:

```java
// In pom.xml jacoco config — exclude Lombok-generated classes
<exclude>**/model/*</exclude>

// Or use @Generated on the class/method to signal JaCoCo to skip it
```

---

## Constraints

- Do NOT modify SOURCE_FILE under any circumstances.
- Do NOT create integration tests — pure unit tests only.
- Do NOT use PowerMock, EasyMock, or JMockit.
- Do NOT use `@SpringBootTest`, embedded databases, or real HTTP clients.
- The output file path must exactly match the second argument provided.
- All tests must pass independently (no test order dependency).