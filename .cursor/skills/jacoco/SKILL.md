---
name: jacoco
description: JaCoCo Java code coverage - Maven plugin setup, coverage counters (instruction/branch/complexity/line/method/class), enforcement gates, exclusions, and reading HTML/XML reports. Use when configuring coverage, writing tests for 100% branch coverage, or diagnosing coverage gaps.
metadata:
  version: "1.0.0"
  domain: testing
  triggers: JaCoCo, code coverage, branch coverage, line coverage, jacoco-maven-plugin, coverage report, coverage gate, coverage exclusion, @Generated, missed branches, yellow diamond
  role: specialist
  scope: implementation
  output-format: code
---

# JaCoCo Skill

Production-grade guidance for measuring, enforcing, and improving Java code coverage with JaCoCo in
Maven projects.

## When to use this skill

Use this skill when work includes any of:

- Adding or configuring `jacoco-maven-plugin` in `pom.xml`
- Achieving 100% line or branch coverage for a class
- Interpreting JaCoCo HTML/XML reports (red / yellow / green indicators)
- Adding enforcement gates (`jacoco:check`) that fail the build on low coverage
- Excluding generated code, Lombok, or framework classes from coverage
- Diagnosing why a branch shows yellow (partial) or red (missed) in JaCoCo

---

## Coverage Counters

JaCoCo tracks six metrics derived from bytecode — no source required:

| Counter               | JaCoCo term | What it measures                                                         |
|-----------------------|-------------|--------------------------------------------------------------------------|
| Instructions (C0)     | INSTRUCTION | Individual JVM byte-code instructions executed / missed                  |
| Branches (C1)         | BRANCH      | Decision outcomes in `if` and `switch` statements — every TRUE and FALSE |
| Cyclomatic Complexity | COMPLEXITY  | v(G) = B − D + 1; minimum paths to exercise all branches                 |
| Lines                 | LINE        | Source lines with at least one executed instruction                      |
| Methods               | METHOD      | Non-abstract methods with at least one executed instruction              |
| Classes               | CLASS       | Classes with at least one executed method                                |

> **Branch coverage (C1) is the most actionable metric for unit-test quality.**
> A yellow diamond (⬦) on a line means some branches are covered; red means none are.

### Branch counter specifics

JaCoCo counts branches only for `if` and `switch`. It does **not** count:

- `try/catch` as branches (exception handling is not a branch)
- Short-circuit `&&` / `||` beyond what the compiler emits as jump instructions

Null checks (`== null`, `!= null`), ternary operators, `instanceof`, and string-switch all generate
bytecode `if` instructions that JaCoCo tracks.

---

## Maven Plugin Setup

### Minimal configuration (prepare-agent + report)

```xml
<plugin>
  <groupId>org.jacoco</groupId>
  <artifactId>jacoco-maven-plugin</artifactId>
  <version>0.8.12</version>
  <executions>
    <!-- 1. Attach the JaCoCo agent before tests run -->
    <execution>
      <id>prepare-agent</id>
      <goals><goal>prepare-agent</goal></goals>
    </execution>
    <!-- 2. Generate HTML/XML/CSV report after tests -->
    <execution>
      <id>report</id>
      <phase>verify</phase>
      <goals><goal>report</goal></goals>
    </execution>
  </executions>
</plugin>
```

Run with:

```bash
./mvnw verify              # runs tests + generates report
./mvnw test jacoco:report  # run tests then manually trigger report
```

Report output: `target/site/jacoco/index.html`

### Integration with maven-surefire-plugin

JaCoCo sets the `argLine` property. Use late evaluation to preserve any existing JVM args:

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-surefire-plugin</artifactId>
  <configuration>
    <argLine>@{argLine}</argLine>
  </configuration>
</plugin>
```

> **Critical:** Never set `forkCount=0` or `forkMode=never` — the JaCoCo agent cannot attach and
> no coverage is recorded.

---

## Enforcement Gate (`jacoco:check`)

Fail the build when coverage drops below a threshold:

```xml
<execution>
  <id>check</id>
  <phase>verify</phase>
  <goals><goal>check</goal></goals>
  <configuration>
    <rules>
      <rule>
        <element>BUNDLE</element>           <!-- whole project -->
        <limits>
          <limit>
            <counter>INSTRUCTION</counter>
            <value>COVEREDRATIO</value>
            <minimum>0.80</minimum>         <!-- 80% instruction coverage -->
          </limit>
          <limit>
            <counter>BRANCH</counter>
            <value>COVEREDRATIO</value>
            <minimum>0.75</minimum>         <!-- 75% branch coverage -->
          </limit>
        </limits>
      </rule>
    </rules>
  </configuration>
