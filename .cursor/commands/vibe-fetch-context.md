# Vibe Coding: 1. Fetch Context

## Usage

```
/fetch-context {PRD_PAGE} {TECH_PAGE} {SPEC_DIRECTORY}
```

## Arguments

$ARGUMENTS contains:

- 0 → {Confluence PRD Page}
- 1 → {Confluence Tech Page}
- 2 → {Specification Directory}

---

## Input

$ARGUMENTS contains:

- 0 → {Confluence PRD Page}
- 1 → {Confluence Tech Page}

---

## Output

- 2 → {Specification Directory}

---

Read the following Confluence pages and any of their linked sub-pages relevant
to the implementation:

- PRD: $ARGUMENTS[0]
- Technical document: $ARGUMENTS[1]

For the PRD, extract and structure:

- Feature overview and goals
- User stories or use cases
- Functional requirements
- Non-functional requirements (performance, security, etc.)
- Acceptance criteria (copy these exactly as written, do not paraphrase)
- Technical constraints or dependencies
- Out of scope items

For the technical document, extract and structure:

- System architecture overview
- Data models or schema changes
- API contracts or endpoints (copy these exactly as written)
- Third-party integrations or services
- Security considerations
- Error handling and edge cases
- Performance considerations

If any section is missing from either document, note it as "Not specified".

Then save the output as two separate files in the directory $ARGUMENTS[2] of this project:

- PRD.md for the product requirements
- TECH.md for the technical knowledge

Both files should use clear Markdown headings for each section, and include
at the top:

- Source Confluence URL
- Date fetched
- One-line summary of the document

Once both files are saved, read AGENTS.md to understand the existing codebase
conventions, architecture, and constraints. Confirm your understanding before
we proceed to planning.