---
name: boot-ui
description: BootUI integration and operations for Spring Boot 4 and Quarkus - local developer console setup, safety model, panels, properties, and MCP agent workflows.
metadata:
  version: "1.0.0"
  domain: developer-tooling
  triggers: BootUI, /bootui, /bootui/api, bootui.*, bootui.mcp.enabled, /bootui/api/mcp, BootUI advisors, Coffilot
  role: specialist
  scope: implementation
  output-format: code
---

# BootUI Skill

Practical guidance for integrating and operating BootUI as a local-only developer console for Spring
Boot 4 (servlet or WebFlux) and Quarkus.

## When to use this skill

Use this skill when work includes:

- Adding BootUI to a Spring Boot 4 or Quarkus application
- Configuring `bootui.*` properties (activation, safety, panel access, read-only)
- Working with BootUI paths (`/bootui`, `/bootui/api/**`)
- Enabling or consuming the BootUI MCP server (`POST /bootui/api/mcp`)
- Using BootUI advisor scans in fix-and-rescan workflows
- Integrating BootUI with Coffilot-driven developer workflows

## Core operating model

- BootUI is served by the host app at `/bootui`.
- Its internal JSON endpoints are served at `/bootui/api/**`.
- It packages the Vue UI with the backend artifact; no separate Node/npm frontend deploy is
  required.
- It is designed for local development and fail-closed behavior by default.

## Platform support

### Spring Boot 4 (servlet)

- Dependency: `com.julien-dubois.bootui:bootui-spring-boot-starter`
- Supports Spring MVC servlet apps.

### Spring Boot 4 (reactive)

- Dependency: `com.julien-dubois.bootui:bootui-spring-boot-starter-reactive`
- Use for WebFlux apps; do not add both servlet and reactive starters in one app.

### Quarkus

- Dependency: `com.julien-dubois.bootui:bootui-quarkus`
- BootUI is wired by Quarkus extension mechanisms in dev/test launch modes.

## Activation and safety defaults

- Intended default posture: local-only and dev-focused.
- Spring activation key: `bootui.enabled` with `AUTO | ON | OFF`.
- Typical Spring profile behavior: active in `dev/local`, disabled in `prod/production` unless
  explicitly forced on.
- Request safety model focuses on loopback-only access, host allow-list checks, and cross-site write
  protections.
- Secret-sensitive configuration values are masked by default.
- Per-panel access can be controlled with:
    - `bootui.panels.<panel-id>.enabled`
    - `bootui.panels.<panel-id>.read-only`
    - global `bootui.read-only`

## MCP server usage

- Endpoint: `POST /bootui/api/mcp`
- BootUI MCP is opt-in and disabled by default; enable with `bootui.mcp.enabled=ON` (or panel
  toggle).
- Tooling includes advisor scans (for example
  architecture/spring/hibernate/security/memory/rest/pentest/graalvm/crac) and diagnostics/context
  reads.
- Use a fix-and-rescan loop:
    1. run advisor scan from MCP
    2. implement targeted remediation
    3. rerun scan to confirm score/finding improvements

## Implementation checklist

1. Choose the correct adapter dependency (servlet, reactive, or Quarkus).
2. Ensure local activation behavior is explicit and production remains fail-closed.
3. Confirm `/bootui` and `/bootui/api/**` are reachable only under intended local conditions.
4. Apply panel-level enable/read-only policy for sensitive actions.
5. If AI-agent workflows are needed, enable MCP intentionally and keep loopback safety posture.

## Common mistakes to avoid

- Treating BootUI as production-facing tooling.
- Enabling non-localhost access broadly without narrowing trust boundaries.
- Adding both servlet and reactive BootUI starters to the same Spring app.
- Assuming all panels are available on every runtime; availability depends on framework and app
  capabilities.
- Skipping re-scan after changes when using advisor-driven remediation.
