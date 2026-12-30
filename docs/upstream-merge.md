# Upstream merge workflow

This fork tracks [yuliskov/SmartTube](https://github.com/yuliskov/SmartTube). The YouTube client engine — `MediaServiceCore`, ExoPlayer, the InnerTube layer — is upstream's code. The phone UI under `smarttubetv/src/stmobile/` is the only fork-specific source set. Keeping the two in sync is mostly mechanical and mostly automated.

## The two-tier model

| Tier | What happens | Where |
|---|---|---|
| Detect & propose | Daily check for new upstream commits; opens a PR (clean merge) or issue (conflicts) | [`.github/workflows/upstream-sync.yml`](../.github/workflows/upstream-sync.yml) |
| Validate | Confirms the 3 integration points are intact and `stmobile` still builds | [`.github/workflows/stmobile-validate.yml`](../.github/workflows/stmobile-validate.yml) |
| Merge | **Clean PRs auto-merge once `stmobile-validate` is green.** Conflicts, or a failed build, hold the merge and open an issue for a human | `upstream-sync.yml` + branch protection |
| Ship | Human cuts a release after a batch of merges (version bump, signed APKs) | This document |

> **Auto-merge:** clean upstream changes that pass the phone-app build check now merge themselves —
> no action needed. A merge that touches an integration point or breaks the build fails the check,
> is **not** merged, and surfaces as an issue you're emailed about. So "hands-off until something
> actually needs me" is the default.

## Staying informed when you're not actively developing

You don't have to watch this repo to stay in sync:

- **Conflicts / failed builds** open an issue here → GitHub emails you (you own the repo).
- **Every upstream release:** click **Watch → Custom → Releases** on
  [yuliskov/SmartTube](https://github.com/yuliskov/SmartTube) to get an email whenever upstream
  ships a release — your cue to start a session if you want to cut a matching fork release.

Clean day-to-day upstream commits just auto-merge in the background; no notification needed.

## The 3 integration points

These are the only places where the fork touches upstream code. Every upstream merge has the potential to disturb them; `stmobile-validate.yml` greps for each one.

1. **`smarttubetv/build.gradle`** — `stmobile` product flavor block. Sets an explicit `applicationId "com.codesculptor.smartertube"` (NOT a suffix on upstream's `app.smarttube`) and `matchingFallbacks ['ststable']`. If a merge removes the flavor block or changes the id, the APK ships under the wrong package ID. (Renamed from the legacy `app.smarttube.mobile` in the 2026-06 beta — a one-time clean break; the old id does not upgrade in place.)

2. **`common/build.gradle`** — matching `stmobile` flavor block with `matchingFallbacks ['ststable']` so submodules that don't know about `stmobile` fall back to `ststable`. Without this the build fails resolving common-module dependencies.

3. **`MainApplication.setupViewManager()`** at `smarttubetv/src/main/java/com/liskovsoft/smartyoutubetv2/tv/ui/main/MainApplication.java` — must be `protected`, not `private`. `MobileApplication` overrides it to wire the phone activities into the view-manager. If upstream re-narrows it the override is silently inert.

## What clean merges look like

Most upstream changes touch `common/`, `MediaServiceCore/`, or the leanback UI under `smarttubetv/src/main/`. None of those overlap with our `stmobile` source set, so they merge clean. The bot opens a PR like:

```
Upstream sync 2026-06-15 — clean merge
```

with the upstream commit list in the body. Review:

1. Read the upstream commit list — anything that looks like a UI/UX or playback change is worth eyeballing.
2. Let CI run (`stmobile-validate` builds the APK).
3. Side-load the debug APK and smoke-test: home loads, search works, playback works, sign-in works.
4. Merge and tag a new fork release (see [When to bump the version](#when-to-bump-the-version)).

## What conflict merges look like

The bot opens an issue tagged `upstream-sync, conflict` listing the conflicting paths. Typical causes:

- Upstream re-shaped the `productFlavors` block → resolve in `smarttubetv/build.gradle`, keep our `stmobile { ... }`.
- Upstream added a new method to `BrowseView` / `SignInView` / `PlaybackView` → implement it (usually as a no-op) in the corresponding `Mobile*` class. See the rebase runbook for the existing implementations (`updateBadge()`, the 3-arg `showCode(...)`, etc.).
- Upstream renamed an activity referenced from the stmobile manifest → update the manifest.

Manual resolution:

```bash
git fetch upstream master
git checkout -b upstream-sync/manual-YYYY-MM-DD master
git merge upstream/master
# resolve conflicts
git commit
git push origin HEAD
gh pr create --base master --title "Upstream sync — manual merge"
```

Then let `stmobile-validate` run, smoke-test, merge.

## After every upstream merge: check the donation links

`.github/FUNDING.yml` sets the repo's Sponsor button. Upstream's copy points at SmartTube's accounts, so after each merge, clean or manual, check that ours still contains only:

```yaml
ko_fi: codesculptor
custom: ["https://codesculptor.com/donate"]
```

If upstream changed the file, keep ours: `git checkout --ours .github/FUNDING.yml` during a conflicted merge. Leave `common/src/main/res/values/donations.xml` as upstream has it; the phone app has no screen that shows it.

## MediaServiceCore tracks upstream

`MediaServiceCore` points at [yuliskov/MediaServiceCore](https://github.com/yuliskov/MediaServiceCore) like any upstream sync. From 2026-09-30 to 2026-10-07 it was pinned to the CodeSculptor fork branch `smartertube` (upstream plus `FormatInfoWrapper.mTryInnertubeFirst = false`, so videos load through the legacy visionOS-first path) to fix [#53](https://github.com/CodeSculptor/SmarterTube/issues/53) and [#52](https://github.com/CodeSculptor/SmarterTube/issues/52). Upstream now defaults to `false` itself, so the pin was dropped. The fork branch still exists as a fallback.

If slow video start (#53) or empty-caption crashes (#52) ever return, check `FormatInfoWrapper.kt` for `mTryInnertubeFirst` and re-pin to the fork branch (`.gitmodules` url `CodeSculptor/MediaServiceCore`, `branch = smartertube`).

## What to do when validate fails

If `stmobile-validate` flags a missing integration point on a PR:

- **Point 1 missing** → restore the `stmobile { ... }` block in `smarttubetv/build.gradle` with `applicationId "com.codesculptor.smartertube"`, `matchingFallbacks ['ststable']`, the `targetSdkVersion`, and the `versionCode`/`versionName` lines (increment the fork `versionCode` monotonically; see [When to bump the version](#when-to-bump-the-version)).
- **Point 2 missing** → restore the `stmobile { matchingFallbacks ['ststable'] }` block in `common/build.gradle`.
- **Point 3 missing** → widen `MainApplication.setupViewManager()` from `private` back to `protected`.

If the build step fails:

- Class-not-found / method-not-found in `Mobile*` files → upstream changed an interface; implement the new signature in the corresponding `Mobile*` class.
- Manifest-merger error → check if a TV-only activity referenced from the stmobile manifest got renamed or removed upstream.

## When to bump the version

Each upstream version bump (`31.70` → `31.71`) is a fork release boundary. Convention:

- `versionCode` — increment **monotonically by 1** past the last shipped fork release; it is *independent* of the upstream code. (The old `upstream × 10` rule was abandoned at 31.77, when upstream's own `versionCode` stopped tracking its `versionName`. Shipped so far: alpha1–4 = 23701–23704, beta1 = 23705, 1.0 = 23706, 1.1 = 23707 — so the next release is **23708**.)
- `versionName` = `<upstream>-mobile-<maturity>` (e.g. `31.90-mobile-1.1`; earlier `31.77-mobile-beta1`). Maturity is now a semantic `<major>.<minor>`, not `alpha`/`beta`.
- Bump in the `stmobile` flavor block of `smarttubetv/build.gradle` only — never in `defaultConfig` (that's upstream's).

After a clean merge and bump: `assembleStmobileRelease`, tag, then `gh release create` with the 4 ABI APKs. Use `--prerelease` **only** for alpha/beta builds; drop it for stable `1.x` releases.

**Re-pinned 2026-11-19 (search filter combinations).** `MediaServiceCore` is again pinned to the CodeSculptor fork, branch `search-filter-encoder` (upstream plus one commit: `SearchFilterHelper` builds the protobuf search params instead of a partial lookup table, so every combination of upload date, duration, type, features and sort works; unit-tested). Upstream MediaServiceCore bumps now conflict only if they touch `search/SearchFilterHelper.java`; otherwise merge them into the fork branch (`git fetch origin; git merge origin/master` in `MediaServiceCore`, push to the fork, bump the pointer). Offer the commit upstream to yuliskov; once it lands, drop the pin (`.gitmodules` url back to `yuliskov/MediaServiceCore`, no `branch`).

**Second fork commit 2026-12-14 (sign-in, [#134](https://github.com/CodeSculptor/SmarterTube/issues/134)).** The same branch also carries `AuthService.getAccessTokenWait` retrying after a failed token poll, so one network error no longer ends device-code sign-in. **Third commit, same day:** `YouTubeAccountManager` retries the account list after approval and reports a failure (`ACCOUNTS_LOAD_FAILED`, used by the phone sign-in screen) instead of finishing with no account saved. Do not drop the pin until upstream has **all** of them.