</execution>
```

**Element types:** `BUNDLE` (whole project), `PACKAGE`, `CLASS`, `SOURCEFILE`, `METHOD`  
**Counter types:** `INSTRUCTION`, `BRANCH`, `COMPLEXITY`, `LINE`, `METHOD`, `CLASS`  
**Value types:** `COVEREDRATIO` (0.0–1.0), `MISSEDCOUNT`, `COVEREDCOUNT`, `TOTALCOUNT`

---

## Exclusions

### Exclude from pom.xml report

```xml
<configuration>
  <excludes>
    <!-- Lombok-generated model classes -->
    <exclude>**/model/**/*.class</exclude>
    <!-- MapStruct-generated mappers -->
    <exclude>**/mapper/**/*Impl.class</exclude>
    <!-- Spring Boot auto-configuration -->
    <exclude>**/config/SpringBootApp.class</exclude>
    <!-- Vaadin-generated UI push stubs -->
    <exclude>**/ui/**/*$*</exclude>
  </excludes>
</configuration>
```

### Exclude with `@Generated` annotation

Mark generated or boilerplate code so JaCoCo skips it:

```java
import javax.annotation.processing.Generated;

@Generated("lombok")
public class SomeGeneratedClass { ... }
```

Or for individual methods:

```java
@Generated("lombok")
public String toString() { ... }
```

> JaCoCo recognizes any annotation named `Generated` (any package) since 0.8.2.

### Common exclusion patterns for this project

```xml
<excludes>
  <!-- Lombok models/entities (no business logic) -->
  <exclude>**/model/*.class</exclude>
  <!-- Spring Boot application entry point -->
  <exclude>**/Application.class</exclude>
  <!-- Vaadin anonymous UI classes -->
  <exclude>**/*$*.class</exclude>
  <!-- Exception/DTO classes with no logic -->
  <exclude>**/exception/*.class</exclude>
  <exclude>**/dto/*.class</exclude>
</excludes>
```

---

## Reading Reports

### HTML report indicators

| Color  | Symbol     | Meaning                                           |
|--------|------------|---------------------------------------------------|
| Green  | ◆ solid    | Full coverage — all branches executed             |
| Yellow | ◆ hollow   | Partial coverage — some branches missed           |
| Red    | ◆ hollow   | No coverage — no branch in this line was executed |
| Green  | background | Full line coverage                                |
| Yellow | background | Partial line coverage                             |
| Red    | background | No line coverage                                  |

### XML report for CI parsing

The XML report at `target/site/jacoco/jacoco.xml` is machine-readable. Structure:

```xml
<report name="autoshop">
  <package name="com/imobil/autoshop/service">
    <class name="com/imobil/autoshop/service/RepairJobService"
           sourcefilename="RepairJobService.java">
      <method name="transitionStatus" desc="..." line="45">
        <counter type="INSTRUCTION" missed="0" covered="42"/>
        <counter type="BRANCH"      missed="2" covered="6"/>
        ...
      </method>
    </class>
  </package>
</report>
```

---

## Writing Tests for 100% Branch Coverage

### The branch coverage checklist

Every decision point creates two branches — both must be exercised:

| Source construct                         | Branches required                                     |
|------------------------------------------|-------------------------------------------------------|
| `if (condition)`                         | condition=true AND condition=false                    |
| `if (a && b)`                            | (T,T), (T,F), (F,_) — at least 3 test cases           |
| `if (a \|\| b)`                          | (F,F), (F,T), (T,_) — at least 3 test cases           |
| `condition ? x : y`                      | condition=true AND condition=false                    |
| `switch (value) { case A: case B: ... }` | one test per case + default                           |
| `x != null ? x.method() : default`       | x=null AND x=non-null                                 |
| `Optional.isPresent()`                   | present=true AND present=false                        |
| `for (...) { body }`                     | list empty (0 iterations) AND list non-empty (≥1)     |
| `while (condition)`                      | condition never true AND condition true at least once |
| `instanceof`                             | matching type AND non-matching type                   |

### Patterns for missed branches

```java
// ── MISSED: null check ───────────────────────────────────────────────────────
// Source: if (input == null) throw new IllegalArgumentException(...)
// Add test for null path:
@Test
void method_whenInputIsNull_thenThrowsIllegalArgument() {
    assertThrows(IllegalArgumentException.class, () -> service.method(null));
}

// ── MISSED: Optional.empty() ─────────────────────────────────────────────────
// Source: return repo.findById(id).orElseThrow(() -> new NotFoundException(...))
// Add test for empty Optional:
@Test
void method_whenEntityNotFound_thenThrowsNotFoundException() {
    when(repo.findById("x")).thenReturn(Optional.empty());
    assertThrows(NotFoundException.class, () -> service.method("x"));
}

// ── MISSED: catch block ──────────────────────────────────────────────────────
// Source: try { ... } catch (IOException e) { throw new ServiceException(e); }
// Add test that triggers the catch:
@Test
void method_whenIoExceptionOccurs_thenThrowsServiceException() {
    doThrow(new IOException("disk error")).when(dep).write(any());
    assertThrows(ServiceException.class, () -> service.method(input));
}

// ── MISSED: short-circuit && ─────────────────────────────────────────────────
// Source: if (a != null && a.isValid()) { ... }
// Need three tests: (null), (non-null, invalid), (non-null, valid)
@Test void method_whenAIsNull_thenSkips() { ... }
@Test void method_whenAIsInvalid_thenSkips() { ... }
@Test void method_whenAIsValid_thenProcesses() { ... }

// ── MISSED: for-loop on empty list ───────────────────────────────────────────
@Test
void process_whenListEmpty_thenNoInteractions() {
    service.process(List.of());
    verifyNoInteractions(dep);
}
```

### Lombok-generated code

JaCoCo instruments getter/setter/equals/hashCode/toString generated by Lombok. These add noise
without meaningful test value. Suppress with:

```java
// On the entity/model class:
@lombok.Generated  // since Lombok 1.18.14 — JaCoCo respects this annotation
public class RepairJob { ... }
```

Or exclude the entire model package in `pom.xml` (preferred for entities/DTOs):

```xml
<exclude>**/model/**/*.class</exclude>
```

---

## Running Coverage Locally

```bash
# Run tests and generate report
./mvnw verify

