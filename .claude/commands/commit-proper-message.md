# Rewrite the commit message for a given commit hash following Chris Beams conventions.

## Usage

```
/commit-proper-message {GIT_HASH}
```

## Input

Parse a git hash from: `$ARGUMENT`

- 0 → Git Hash

---

## Step 1 — Validate the input

Extract the commit hash from: `$ARGUMENTS`

If no hash is provided, stop and inform the user:
> "Please provide a commit hash. Usage: `/commit-proper-message <GIT_HASH>`"

Run a basic validation to confirm the hash exists in the repository:

```bash
git cat-file -t $ARGUMENTS
```

If the command fails or returns anything other than `commit`, stop and inform the user:
> "Could not find commit `<hash>`. Please double-check the hash and try again."

---

## Step 2 — Inspect the commit

Gather full context about the commit:

```bash
# Show the current commit message
git log -1 --pretty=format:"%H%n%an <%ae>%n%ad%n%n%s%n%n%b" $ARGUMENTS

# Show the diff of what changed
git show $ARGUMENTS

# Show a summary of files changed
git show $ARGUMENTS --stat
```

Read all output carefully. Note:

- The **current (original) commit message** — subject and body
- **What** actually changed (files, functions, logic)
- **Why** it likely changed (infer from diff context, file names, and any existing message)

---

## Step 3 — Assess the current message

Evaluate the existing message against the **7 Rules of a Great Git Commit Message** (Chris Beams):

1. **Separate subject from body with a blank line**
2. **Limit the subject line to 50 characters** (hard limit: 72)
3. **Capitalize the subject line**
4. **Do not end the subject line with a period**
5. **Use the imperative mood** — mental test: *"If applied, this commit will [subject]"*
6. **Wrap the body at 72 characters**
7. **Use the body to explain *what* and *why*, not *how***

List which rules (if any) are violated, and briefly explain each violation. For example:
> - ❌ Rule 2: Subject is 68 characters (exceeds 50)
> - ❌ Rule 5: Past tense used ("Added" → should be "Add")
> - ❌ Rule 7: Body explains how, not why

If the message already satisfies all 7 rules, inform the user and stop:
> "The commit message already follows all Chris Beams conventions. No changes needed."

---

## Step 4 — Draft the improved message

Write a corrected commit message following this format:

```
<Subject: imperative mood, capitalized, ≤50 chars, no trailing period>

<Body: explain what changed and why. Wrap at 72 chars per line.
Omit entirely if the subject is fully self-explanatory.>

<Footer (optional)>
Resolves: #<issue-number>
BREAKING CHANGE: <description if applicable>
```

### Rules for the subject line:

- Start with a capital letter
- Use imperative present tense: "Fix", "Add", "Remove", "Refactor", "Update", "Extract", "Move", "
  Rename"
- Max 50 characters (absolutely no more than 72)
- No trailing period
- Be specific — no filler words like "fix stuff", "misc changes", "updates"

### Rules for the body:

- Separated from subject by exactly one blank line
- Each line wrapped at 72 characters
- Explains **what** changed and **why** — not how (the diff shows how)
- May use bullet points with `-` or `*` prefix when listing multiple changes
- Omit if the subject line is fully self-explanatory for a trivial change

---

## Step 5 — Show the before/after and confirm

Display a clear comparison:

```
Current message:
─────────────────────────────────────────────
<existing message>
─────────────────────────────────────────────

Violations found:
- ❌ <rule violation 1>
- ❌ <rule violation 2>

Proposed message:
─────────────────────────────────────────────
<new subject line>

<new body if applicable>
─────────────────────────────────────────────
```

Then ask: **"Proceed with rewriting this commit message? (yes / edit / cancel)"**

- If **yes** → proceed to Step 6
- If **edit** → ask what to change, revise the message, show the comparison again, and re-confirm
- If **cancel** → abort with no changes made

---

## Step 6 — Determine rewrite strategy

Check whether the target commit is the most recent commit or an older one:

```bash
git rev-parse HEAD
```

- If `$ARGUMENTS` matches `HEAD` → use `git commit --amend`
- If `$ARGUMENTS` is an older commit → use interactive rebase

---

## Step 7 — Execute the rewrite

### Case A: Target is HEAD

```bash
git commit --amend -m "<new subject>" -m "<new body paragraph(s)>"
```

For multi-paragraph bodies, chain additional `-m` flags — each becomes a separate paragraph in the
commit message.

### Case B: Target is an older commit

Inform the user before proceeding:
> "This will perform an interactive rebase to rewrite an older commit. This rewrites history — do
> not do this on commits that have already been pushed to a shared branch."

Then run:

```bash
git rebase -i $ARGUMENTS^
```

During the rebase, change `pick` to `reword` for the target commit, then apply the new message.

Alternatively, use the non-interactive approach if the environment supports it:

```bash
git rebase $ARGUMENTS^ --onto $ARGUMENTS^ -x "git commit --amend -m '<new subject>' -m '<new body>'" $ARGUMENTS
```

If the rebase approach is not feasible in the current environment, instruct the user to run:

```bash
git rebase -i $ARGUMENTS^
# In the editor: change 'pick' to 'reword' on the target commit line
# Save and close — Git will prompt you to enter the new message
```

And provide the exact message to paste.

---

## Step 8 — Verify the result

After a successful rewrite, show:

```bash
git log --oneline -5
git show <new_hash> --stat
```

Confirm the updated message is correct. Note that the commit hash will change after any amend or
rebase — inform the user of the new hash.

---

## Important caveats

- **Never rewrite commits that have already been pushed to a shared/remote branch.** This rewrites
  history and will cause problems for other collaborators.
- If the repository is in a detached HEAD state, warn the user and abort.
- If the commit is a merge commit, warn the user that amending merge commits requires extra care.
- Preserve any existing footer metadata (issue references, co-authors, etc.) unless the user
  explicitly asks to change them.