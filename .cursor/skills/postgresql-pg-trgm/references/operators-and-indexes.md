# pg_trgm Operators, Functions, and Index Reference

Source: [PostgreSQL pg_trgm documentation](https://www.postgresql.org/docs/current/pgtrgm.html)

## Functions

| Function                             | Returns  | Description                                                                                 |
|--------------------------------------|----------|---------------------------------------------------------------------------------------------|
| `similarity(text, text)`             | `real`   | Similarity score 0 (dissimilar) to 1 (identical)                                            |
| `show_trgm(text)`                    | `text[]` | All trigrams in a string (debugging)                                                        |
| `word_similarity(text, text)`        | `real`   | Greatest similarity between first string's trigrams and any continuous extent in the second |
| `strict_word_similarity(text, text)` | `real`   | Like `word_similarity`, but extent must match word boundaries                               |
| `show_limit()`                       | `real`   | Current `%` threshold (**deprecated** — use `SHOW pg_trgm.similarity_threshold`)            |
| `set_limit(real)`                    | `real`   | Set `%` threshold (**deprecated** — use `SET pg_trgm.similarity_threshold`)                 |

### word_similarity example

```sql
SELECT word_similarity('word', 'two words');
-- Returns 0.8
-- Best matching extent in 'two words': trigrams for ' wor', 'word', 'ord'
```

### strict_word_similarity example

```sql
SELECT strict_word_similarity('word', 'two words'), similarity('word', 'words');
-- Both return ~0.571429
-- Extent is whole word 'words', not partial substring
```

---

## Operators

| Operator          | Description                                             | Threshold GUC                                    |
|-------------------|---------------------------------------------------------|--------------------------------------------------|
| `text % text`     | Similarity exceeds threshold                            | `pg_trgm.similarity_threshold` (0.3)             |
| `text <% text`    | Word similarity (first arg in second) exceeds threshold | `pg_trgm.word_similarity_threshold` (0.6)        |
| `text %> text`    | Commutator of `<%`                                      | same                                             |
| `text <<% text`   | Strict word similarity exceeds threshold                | `pg_trgm.strict_word_similarity_threshold` (0.5) |
| `text %>> text`   | Commutator of `<<%`                                     | same                                             |
| `text <-> text`   | Distance: `1 - similarity()`                            | —                                                |
| `text <<-> text`  | Distance: `1 - word_similarity()`                       | —                                                |
| `text <->> text`  | Commutator of `<<->`                                    | —                                                |
| `text <<<-> text` | Distance: `1 - strict_word_similarity()`                | —                                                |
| `text <->>> text` | Commutator of `<<<->`                                   | —                                                |

### Typical similarity search

```sql
SELECT t, similarity(t, 'word') AS sml
FROM test_trgm
WHERE t % 'word'
ORDER BY sml DESC, t;
```

### Top-N closest matches (GiST-friendly)

```sql
SELECT t, t <-> 'word' AS dist
FROM test_trgm
ORDER BY dist
LIMIT 10;
```

### Word similarity search

```sql
SELECT t, word_similarity('word', t) AS sml
FROM test_trgm
WHERE 'word' <% t
ORDER BY sml DESC, t;
```

### Strict word similarity search

```sql
SELECT t, strict_word_similarity('word', t) AS sml
FROM test_trgm
WHERE 'word' <<% t
ORDER BY sml DESC, t;
```

---

## GUC Parameters

| Parameter                                  | Type   | Default | Used by      |
|--------------------------------------------|--------|---------|--------------|
| `pg_trgm.similarity_threshold`             | `real` | 0.3     | `%`          |
| `pg_trgm.word_similarity_threshold`        | `real` | 0.6     | `<%`, `%>`   |
| `pg_trgm.strict_word_similarity_threshold` | `real` | 0.5     | `<<%`, `%>>` |

All thresholds must be between 0 and 1.

---

## Index Operator Classes

### Create indexes

```sql
-- GiST
CREATE INDEX trgm_idx ON test_trgm USING GIST (t gist_trgm_ops);

-- GIN
CREATE INDEX trgm_idx ON test_trgm USING GIN (t gin_trgm_ops);

-- GiST with custom signature length
CREATE INDEX trgm_idx ON test_trgm USING GIST (t gist_trgm_ops(siglen=32));
```

### Supported query types

Trigram indexes accelerate:

- Similarity operators (`%`, `<%`, `%>`, `<<%`, `%>>`)
- Distance operators (`<->`, `<<->`, `<->>`, `<<<->`, `<->>>`)
- `LIKE` and `ILIKE` (PostgreSQL 9.1+)
- Regular expression `~` and `~*` (PostgreSQL 9.3+)
- Equality `=` (may be less efficient than B-tree)

**Not supported:** inequality operators (`<`, `>`, `!=`, etc.)

### LIKE / ILIKE behavior

```sql
SELECT * FROM test_trgm WHERE t LIKE '%foo%bar';
SELECT * FROM test_trgm WHERE t ILIKE '%foo%bar';
```

- Index search extracts trigrams from the pattern and looks them up
- More trigrams in the pattern → more effective index use
- Pattern with **no extractable trigrams** → full index scan (degenerate case)
- Unlike B-tree, pattern need not be left-anchored

### Regular expression behavior

```sql
SELECT * FROM test_trgm WHERE t ~ '(foo|bar)';
```

- Trigrams extracted from the regex drive index lookup
- More extractable trigrams → better performance
- Pattern with no extractable trigrams → full index scan

---

## GiST vs GIN Summary

| Aspect                         | GiST                           | GIN           |
|--------------------------------|--------------------------------|---------------|
| `ORDER BY col <-> val LIMIT N` | Efficient                      | Not efficient |
| Broad `%` / `ILIKE` lookups    | Good                           | Often better  |
| Index size                     | Smaller (tunable via `siglen`) | Larger        |
| Build cost                     | Lower                          | Higher        |

`gist_trgm_ops` approximates trigrams as a bitmap signature. Default `siglen=12` bytes; valid range
1–2024. Longer signatures → more precise scans, larger index.

---

## Text Search Integration Pattern

Useful for spell-check / "did you mean?" against a dictionary of known words:

```sql
-- Build word list from documents
CREATE TABLE words AS
SELECT word FROM ts_stat('SELECT to_tsvector(''simple'', bodytext) FROM documents');

-- Index with trigrams
CREATE INDEX words_idx ON words USING GIN (word gin_trgm_ops);

-- Suggest corrections
SELECT word, similarity(word, 'mispelled') AS sml
FROM words
WHERE word % 'mispelled'
ORDER BY sml DESC, length(word)
LIMIT 10;
```

Use `simple` text search config to keep unstemmed original words. Regenerate the word table
periodically.

---

## Trigram Extraction Rules

1. Non-word (non-alphanumeric) characters are ignored when extracting trigrams
2. Each word is treated as if prefixed with two spaces and suffixed with one space
3. `"cat"` → `" c"`, `" ca"`, `"cat"`, `"at "`
4. `"foo|bar"` → `" f"`, `" fo"`, `"foo"`, `"oo"`, `" b"`, `" ba"`, `"bar"`, `"ar "`

Similarity between two strings = shared trigram count relative to total unique trigrams.
