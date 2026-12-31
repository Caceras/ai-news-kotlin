# Notes for automated runs

Read this first on every run. Keep it short and current.

## Goal and rules

- Bring AI Brief (`com.caceras.aibrief`) to Google Play release quality: lean, fast, policy-compliant. Fix Play-review risks before adding features.
- Work on the session branch, open a PR, and merge it yourself with **rebase** once these pass locally with 0 test failures and 0 lint errors:
  `./gradlew testReleaseUnitTest lintRelease assembleInternalSharing`
- **Start each run by checking open PRs.** Earlier runs have left gated PRs open and unmerged. Verify each one (check out the branch, run the gates, check review comments) and merge it before starting new work.
- After merging, confirm the **Android** workflow on `main` is green and a new release (`build-<versionCode>`) is published.
- A docs-only change (`**.md`, `docs/**`, `content/**`) does not trigger the Android workflow and produces no new release. That is expected.
- Never claim Play Console actions, uploads or approvals. Only the owner can do those.

## Local build setup (cloud container)

The container has JDK 21 and no Android SDK. Gradle pins Kotlin's JVM target to 17, so JDK 21 works.

```bash
mkdir -p ~/android-sdk/cmdline-tools && cd ~/android-sdk
curl -sSfLo ct.zip https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
unzip -q ct.zip -d cmdline-tools && mv cmdline-tools/cmdline-tools cmdline-tools/latest
yes | cmdline-tools/latest/bin/sdkmanager --sdk_root=$HOME/android-sdk "platforms;android-36" "build-tools;35.0.0" "platform-tools"
echo "sdk.dir=$HOME/android-sdk" > <repo>/local.properties   # git-ignored
```

Maven Central (`repo.maven.apache.org`) returns **HTTP 429** from this container, and the Gradle plugin portal redirects there. Use Google's Maven Central mirror through a user-level init script so the repo is unchanged:

```groovy
// ~/.gradle/init.d/mirror.gradle
def mirror = 'https://maven-central.storage-download.googleapis.com/maven2/'
def swap = { repos ->
  repos.removeAll { it instanceof MavenArtifactRepository &&
    (it.url.toString().contains('repo.maven.apache.org') || it.url.toString().contains('plugins.gradle.org')) }
  repos.maven { url mirror }
}
settingsEvaluated { s ->
  swap(s.pluginManagement.repositories)
  swap(s.dependencyResolutionManagement.repositories)
}
```

A cold build of the gates takes about 3 minutes.

## Checking results

- Tests: sum `tests`/`failures` across `app/build/test-results/testReleaseUnitTest/*.xml`.
- Lint: count `severity="Error"` and `severity="Fatal"` in `app/build/reports/lint-results-release.xml`.
- Workflow status: query it with the GitHub MCP `actions_list` tool. Unauthenticated `curl` polling of `api.github.com` from the container returns nothing useful, so a Monitor built on it stays silent. The Android run takes about 6 minutes.
- Play artifact: `python3 scripts/check-play-artifact.py app/build/outputs/apk/internalSharing/app-internalSharing.apk` checks that no self-update code or install permission is present, and that every native library supports 16 KB pages (Play requirement for Android 15+ targets).
- Source-link audits: plain `curl` gets bot-blocked (FTC returns 404, doi.org and oscars.org 403, YouTube 429). Confirm a suspect link with WebFetch before changing content.

## Working style the owner wants

- Ship in small, frequent merges so changes are visible on the phone; do not batch 20+ minutes of work. Pre-launch: speed over polish.
- Images the owner pastes inline are not saved as files; ask for files when they matter.

## Owner-only blockers (already reported, do not re-notify)

- `AA_API_KEY` secret (optional: the public leaderboard is read without it).
- Data safety form: must be updated for the forum before a store release, see the end of `docs/STORE_LISTING.md`.

- Play Console account verification, upload key, and the four `PLAY_*` repository secrets for **Build signed Play bundle**. See `PLAY_RELEASE_CHECKLIST.md`.
- GitHub Pages is not enabled, so the privacy and contact links point to `PRIVACY.md` and `CONTACT.md` on GitHub.

## Design and publishing (November 2026 redesign)

