---
slug: demo-code-boundary
title: Keep Demo Code Out of Tests and Docs
status: in-progress
created: 2026-12-31
---

# Keep Demo Code Out of Tests and Docs

## Summary

This repository is a template. The example app inside it exists to show the patterns working, and an
adopter deletes it. `docs/goal.md` already says so: the example app "is not the product", and tests
for application code beyond what demonstrates a pattern are a non-goal.

Nothing passes that on to the people and agents who write tests and docs. `AGENTS.md` never says
which code is disposable. It asks for unit tests on every new ViewModel and repository, and lists
"Keep Home observations local-first" as a rule of the project. As a result:

- 41 of the 177 unit tests cover the `home`/Jetpack demo. Some of them test things that only the
  demo does, such as how its price field is parsed.
- Several guides explain the demo's own fields and defects next to the patterns an adopter needs.

This feature adds one rule, brings the existing tests and docs in line with it, and makes the rule
hard to break by accident:

> Demo code may appear in tests and docs only as a worked example of a template pattern. The demo's
> own behaviour gets no tests and no docs. Nothing that survives deleting the demo may depend on it.

The rule is not a total ban, because `docs/goal.md` requires `docs/guide.md` to teach how to add a
feature, and that guide needs a real example to point at.

## Tech Stack / Approach

Markdown, test sources and one small script (Q4). No production Kotlin, Gradle dependency
or manifest changes, so no Dependency Guard or badging baseline changes.

**The boundary**

| Class | Code |
|---|---|
| Demo | `feature/home`; `model/home` and `repository/home` in `data`; `JetpackEntity`, `JetpackDao`; `FirebaseJetpack`; `JetpackRestApi`, `NetworkPost`; the document shape in `firestore.rules` |
| Template code that currently names demo types | `JetpackDatabase`, `LocalDataSource`, `FirebaseDataSource`, the `core:network` data source, their Hilt modules, `RepositoryModule`, the app shell |
| Template | `core:*` apart from the above, `sync`, `lint`, `firebase:auth`, `firebase:analytics`, `benchmarks`, `build-logic` |
| Starter features: kept by most adopters, tested and documented only as far as they show a pattern (Q1) | `auth`, `settings`, `profile`, in both `feature/` and `data` |

The name `Jetpack` alone does not mean demo. `JetpackButton` and `JetpackApp` belong to the template.

**Instructions**

- `AGENTS.md`: add a short "Demo code" section with the rule and the boundary.
  - Limit "add unit tests for new ViewModels/repositories" (`:303`) to template code and an
    adopter's own features.
  - Reword the Home rule (`:301`) as the general pattern: screens observe local storage, and sync
    updates it.
  - Keep the `HomeViewModel` and `HomeNavigation` excerpts, labelled as demo code that illustrates a
    pattern.
- `CONTRIBUTING.md`: add the same rule in one or two lines and link to `AGENTS.md`.

**Tests**

- Reduce the three demo test files as decided in Q2.
- Reuse the tests that already serve as examples outside `home`: `SettingsRepositoryImplTest` for
  repositories and `SettingsViewModelTest` for ViewModels. Commit `8ba479f12` wrote both to be "read
  and copied" and placed them in modules that survive deleting the demo.

**Docs**

- `docs/guide.md`: stays built on `home`. Its Testing section (`:468`) embeds a complete
  `HomeFeatureExampleTest` that does not exist in the repository, so nothing compiles it. Replace it
  with a short explanation that points to the real Settings tests.
- `docs/state-management.md:232-295`: replace `ItemInputExampleTest`, which tests the demo's price
  field, with an excerpt from `SettingsViewModelTest`, and update the suite table.
- `docs/architecture.md:217`: link `SettingsViewModelTest` instead of `ItemViewModelTest`.
- `docs/navigation.md:420` and `docs/guide.md:575`: drop `:feature:home` from the test commands,
  because Q2 leaves that module without tests.
- `docs/data.md:306-405`: rewrite the sync section around the pattern, as decided in Q3.
- `docs/firebase.md:130-180`: present the rules as an example to adapt, and explain what each part
  protects instead of the demo's field list.
- `feature/home/README.md`: reduce it to which patterns the module demonstrates and how to delete
  it. The file must stay, because `scripts/check_docs.py` requires a README introduction for every
  published module.
- `core/room`, `data` and `firebase/firestore` READMEs: describe what the module provides, and name
  the demo types only as the current example.

**What stays documented.** `docs/goal.md` requires limitations that affect a shipped app to be
documented before release. Sync conflicts, collector accumulation and upgrade compatibility stay in
the guides. They are described as limits of the pattern, not of the Home screen.

**Enforcement** (Q4)

