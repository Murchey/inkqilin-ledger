# Contributing

Thank you for helping improve InkQilin Ledger. Bug reports, feature suggestions, documentation fixes, and code contributions are all welcome.

中文贡献指南：[CONTRIBUTING.md](CONTRIBUTING.md)

## Ground rules

- **Issue first, then code**: open or claim an issue before implementing, except for trivial documentation typos.
- **One focused change per pull request**: keep refactors, features, and formatting separate.
- **Local-first and privacy-first**: do not add ad SDKs, analytics, developer-side accounts, or unexplained data uploads.
- **Be respectful**: discuss the problem, not the person. Never publish real bills, contacts, card numbers, or API keys.
- **License**: the project is GPL-3.0. Contributions are released under the same license; the DCO sign-off does not transfer copyright.

## 1. Open an issue first

Use one of the [issue templates](https://github.com/Murchey/inkqilin-ledger/issues/new/choose):

| Template | Use for |
| --- | --- |
| Bug report | Reproducible crashes, errors, wrong data, or UI problems |
| Feature request | New features, UX improvements, or product ideas |
| Usage question | Configuration, import/export, backup, or restore questions |
| Documentation | Errors or improvements in guides, comments, or release notes |

Include the app version (Settings → About), device and OS, Basic/Smart mode, related feature switches, reproduction steps, expected and actual result, and redacted screenshots/logs.

For larger features, database changes, dependency upgrades, or UI redesigns, agree on the approach with a maintainer before writing code. Gitee is currently a code mirror without issues enabled, so please use GitHub Issues for feedback.

## 2. Fork, branch, and develop

~~~bash
git clone https://github.com/<your-name>/inkqilin-ledger.git
cd inkqilin-ledger
git remote add upstream https://github.com/Murchey/inkqilin-ledger.git
git fetch upstream
git switch -c fix/issue-123 upstream/main
~~~

Use prefixes such as `fix/`, `feat/`, `docs/`, or `refactor/`, and always start from the latest `upstream/main`.

### Requirements

- Android Studio Hedgehog (2023.1.1) or newer
- JDK 17
- Android SDK Platform 34, build-tools 34.0.0
- An Android 8.0 (API 26)+ device or emulator

### Build and test

~~~bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew installDebug
~~~

On Windows, use `.\gradlew.bat`. You can also run `build_debug_apk.bat` to produce a versioned APK under `dist/`.

For changes involving notifications, the system camera, import/export, backup/restore, widgets, or compatibility layers, verify on a real device when possible and state the device, OS version, and result in the PR. If you only tested on an emulator, say so.

### Code and data conventions

- Follow Kotlin style and existing project structure; do not reformat unrelated files.
- Reuse existing Compose components, color tokens, and interaction patterns. Check light/dark themes, custom primary colors, and narrow screens.
- When changing Room entities, increment the database version and add migrations in `RoomMigrations`. Do not use destructive migrations; older backups should remain restorable.
- Add sensible defaults for new DataStore keys and keep existing keys compatible.
- Add or update unit tests for amounts, currencies, accounting months, import/export formats, and backup behavior. Prefer extracting calculation logic from Compose.
- Explain any new permission, network request, or privacy-relevant behavior in the PR. Do not add analytics, ads, or silent uploads.
- Do not commit `local.properties`, API keys, private keys, real bills/contacts, screenshots with personal data, or build artifacts.
- If you use AI assistance, understand, review, and test the result; you are responsible for the final submission.
- Keep UI copy consistent with existing Chinese product terminology, and give clear success/error feedback for important data operations.

Update README, `docs/`, in-app guidance, and PR template notes when behavior changes.

## 3. Sign your commits (required)

Every commit merged into `main` must have:

1. **DCO sign-off**: a `Signed-off-by: Name <email>` line;
2. **A cryptographic signature**: GPG or SSH, showing **Verified** on GitHub.

Both can be produced at once:

~~~bash
git commit -s -S -m "fix: restore month after editing a transaction"
~~~

`-s` adds the DCO sign-off; `-S` signs the commit. Use a real name and email that can reach you. Never forge another person’s sign-off.

### GPG signing

1. Create or reuse a GPG key:

   ~~~bash
   gpg --full-generate-key
   gpg --list-secret-keys --keyid-format=long
   ~~~

2. Add the public key to GitHub under **Settings → SSH and GPG keys → New GPG key**:

   ~~~bash
   gpg --armor --export <KEY_ID>
   ~~~

3. Configure Git:

   ~~~bash
   git config --global user.signingkey <KEY_ID>
   git config --global commit.gpgsign true
   ~~~

### SSH signing

1. Use an existing SSH key or generate one:

   ~~~bash
   ssh-keygen -t ed25519 -C "you@example.com"
   ~~~

2. Add the public key to GitHub with Key type **Signing Key** (not Authentication only):

   **Settings → SSH and GPG keys → New SSH key → Key type: Signing Key**

3. Configure Git; `user.signingkey` points to the public key file:

   ~~~bash
   git config --global gpg.format ssh
   git config --global user.signingkey ~/.ssh/id_ed25519.pub
   git config --global commit.gpgsign true
   ~~~

4. Optional — allow local verification of SSH signatures:

   ~~~bash
   git config --global gpg.ssh.allowedSignersFile ~/.config/git/allowed_signers
   ~~~

   Add a line like `you@example.com ssh-ed25519 <public-key>` to that file, using the same email as your commits.

On Windows, use a path Git can resolve, such as `C:/Users/you/.ssh/id_ed25519.pub`. The `~/.ssh/...` form works in Git Bash.

### Verify

~~~bash
git log -1 --show-signature
git log -1 --format="%h %G? %GS %s"
git log --show-signature upstream/main..HEAD
~~~

Every commit should show **Verified** on GitHub. For GPG, `%G?` is normally `G`. SSH signatures have no GPG trust model; rely on local verification and GitHub’s Verified badge.

### Amend, rebase, multiple commits

- Last commit: `git commit --amend -s -S --no-edit`.
- Sign during rebase, for example `git rebase --gpg-sign upstream/main`.
- Inspect every commit afterward with `git log --show-signature upstream/main..HEAD`.

Amending, rebasing, or cherry-picking changes or invalidates the original signature. Re-sign and confirm every commit still has `Signed-off-by`. If you cannot configure GPG/SSH yet, explain in the issue first rather than bypassing the requirement with unsigned commits.

## 4. Open the pull request

Push your branch and open a PR against `main` in `Murchey/inkqilin-ledger`:

~~~bash
git push -u origin fix/issue-123
~~~

Complete the PR template:

- Link the issue (for example `Closes #123`) and describe the scope;
- List the commands actually run and their results;
- Attach test-device screenshots or recordings for UI, interaction, or performance changes;
- Note documentation updates, database migrations, or backup compatibility;
- Confirm every commit is signed and has a DCO sign-off;
- Confirm no keys, real bills, contacts, or other private data are included.

Maintainers may ask you to split the PR, add tests, or adjust the implementation. The merge strategy depends on the change; if a rebase or squash is needed, help re-validate signatures and commit messages.

## 5. Security and privacy reports

For exploitable vulnerabilities, key leaks, or privacy risks, use **Security → Report a vulnerability** on GitHub instead of posting working details or real data in a public issue. Use only redacted examples in public issues and PRs.

## 6. Developer documentation

- [README.md](README.md) — Chinese project overview
- [README_EN.md](README_EN.md) — English overview
- [RELEASING.md](.github/RELEASING.md) — manual GitHub Actions releases
- [Design notes](docs/compose/spec) — design and implementation records

Thank you again. Running the tests once more and adding a sentence of context before submitting makes review much faster.
