# Command: Commit No Compile

This command helps you create well-formatted commits with conventional commit
messages and emoji, **without running the pre-commit compilation checks**.

## Usage

To create a commit without compilation, just type:

```
/commit-no-compile
```

## What This Command Does

1. **Skips pre-commit compilation checks** — does not run `mvn clean package`
2. Checks which files are staged with `git status`
3. If 0 files are staged, automatically adds all modified and new files with
   `git add`
4. Performs a `git diff` to understand what changes are being committed
5. Analyzes the diff to determine if multiple distinct logical changes are
   present
6. If multiple distinct changes are detected, suggests breaking the commit into
   multiple smaller commits
7. For each commit (or the single commit if not split), creates a commit message
   using emoji conventional commit format

## When to Use

Use this command when:

- You want to commit changes quickly without waiting for a full build
- You've already verified the build locally and trust the changes
- You're committing documentation or non-code changes
- You want to create a draft commit and verify the build later
- You're in a quick iteration cycle and will run full validation separately

## Commit Message Format

Follows conventional commit format with emoji:

- `✨ feat`: New feature
- `🐛 fix`: Bug fix
- `📝 docs`: Documentation
- `♻️ refactor`: Code refactoring
- `✅ test`: Tests
- `🧑‍💻 chore`: Improve developer experience
- And more (see `/commit` for full emoji reference)

## Examples

Good commit messages:

- ✨ feat: add user authentication system
- 🐛 fix: resolve memory leak in rendering process
- 📝 docs: update API documentation with new endpoints
- ♻️ refactor: simplify error handling logic in parser
- 🚸 feat: improve user experience in checkout flow
- 🩹 fix: address minor styling inconsistency in header

## Important Notes

- **No build verification** — skips `mvn clean package` and other pre-commit checks
- If specific files are already staged, the command will only commit those files
- If no files are staged, it will automatically stage all modified and new files
- The commit message will be constructed based on the changes detected
- Before committing, the command will review the diff to identify if multiple
  commits would be more appropriate
- If suggesting multiple commits, it will help you stage and commit the changes
  separately
- Always reviews the commit diff to ensure the message matches the changes

## Difference from `/commit`

| Feature                | `/commit`                  | `/commit-no-compile`            |
|------------------------|----------------------------|---------------------------------|
| Pre-commit build check | ✓ Runs `mvn clean package` | ✗ Skipped                       |
| Speed                  | Slower (full build)        | Faster                          |
| Safety                 | Higher (verified build)    | Lower (trust your changes)      |
| Use case               | Standard commits           | Quick iterations, documentation |

## Related Commands

- `/commit` — Create a commit with full pre-commit build verification
- `/commit-proper-message` — Create a commit with a detailed custom message