- One list file names the demo paths, the demo type names, and the files allowed to use them. One
  script in `scripts/` reads it and uses only the Python standard library.
- It fails on a test file under a demo path that is not on the list, and on a doc or template test
  that names a demo type without being on the list. The message quotes the rule.
- Run it from its own `just` recipe, included in `just verify`, and from `docs.yml`. That workflow
  runs on every pull request and on pushes to `main`, while `ci.yml` runs only on pull requests.
- If the list file is missing, the check passes. An adopter deletes it together with the demo.

**How it is verified.** `just verify`, which runs the remaining tests, the docs link check and the
new check. The script gets its own unit tests beside `scripts/test_check_docs.py`.

## Open Questions

## Resolved

### Q1: Are `auth`, `settings` and `profile` demo code?

- [x] No, they are starter features: kept and edited by most adopters, tested and documented only as
  far as they show a pattern (recommended) — this matches how commit `8ba479f12` treated Settings,
  and still fits `docs/goal.md`, which calls them example code. All 16 of their tests stay. The cost
  is a third category to explain.
- [ ] Yes, everything under `feature/` is demo — the simplest line, and the most literal reading of
  `docs/goal.md`. The cost is that the Settings tests can no longer be the lasting examples, and
  `AuthRepositoryImplTest`, which covers the recent sign-in fix, would go.
- [ ] No, they are full template code, tested and documented like `core:*` — the strongest coverage
  for sign-in. The cost is that it contradicts `docs/goal.md`, so that file would have to change
  first.

### Q2: What should happen to the 41 demo tests?

- [x] Keep a few that show patterns nothing else covers, and delete the rest (recommended) — keep
  about 5 in `JetpackDaoTest` (testing a DAO in memory, soft delete, pending changes) and about 4 in
  `HomeRepositoryImplTest` (push before pull, sync cursor). Delete `ItemViewModelTest`, because
  Settings already shows how to test a ViewModel. The cost is that several known sync defects are
  then recorded only in the docs, not by a test.
- [ ] Delete all 41 — the strictest reading of the request, and `docs/goal.md` allows it. The cost is
  that the template then has no example of testing Room or a synced repository, and nothing checks
  the sync code that adopters are likely to copy.
- [ ] Delete only the tests of demo-only behaviour, about 7 in `ItemViewModelTest` — the smallest
  change. The cost is that 34 demo tests remain, which is most of what this feature set out to fix.

### Q3: Where should the two-way sync documentation live?

- [x] In `docs/data.md`, rewritten around the pattern (recommended) — keep the steps, the diagram and
  the limitations, written for any synced entity. Drop the parts that only describe
  `JetpackEntity`. An adopter who deletes the demo still has the explanation. The cost is a careful
  rewrite, since every statement must stay true of the code.
- [ ] In `feature/home/README.md`, with a short summary in `docs/data.md` — the detail is deleted
  together with the demo. The cost is that adopters lose the limitations just when they write their
  own sync.
- [ ] Leave it as it is — no work and no risk of new mistakes. The cost is that the most
  demo-specific section in the guides stays, as a model for the next agent to follow.

### Q4: How should the rule be enforced?

- [x] The written rule plus a small script in `just verify` and CI (recommended) — a list of demo
  paths and type names, and of the few files allowed to use them. A new test under a demo path, or a
  new doc or template test that names a demo type, fails with a message quoting the rule. Deleting
  the list turns the check off, so it does not get in an adopter's way. The cost is one more script
  to maintain. It also cannot judge content: extra demo tests or text inside an allowed file still
  need a reviewer.
- [ ] The written rule only, in `AGENTS.md` and `CONTRIBUTING.md` — nothing to maintain, and it fixes
  the missing instruction that caused this. The cost is that nothing stops an agent that ignores it.
- [ ] A custom Android lint rule in `:lint` — reports in the IDE while the code is being written. The
  cost is that it cannot check Markdown, where most of the problem is, and it ships to every adopter.

## Out of Scope

- **Removing the demo, or building the refactor tool** named in `docs/goal.md`. That is the separate
  "rename and demo removal" feature listed in `release-ci-safety`. It can reuse the boundary defined
  here.
- **Changing production code** so that `LocalDataSource`, `FirebaseDataSource` and the app shell stop
  naming demo types. That is a refactor across modules and belongs with demo removal.
- **Fixing the demo's defects**, such as ignored save failures or sync conflicts. The audit's runtime
  bugs feature covers those.
- **General documentation accuracy**, including old links to the `fix/docs-v3` branch. Those links
  are corrected only on lines this feature already changes.
- **Rewriting comments and KDoc inside demo source files.** They are deleted together with the code
  they describe. The rule applies to new ones.
- **Changing `docs/goal.md`.** The chosen options all fit its current wording.