- The look is a strict design system: `docs/DESIGN_SYSTEM.md`. Colours, fonts, type, shapes and spacing live only in `ui/theme/Theme.kt`; `DesignRulesTest` fails the build on raw values elsewhere. Add a token instead of an exception.
- Text colours must reach 4.5:1 on their surface (`ContrastTest`). Accent colours that fail as text get a separate text token (`breakingInk`, `opinionInk`); when a screen sets a role as text on a new surface, add the pair to the test.
- Story types (`StoryFormat`) each have one reader header. Reviews carry `rating` 1–5. Front-page order is `FeedLayout.compose`: one lead, then everything by date with a picture.
- Posts can carry `series` ({id, title, part, of}), `imageCredit`, and `video` blocks (still + play button; opens outside the app).
- Data modules live under `extras` in `content/posts.json` (`rankings`, `directory`, `boards`, `entities`, `authors`, `reviews`), refreshed by `scripts/update-extras.py` and `.github/workflows/update-extras.yml` (daily). `--local` only copies `content/entities.json`, `authors.json` and `reviews.json` into the edition: run it after editing them. Every module must name its source. `radar` is kept for older app versions.
- **The owner's own reference screens are in `docs/design/references`. Look at them before any visual work.** Save every new example he sends there the same day, so he never has to send it twice.
- Story covers follow `docs/NEWSROOM.md`: a news-style photograph that fills the frame, with the real logo printed on a wall, screen or laptop inside the scene (`scripts/edition/cover.py`). Series keep their own artwork. A replaced picture always gets a new file name. The owner rejected pictures split into photo and logo panel, logo boxes over a photo, objects on coloured paper, cut-out photo collages and the flat house style.
- A film's or video's thumbnail, poster or still is not licensed just because the video is free to watch (The Thinking Game's YouTube thumbnail, with festival logos, had to be replaced). Reviews get a house illustration. `imageCredit` must name who really made the picture.
- `scripts/snapshots/Snaps.kt.txt` and `StoreSnaps.kt.txt` call screen functions directly; when a screen gains a parameter, update both or the snapshot script stops compiling.
- Bottom tabs are Latest, Directory, Forum (`docs/DESIGN_SYSTEM.md`). Pages stack in `RouteStack` (`Routes.kt`), each with its own saved state; a new page is a new `Route` and a branch in `AiBriefApp`.
- The owner wants minimum clutter above everything else.
- Writers are AI and labelled as AI. Never give them human photos or invent a life for them. Never seed the forum with invented people.
- The forum server is `server/` (Node, SQLite, no dependencies), deployed by Dokploy from this repository to `https://caceras.com/aibrief`. See `docs/FORUM.md`. App and server limits (title 120, text 4000, name 24) must match.
- Real use is checked on an emulator: run **Verify Android device** from `main` with `source_sha` set to the commit, a branch commit too, before merging navigation changes.
- The owner publishes from the **Publish a story** issue form (`.github/ISSUE_TEMPLATE/publish-story.yml` → `publish-from-issue.yml` → `scripts/issue_post.py` → `scripts/publish-post.py`). Editing the issue revises the story; Action = Unpublish removes it. Owner-only. Issue pictures are saved as `issue-<n>-<slot>-<hash>.webp`, so a replaced picture gets a new address (phones cache pictures by address forever), and pictures the story no longer uses are deleted.
- See screens without a device: `SNAPSHOT_PYTHON=<venv>/bin/python scripts/render-snapshots.sh <out>` (Paparazzi in a throwaway copy, about 3 minutes; covers load from `content/media`). Read PNGs with a venv Pillow; the system Pillow is broken.
- Play screenshots come from `StoreSnaps` in the same script (`store-*.png`, 1080 × 1920 RGB, real edition only, never invented headlines). Copy them to `docs/play/screenshots` after a visible design change. Paparazzi shrinks to 1000 px unless `useDeviceResolution = true`.
- Breaking lasts `BREAKING_WINDOW` (24 h from `updatedAt ?: publishedAt`). `AiBriefApp` maps stale breaking stories to NEWS (`NewsArticle.asOf`) for every screen; check `isBreakingAt`, never `format == BREAKING` with a clock of your own.
- Sponsored posts must name a sponsor (parser drops them otherwise) and never lead. Opinion must be signed by a person.
- Never publish demo or placeholder stories to the live edition, even when they are labelled, to preview a design (a fake "Astra released" breaking story with a real logo had to be pulled). Preview designs in Paparazzi snapshots. `publish-post.py` rejects "demo story", "placeholder story" and "not real news".

## Code rules learned

- Never read disk (assets, SharedPreferences, cache files) on the main thread at startup. `NewsViewModel` loads the device copy on `Dispatchers.IO` and exposes `isLoading`; keep new startup work there. `AiBriefApp` calls `ReportDrawnWhen { !edition.isLoading }` (time to full display); if startup gains another wait, add it to that predicate.
- The same applies to taps: `toggleSaved` updates the shelf in memory and persists on `Dispatchers.IO` under a `Mutex`. Do not call `NewsRepository` disk methods from UI callbacks.
- Close every `HttpURLConnection` in a `finally`, including early returns.
- A `git fetch origin main <branch>` aborts entirely if the session branch does not exist on the remote yet, leaving `origin/main` stale. Fetch `main` on its own.
- Keep `res/mipmap-anydpi-v26`. Lint flags it as `ObsoleteSdkInt`, but renaming it to `mipmap-anydpi` breaks resource linking (`mipmap/ic_launcher not found`).
- Web links open in a Custom Tab via `rememberLinkOpener()` (`ui/components/BrowserTab.kt`, protocol extras, no androidx.browser dependency) so Back returns to the story. Use it for any new web link; videos keep a plain `ACTION_VIEW` so the video app opens.
- Every external intent tells the reader when nothing can handle it (`startOrExplain` in `MainActivity`, a toast in `PostBlockContent`). Do not swallow `ActivityNotFoundException` silently.
- Back from a story is predictive (`PredictiveBackHandler` + `BackPreview`, manifest `enableOnBackInvokedCallback`). Every back handler must go through `OnBackPressedDispatcher` (Compose `BackHandler`/`PredictiveBackHandler`); never override `onBackPressed` or catch `KEYCODE_BACK`.
- Returning to the app refreshes the edition only after 30 minutes (`refreshIfStale`, monotonic clock). Do not refresh on every resume.
- `AsyncArticleImage` seeds its state from `ArticleImageCache.cached` so memory-cached pictures draw in the first frame. Keep that when changing the loader.
- `ArticleImageCache.onTrimMemory` (called from `MainActivity.onTrimMemory`) halves decoded images when the UI is hidden and drops them in the background. Route any new in-memory cache through the same hook.
- Large screens: screens centre in `Measure.page` (840 dp); reader text stops at `Measure.text` (640 dp) via `readingMeasure()` in `ArticleReader`. Use `Measure`, never a raw `widthIn(max = …dp)` (`DesignRulesTest`).
- Cards must grow with large system text, not clip it: use `heightIn(min = …)` for a designed shape, never a fixed `aspectRatio` on a box holding text. Sponsor disclosures (`SponsorPill`, sponsored `Tag`) wrap and are never ellipsized. `scripts/render-snapshots.sh` renders a `largeText` (fontScale 2) snapshot to check; it scrolls, so a card cut at the bottom edge of that PNG is the screen ending, not clipping. Line caps on card text go through `scaledLines(n)` (grows with font scale), never a bare `maxLines = n`.
- The edition fetch sends the stored ETag (`OwnerPostsValidator`); a 304 reuses the cached document. Store or clear the ETag together with `OWNER_POSTS_KEY`, never one without the other.
- Material 3 here is 1.3 (BOM 2025.04.01): pull-to-refresh is `@ExperimentalMaterial3Api` and `PullToRefreshBox` has no `enabled`; use `Modifier.pullToRefresh(..., enabled = …)` plus `PullToRefreshDefaults.Indicator`. Snackbars take `inverseSurface`/`inversePrimary` from `materialColors` in `Theme.kt` (masthead navy, `mastheadAction`).
- Opened stories are remembered on the device (`ReadHistory`, `NewsUiState.readIds`, persisted on `Dispatchers.IO` like the shelf). `Headline` mutes read headlines through `LocalReadStories`, provided only around the tab pager, never the reader. Up Next prefers unread stories. PRIVACY.md and `docs/privacy.html` mention this list; update both if more local data is kept.
- The reader's Aa button (`ReaderTextSize`, scales in `ReaderScale`) enlarges only the story header and body by swapping `LocalDensity.fontScale`; it is stored like the read list and listed in PRIVACY.md and `docs/privacy.html`.
- `app/src/main/baseline-prof.txt` compiles the app's own code ahead of time (wildcards over `com/caceras/aibrief`). To check it works, map `app/build/intermediates/r8_art_profile/<variant>/minifyInternalSharingWithR8/baseline-prof.txt` back through `outputs/mapping/<variant>/mapping.txt`; grepping for `caceras` alone undercounts because R8 renames classes.
- Never run two Gradle builds on the repo at once (e.g. a background setup build plus a gate run): they corrupt `app/build`. If that happens, `./gradlew --stop`, `rm -rf app/build .gradle/kotlin` and rerun (a lint crash naming a missing `SuspiciousModifierThenDetector` class is the same corruption).
- Topic illustrations (`editorial_*`, 1200 px) load through `AsyncArticleImage(bundledArt(id), …)`, decoded off the main thread at box size and shared in `ArticleImageCache`. Never draw them with `painterResource` (one full-size main-thread decode per card). The fallback is composed only while the picture is missing or fading in. Snapshots do not render bundled art (the placeholder shows instead); every live story has a cover, so this only affects cover-less test data.