# Open report in browser (macOS)
open target/site/jacoco/index.html

# Check coverage without failing on threshold
./mvnw test jacoco:report

# Skip coverage check (emergency)
./mvnw verify -Djacoco.skip=true
```

---

## Diagnosing Common Coverage Issues

| Symptom                                       | Likely cause                            | Fix                                                                        |
|-----------------------------------------------|-----------------------------------------|----------------------------------------------------------------------------|
| 0% coverage on all classes                    | JaCoCo agent not attached (forkCount=0) | Add `@{argLine}` to surefire; remove `forkCount=0`                         |
| Yellow diamond on `if (a != null && b)`       | Only one side of `&&` tested            | Add test where first condition is false/null                               |
| Yellow on `return list.isEmpty() ? x : y`     | Only one outcome of ternary tested      | Add test for both empty and non-empty list                                 |
| Red on a `catch` block                        | No test triggers the exception          | Add `doThrow(...)` test                                                    |
| Coverage drops on `equals/hashCode`           | Lombok generated methods not excluded   | Add `@lombok.Generated` or exclude model package                           |
| Green lines but yellow branch on switch       | `default` case never exercised          | Add test for an unlisted switch value                                      |
| Coverage missing after `@SpringBootTest` test | Integration test forks its own JVM      | Configure `jacoco:prepare-agent-integration` + `jacoco:report-integration` |

---

## Full `pom.xml` Plugin Block (Reference)

```xml
<plugin>
  <groupId>org.jacoco</groupId>
  <artifactId>jacoco-maven-plugin</artifactId>
  <version>0.8.12</version>
  <configuration>
    <excludes>
      <exclude>**/model/*.class</exclude>
      <exclude>**/Application.class</exclude>
      <exclude>**/*$*.class</exclude>
    </excludes>
  </configuration>
  <executions>
    <execution>
      <id>prepare-agent</id>
      <goals><goal>prepare-agent</goal></goals>
    </execution>
    <execution>
      <id>report</id>
      <phase>verify</phase>
      <goals><goal>report</goal></goals>
    </execution>
    <execution>
      <id>check</id>
      <phase>verify</phase>
      <goals><goal>check</goal></goals>
      <configuration>
        <rules>
          <rule>
            <element>BUNDLE</element>
            <limits>
              <limit>
                <counter>INSTRUCTION</counter>
                <value>COVEREDRATIO</value>
                <minimum>0.80</minimum>
              </limit>
              <limit>
                <counter>BRANCH</counter>
                <value>COVEREDRATIO</value>
                <minimum>0.75</minimum>
              </limit>
            </limits>
          </rule>
        </rules>
      </configuration>
    </execution>
  </executions>
</plugin>
```
