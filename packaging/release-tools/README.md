# Deterministic package maintenance

This is an ordinary Python program and GitHub Actions workflow. It uses no
language model, ChatGPT task, prompt engine or LLM service/API key. GitHub's
built-in token handles release metadata and update PRs.

## What runs automatically

After this workflow is merged into Alan's default branch, it runs daily at
07:17 UTC and when Alan publishes a stable release. It selects the highest
stable semantic version from the original repository's release list, rather
than trusting GitHub's latest flag, which previously selected the 1.9 bridge.

The updater handles the versioned definitions present in the checkout:

| Format | Automatic changes |
| --- | --- |
| WinGet | Versioned manifest set, MSI identity, version and checksum |
| Scoop | Version, verified portable URL/hash and stable-release checker |
| Chocolatey | Package version, MSI URL/hash and release-specific uninstall code |
| Homebrew | Version and both Intel/Apple Silicon hashes |
| Pacstall | Version, both Debian hashes and actual embedded package name |
| Nixpkgs candidate | Version and both verified AppImage SRI hashes |
| Snap | Version, pinned Debian sources and both hashes; existing grade/confinement retained |
| AppStream | New release/date/link, preserving historical releases and screenshots |

AM/AppMan's existing helper already discovers and verifies the highest stable
upstream release. AppImageHub's entry points to the upstream repository and
has no pinned version to bump. AlternativeTo is a website listing. Flathub has
readiness research only; this program does not generate Flathub manifests or
perform prohibited submission/review interactions.

If everything already targets the release, the program exits without asset
downloads or a commit. If an open or closed update PR already exists for that
release, the scheduled run reports it and stops. A new release produces one
bot-authored version branch and one draft update PR in Alan's repository.
There are no artificial commits or automatic merges.

## Validation and boundaries

Downloaded asset URL, uploaded state, size and SHA-256 must match the upstream
release metadata. Cached bytes are reverified. Only GitHub API requests receive authentication; no credential is attached to
release downloads or their redirects.
Checks include Windows MSI identity/scope/version, portable ZIP layout and
x64 executable identity, Debian package version/architecture/identity and Snap
payload path, AppImage ELF architecture, and DMG app identity/version/minimum OS.
Unexpected identities, missing/duplicate assets, corruption, unsupported
layouts, higher minimum OS or downgrades stop preparation before writes.

Updates are planned together before applying them. The program stages only the
reported packaging files. It never force-pushes, overwrites a different existing
update branch, publishes packages, reserves names, signs releases or contacts
catalog reviewers. A failed PR creation leaves the non-forced update branch
available for inspection; an identical retry can resume without rewriting it.
New binary releases still need their platform runtime checks and human review.
Bot-created PR checks may require approval depending on GitHub settings.

Package download/source/homepage links continue to use Alan's original project.
The fork is used for testing and preparing this contribution, not distribution.

## Enable on Alan's repository

1. Merge the desired packaging branches and this release-tools change into
   `alan7383/KittyTuneDesktop`'s default branch. The updater supports partial
   adoption; with no versioned definitions it reports `no-definitions`.
2. In **Settings > Actions > General > Workflow permissions**, enable
   **Allow GitHub Actions to create and approve pull requests**. The workflow
   asks for contents/pull-request write access only in its maintenance job;
   its test jobs remain read-only. The program creates drafts; it does not
   approve or merge them.
3. Run **Actions > Maintain package-manager definitions > Run workflow** once
   with publication disabled to inspect the report. Then use the publication
   checkbox on Alan's repo for an explicit run, or let the schedule/release
   trigger create update PRs automatically when a newer release exists.

Schedules run from the default branch. This code being present only on a fork
feature branch does not activate a production schedule. Publishing update PRs
is restricted in code to `alan7383/KittyTuneDesktop`; a fork manual run remains
a preparation/test run. Standard built-in GITHUB_TOKEN is sufficient once the
repository enables PR creation; no GPT or catalog account credential is needed.

This automates routine definition updates. Initial catalog submissions,
publisher accounts and catalog-required human accountability remain separate.
External Nixpkgs/AM/Flathub contribution rules still apply to their venues.

## Run the program directly

Linux dependencies: Python 3, Git, GitHub CLI, `msitools`, `7zip` and `dpkg-deb`.

```bash
# Preview changes and save a machine-readable report.
python3 packaging/release-tools/auto_update.py --assets-dir /tmp/kittytune-assets --download --report /tmp/kittytune-update.json

# Apply the verified definition updates locally.
python3 packaging/release-tools/auto_update.py --assets-dir /tmp/kittytune-assets --download --report /tmp/kittytune-update.json --write
```

Optional `--tag v2.0.0` pins a stable release. `--release-json` plus populated
`--assets-dir` supports offline preparation. `--check-proposals --publish`
creates a draft PR only when running with the original repository's authorized
Git/gh credentials and `GITHUB_REPOSITORY=alan7383/KittyTuneDesktop`.
Do not set that variable in another repository to bypass the destination guard.
The earlier `refresh.py` remains available for five-format manual patch plans.

## Tests

```bash
python3 -m unittest discover -s packaging/release-tools/tests -v
```

The suite covers stable-version selection, asset/credential boundaries,
corruption, downgrade/late failures, multiarchitecture hashes, release history,
idempotence, raised minimum macOS and Git/PR safeguards. A local bare Git fixture
exercises the real bot commit and branch push while mocking only GitHub HTTP.

Pushes to the fork's preparation branch also assemble disposable eight-format
fixtures from its tested packaging branches. CI downloads the real upstream
2.0 assets, verifies and refreshes the fixtures, validates AppStream, and checks
that a second run is a no-op. These fixtures create no public commits or PRs
and upload no binary assets. Scheduled/production runs do not depend on those
fork branches or fixtures.
