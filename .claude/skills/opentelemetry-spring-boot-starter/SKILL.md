---
name: opentelemetry-spring-boot-starter
description: OpenTelemetry Spring Boot starter setup and operations - traces, metrics, logs, declarative config, and instrumentation tuning for Spring Boot services.
metadata:
  version: "1.0.0"
  domain: observability
  triggers: OpenTelemetry Spring Boot starter, otel.*, tracing, metrics, logs, WithSpan, OTLP exporter, declarative configuration, instrumentation toggles
  role: specialist
  scope: implementation
  output-format: code
---

# OpenTelemetry Spring Boot Starter Skill

Production-oriented guidance for instrumenting Spring Boot apps with the OpenTelemetry Spring Boot
starter.

## When to use this skill

Use this skill when work includes any of:

- Adding OpenTelemetry to Spring Boot without the Java agent
- Configuring `otel.*` properties in `application.yaml` / `application.properties`
- Declarative OpenTelemetry configuration (`otel.file_format`)
- Custom spans/metrics via API or `@WithSpan`
- Exporter, sampler, resource, propagator, or instrumentation toggles
- Log correlation and log appender instrumentation

## Starter vs Java agent

Prefer the Java agent when possible because it has broader out-of-the-box instrumentation.

Prefer the Spring Boot starter when you need:

- Native image support
- Lower startup overhead
- Coexistence with another Java monitoring agent
- First-class Spring config file driven setup
- Declarative YAML config embedded in `application.yaml`

## Compatibility and dependencies

- Starter compatibility: Spring Boot 2.6+ and 3.1+, including native image scenarios.
- Import `io.opentelemetry.instrumentation:opentelemetry-instrumentation-bom`.
- Maven BOM ordering: OpenTelemetry BOMs must be imported before `spring-boot-dependencies`.
- Add starter dependency:
    - `io.opentelemetry.instrumentation:opentelemetry-spring-boot-starter`
- Keep versions aligned through the BOM instead of pinning mixed individual artifacts.

## Configuration modes

### 1. Standard Spring properties mode

Use `application.yaml`, `application.properties`, env vars, and system properties (`otel.*`).

Examples:

- `otel.sdk.disabled=true` to disable SDK in property mode
- `OTEL_RESOURCE_ATTRIBUTES=deployment.environment=prod,service.name=my-app`

### 2. Declarative configuration mode

Enable by setting:

```yaml
otel:
  file_format: "1.0"
```

Key rules:

- Experimental feature.
- Supported in starter `2.26.0+`.
- Use Spring placeholder syntax `${VAR:default}` (single colon), not agent-style `${VAR:-default}`.
- Duration values are milliseconds only (e.g. `5000`, not `5s`).
- Disable key changes from `otel.sdk.disabled` to `otel.disabled`.

### 3. Programmatic configuration mode

Use `AutoConfigurationCustomizerProvider` for advanced non-declarative scenarios.

- Works for custom sampler/exporter/resource/processor customization.
- Not compatible with declarative configuration mode.
- In declarative mode use `DeclarativeConfigurationCustomizerProvider` / component provider APIs.

## Instrumentation control

Default starter instrumentation includes JDBC, Logback, Logback MDC, Spring Web/WebMVC/WebFlux,
Kafka, MongoDB, and R2DBC; Micrometer bridge is disabled by default.

Property mode patterns:

- Disable one:
    - `otel.instrumentation.logback-appender.enabled=false`
- Enable only selected:
    - `otel.instrumentation.common.default-enabled=false`
    - then set selected `otel.instrumentation.<name>.enabled=true`

Declarative mode patterns:

- Centralized instrumentation lists under:
    - `otel.distribution.spring_starter.instrumentation`
- Names are `snake_case` (for example `logback_appender`, `spring_webmvc`)
- Use `default_enabled`, `enabled`, and `disabled` lists.

## Instrumentation mapping rules (important)

For starter properties to declarative config:

1. Enable/disable is centralized:
    - `otel.instrumentation.<name>.enabled` ->
      `otel.distribution.spring_starter.instrumentation.enabled/disabled`
2. Non-enable settings map under:
    - `otel.instrumentation/development.java.*`
3. Replace kebab-case `-` with snake_case `_`.
4. Some options are special-cased (not simple mechanical mapping), especially HTTP and DB sanitizer
   keys.

## Resource and service identity

Starter includes standard Java resource providers and starter-specific providers:

- Distribution provider sets:
    - `telemetry.distro.name=opentelemetry-spring-boot-starter`
    - `telemetry.distro.version=<starter version>`
- Spring resource provider can infer:
    - `service.name` from `spring.application.name` or build metadata
    - `service.version` from `build-info.properties`

Service name precedence (property mode):

1. `otel.service.name` / `OTEL_SERVICE_NAME`
2. `service.name` in `otel.resource.attributes` / `OTEL_RESOURCE_ATTRIBUTES`
3. `spring.application.name`
4. `build-info.properties`
5. `Implementation-Title` manifest
6. fallback `unknown_service:java`

Tip: generate `build-info.properties` via Spring Boot build plugin `build-info`.

## Manual extension options

### OpenTelemetry API injection

Starter exposes `OpenTelemetry` as a Spring bean. Inject it to get:

- `Tracer` for manual spans
- `Meter` for custom metrics

### Annotation-based spans

Use:

- `@WithSpan`
- `@SpanAttribute`

Requirements and caveats:

- Add `spring-boot-starter-aop`.
- Behavior is proxy-based (Spring AOP); internal self-invocation does not trigger annotation advice.
- Disable annotation instrumentation with:
    - property mode: `otel.instrumentation.annotations.enabled=false`
    - declarative mode: disable `annotations` in centralized instrumentation list.

## Logging and extra instrumentation

- Logback instrumentation is included in starter controls.
- Log4j2 can be added with OTel appender and configured via:
    - `otel.instrumentation.log4j-appender.enabled` (property mode)
    - or declarative centralized disable/enable lists.
- For correlation, ensure MDC propagation and avoid logging sensitive data.

## HTTP, DB, and messaging tuning

For HTTP instrumentation (Spring Web/WebMVC/WebFlux), align with Java agent options for:

- Captured request/response headers
- Known HTTP methods
- Experimental HTTP telemetry

For DB/Mongo/R2DBC:

- Keep statement sanitizer enabled unless there is a strong reason not to.

For Kafka:

- Enable experimental span attributes only when needed and measured.

## Exporters and alternatives

- OTLP exporters can be configured by properties, declarative schema, or programmatic customizers.
- Zipkin exporter can be added as dependency and wired through starter autoconfiguration.

## Implementation checklist

1. Pick mode: property, declarative, or programmatic (do not mix incompatible parts).
2. Add BOM + starter dependency with aligned versions.
3. Set `service.name` and core resource attributes explicitly.
4. Configure exporter endpoint(s) and propagators.
5. Verify instrumentation defaults and disable noisy or redundant instrumentations.
6. Add targeted `@WithSpan` or manual spans only for gaps.
7. Validate logs do not leak secrets/PII and include correlation metadata.

## Common mistakes to avoid

- Mixing declarative config with `AutoConfigurationCustomizerProvider`.
- Using wrong placeholder syntax in declarative Spring YAML.
- Forgetting AOP dependency for `@WithSpan`.
- Assuming annotation-based tracing works for self-invoked methods.
- Mixing kebab-case names in declarative instrumentation lists.
- Overriding BOM-managed versions ad hoc.

