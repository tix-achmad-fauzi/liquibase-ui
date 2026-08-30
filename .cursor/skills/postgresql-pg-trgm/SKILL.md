---
name: postgresql-pg-trgm
description: PostgreSQL pg_trgm trigram similarity, fuzzy text search, and GIN/GiST index patterns for Spring Data JPA and Liquibase. Use when implementing typo-tolerant search, similarity ranking, accelerating ILIKE/LIKE queries, or adding trigram indexes in migrations.
---

# PostgreSQL pg_trgm Skill

Trigram-based text similarity and fast substring search for AutoShop's PostgreSQL 17 + Liquibase +
Spring Data JPA stack.

Official
reference: [PostgreSQL pg_trgm documentation](https://www.postgresql.org/docs/current/pgtrgm.html)

## When to Use

- Fuzzy or typo-tolerant search (e.g. "toyata" matches "Toyota")
- Ranked search results by match quality
- Slow `%term%` substring scans on large tables
- Accelerating existing `ILIKE` / `LIKE` filters with trigram indexes
- Spell-check or "did you mean?" suggestions
- Planning or reviewing Liquibase migrations that add `pg_trgm` extension or GIN/GiST indexes

## Choose the Right Tool

| Need                                            | Approach                                                  | Index              |
|-------------------------------------------------|-----------------------------------------------------------|--------------------|
| Exact or prefix match                           | B-tree column index or Spring Data `ContainingIgnoreCase` | B-tree             |
| Case-insensitive substring (`%term%`)           | Keep `ILIKE`; add trigram index                           | GIN `gin_trgm_ops` |
| Typo-tolerant whole-string match                | `similarity(col, :q)` + `col % :q`                        | GIN or GiST        |
| Find query inside longer text (document search) | `word_similarity(:q, col)` + `:q <% col`                  | GIN or GiST        |
| Top-N closest matches                           | `ORDER BY col <-> :q LIMIT N`                             | GiST (preferred)   |

AutoShop today uses `LOWER(...) LIKE LOWER(CONCAT('%', :q, '%'))` and `ContainingIgnoreCase` in
repositories such as `ItemVariantRepository` and `RepairJobRepository`. Add `pg_trgm` when substring
search becomes slow or when typo tolerance is required — not for every text filter.

---

## Core Concepts

### Trigrams

A trigram is three consecutive characters extracted from a string. `pg_trgm`:

- Strips non-alphanumeric characters
- Pads each word with two leading spaces and one trailing space
- Example: `"cat"` → `" c"`, `" ca"`, `"cat"`, `"at "`

### Similarity and Distance

- `similarity(a, b)` returns `real` in `[0, 1]` — higher means more alike
- `<->` operator returns distance: `1 - similarity(a, b)`
- `%` operator returns true when `similarity(a, b) > pg_trgm.similarity_threshold` (default **0.3**)

### Word vs Strict Word Similarity

- `word_similarity(query, text)` — best match of query trigrams against any continuous substring of
  `text`
- `strict_word_similarity(query, text)` — same, but extent must align with word boundaries
- Use `word_similarity` for partial-word matches; `strict_word_similarity` for whole-word matching

For full operator and function tables,
see [references/operators-and-indexes.md](references/operators-and-indexes.md).

---

## GUC Thresholds

| Parameter                                  | Default | Used by                |
|--------------------------------------------|---------|------------------------|
| `pg_trgm.similarity_threshold`             | 0.3     | `%` operator           |
| `pg_trgm.word_similarity_threshold`        | 0.6     | `<%`, `%>` operators   |
| `pg_trgm.strict_word_similarity_threshold` | 0.5     | `<<%`, `%>>` operators |

Set per session when tuning:

```sql
SET pg_trgm.similarity_threshold = 0.4;
```

Prefer adjusting thresholds in the query layer (explicit `similarity() > :minScore`) over global
session settings in a pooled connection environment.

Deprecated functions `show_limit()` / `set_limit()` — use GUC parameters instead.

---

## Liquibase (AutoShop)

**Rules:**

- Liquibase only — never rely on Hibernate DDL
- Add a new changelog under `src/main/resources/db/changelog/changes/00NN-description.xml`
- Include it in `db.changelog-master.xml`
- `pg_trgm` is a trusted extension (non-superuser can install with `CREATE` on database)

### Enable extension

```xml
<changeSet id="00NN-enable-pg-trgm" author="autoshop">
    <sql>CREATE EXTENSION IF NOT EXISTS pg_trgm;</sql>
    <rollback>
        <sql>DROP EXTENSION IF EXISTS pg_trgm;</sql>
    </rollback>
</changeSet>
```

Place the extension changeSet **before** any index that depends on it.

### Add trigram indexes

```xml
<changeSet id="00NN-trgm-index-items-name" author="autoshop">
    <sql>CREATE INDEX idx_items_name_trgm ON items USING GIN (name gin_trgm_ops);</sql>
    <rollback>
        <sql>DROP INDEX IF EXISTS idx_items_name_trgm;</sql>
    </rollback>
</changeSet>
```

For POS SKU search:

```xml
<changeSet id="00NN-trgm-index-item-variants-sku" author="autoshop">
    <sql>CREATE INDEX idx_item_variants_sku_trgm ON item_variants USING GIN (sku gin_trgm_ops);</sql>
    <rollback>
        <sql>DROP INDEX IF EXISTS idx_item_variants_sku_trgm;</sql>
    </rollback>
</changeSet>
```

---

## Spring Data JPA Integration

### Native queries required

JPQL does not support `%`, `<%`, or `<->` operators. Use `@Query(nativeQuery = true)` for trigram
queries.

### Always preserve outlet scoping

AutoShop entities are outlet-scoped. Every search query must filter by `outlet_id`:

```java
@Query(value = """
        SELECT v.* FROM item_variants v
        JOIN items i ON i.id = v.item_id
        WHERE v.outlet_id = :outletId
          AND i.active = true
          AND (v.sku ILIKE '%' || :q || '%' OR i.name ILIKE '%' || :q || '%')
        """, nativeQuery = true)
List<ItemVariant> searchActiveForPos(
        @Param("outletId") Long outletId,
        @Param("q") String query,
        Pageable pageable);
```

With GIN trigram indexes on `items.name` and `item_variants.sku`, PostgreSQL uses the index for
`ILIKE` even when the pattern is not left-anchored.

### Fuzzy ranked search

```java
@Query(value = """
        SELECT v.*, similarity(i.name, :q) AS sml
        FROM item_variants v
        JOIN items i ON i.id = v.item_id
        WHERE v.outlet_id = :outletId
          AND i.active = true
          AND i.name % :q
        ORDER BY sml DESC, i.name
        LIMIT :limit
        """, nativeQuery = true)
List<ItemVariant> fuzzySearchByName(
        @Param("outletId") Long outletId,
        @Param("q") String query,
        @Param("limit") int limit);
```

Native queries returning entities need column lists that match the entity mapping, or use a
projection DTO. Prefer explicit column selection or `@SqlResultSetMapping` when adding computed
columns like `sml`.

### Top-N distance (GiST)

```java
@Query(value = """
        SELECT c.* FROM customers c
        WHERE c.outlet_id = :outletId
        ORDER BY c.name <-> :q
        LIMIT :limit
        """, nativeQuery = true)
List<Customer> findClosestNames(
        @Param("outletId") Long outletId,
        @Param("q") String query,
        @Param("limit") int limit);
```

Requires a GiST trigram index: `CREATE INDEX ... USING GIST (name gist_trgm_ops);`

### Pagination with native queries

Spring Data `Pageable` works with native queries when you add a count query:

```java
@Query(value = "SELECT ... WHERE ... AND i.name % :q ORDER BY similarity(i.name, :q) DESC",
       countQuery = "SELECT COUNT(*) FROM ... WHERE ... AND i.name % :q",
       nativeQuery = true)
Page<ItemVariant> fuzzySearch(..., Pageable pageable);
```

---

## AutoShop Migration Examples

### Before (current pattern — no index acceleration)

```java
// ItemVariantRepository — JPQL with LIKE
AND (LOWER(v.sku) LIKE LOWER(CONCAT('%', :q, '%'))
 OR LOWER(i.name) LIKE LOWER(CONCAT('%', :q, '%')))
```

### After option A — same semantics, faster at scale

1. Liquibase: enable `pg_trgm` + GIN indexes on `item_variants.sku`, `items.name`
2. Switch to native `ILIKE` (case-insensitive by default in trigram index builds)
3. Keep outlet and active filters unchanged

### After option B — typo tolerance for POS catalog

1. Same Liquibase setup
2. Replace `ILIKE` with `similarity()` + `%` operator
3. Order by `similarity(i.name, :q) DESC`
4. Tune threshold (0.3 default may be too loose for short SKUs — test with real data)

### Other candidates

| Table / column                   | Current search         | Trigram benefit            |
|----------------------------------|------------------------|----------------------------|
| `customers.name`                 | `ContainingIgnoreCase` | Fuzzy name lookup          |
| `vendors.name`                   | `ContainingIgnoreCase` | Fuzzy vendor lookup        |
| `repair_jobs.job_code`           | JPQL `LIKE`            | Substring + typo tolerance |
| `brands.name`, `categories.name` | UI text filter         | Index-backed ILIKE         |

---

## GIN vs GiST

|                               | GIN (`gin_trgm_ops`)                        | GiST (`gist_trgm_ops`)          |
|-------------------------------|---------------------------------------------|---------------------------------|
| Best for                      | Broad similarity search, `LIKE`/`ILIKE`/`~` | Top-N `ORDER BY distance LIMIT` |
| Index size                    | Larger                                      | Smaller (configurable `siglen`) |
| Build time                    | Slower                                      | Faster                          |
| `ORDER BY col <-> :q LIMIT N` | Less efficient                              | Efficient                       |

GiST signature length (default 12 bytes, range 1–2024):

```sql
CREATE INDEX idx_customers_name_trgm ON customers USING GIST (name gist_trgm_ops(siglen=32));
```

Longer signatures → more precise scans, larger index.

---

## Pitfalls

1. **Short queries** — strings with fewer than 3 extractable trigrams may not use the index
   effectively
2. **No extractable trigrams** — patterns like `%` alone or very short regexes degenerate to full
   index scan
3. **Inequality operators** — trigram indexes do not accelerate `<`, `>`, `!=`
4. **Case sensitivity** — similarity comparisons are case-insensitive in default builds; verify if
   your PostgreSQL build differs
5. **Connection pooling** — avoid relying on session-level `SET pg_trgm.*` without resetting; prefer
   explicit thresholds in SQL
6. **Native query mapping** — `@Query(nativeQuery = true)` bypasses JPQL validation; verify column
   names match snake_case DB columns
7. **Testcontainers** — integration tests use PostgreSQL; include the extension changeSet so tests
   match production schema

---

## Verification

1. Run `./mvnw test` — especially `*RepositoryIT` and `JpaSchemaValidationTest`
2. Use `EXPLAIN (ANALYZE, BUFFERS)` on representative queries before and after indexes
3. Confirm index usage: look for `Bitmap Index Scan` on trigram indexes
4. Test edge cases: empty query, 1–2 char query, special characters, outlet isolation

---

## Additional Resources

- [references/operators-and-indexes.md](references/operators-and-indexes.md) — full
  operator/function tables and index behavior notes
