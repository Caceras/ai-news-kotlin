# AI Brief design system

## The rule above the others

Nothing on a screen that the reader does not need there. When in doubt, leave it out or put it one tap away.

## Reading order

A centered wordmark and search open a single column. Show one 16:10 picture and the lead headline, then every other story by date: picture on the left, headline, and one quiet line with the kind of story and the date. Every company or tool a headline names has its logo right before the name, up to three (`HeadlineMarks.kt`). Omit reading times. Every story appears once, and the whole row is tappable. Sponsored and unconfirmed items stay out of the lead. A breaking story takes priority for 24 hours, then loses its flag.

All story formats share a reader. One row contains Back, the story type and Listen. It scrolls away with the headline and the writer. After the text come the sources, what the story is about, comments and one Up next story. The active player floats above the bottom edge across articles and tabs. Preserve rating, sponsorship, opinion and uncertainty disclosures.

## Navigation

Latest, Directory and Forum, with icon and word. Every page opened on top of a tab goes on one stack, so Back always returns one step, with the scroll position kept (`Routes.kt`).

The owner's example screens are in `docs/design/references`. Compare with them before changing a list.

The chosen tab and a screen's one main button are the house red (`brandInk`, `brand`). Nothing else is.

The directory has one strip of kinds, then an open search field that searches the chosen kind, then the number of entries. A tool or a person has the company's small logo in the line under the name, and an idea has a line icon (`ConceptIcons.kt`). In a ranking a row is place, logo, name, bar and figure, and equal figures share a place. Models add two choices, kind of output and order, and an information button that explains the number. Never show two numbers in one row. An entry's page is always in the same order: name, two sentences, facts, models, related, stories, discussions. People get their initials on a colour, never a photo: we hold no licensed portraits.

The forum has one strip, one search field and one button. A row is a face, a title and one quiet line. Faces are pixel creatures drawn from the member's id. The name is asked for once, when somebody posts for the first time.

Never use boxes or cards with a coloured left edge.

## Layout

Use the light or dark paper surface with DM Sans and quiet rules. Use the theme’s 20 dp side margin on headlines and reading text. The page stops at 840 dp and prose at 640 dp. The lead and row text can wrap at system font scale. Screen readers get a section heading, selected states and named controls. Reduced emphasis for read headlines must meet the same contrast target.

## Layout stability

Keep each header inside its swipeable page. When moving between tabs, the title must have the same vertical coordinate during the gesture and after release. Keep update actions in the settings sheet. A dot on the existing menu button signals an update without moving the lead.

Keep the current rows in place during a background refresh while the reader is scrolling or away from the top. Show the new edition at the top and use it immediately for search. Reserve each image’s final aspect ratio, show a topic illustration only on failure, and share work for identical images. A cached cover should be visible in the first frame.

Reserve the widest Listen control label at the active text scale. Keep one line and a track in the floating player, including loading and failure. Verify at 200% font scale by starting an uncached recording offline, reconnecting and tapping retry. The close button and byline must stay in the same position throughout. Compare vertical bounds using Android screenshots and the accessibility tree.

## How the rules are enforced

| Rule | Where it lives | What fails if broken |
|---|---|---|
| Colours, fonts, type sizes and weights, corner shapes and spacing are defined once | `ui/theme/Theme.kt` | `DesignRulesTest` fails the build on any raw `Color(0x…)`, `.sp`, `FontWeight.`, `FontFamily`/`Font(`, `MaterialTheme.typography`/`colorScheme`, `RoundedCornerShape(`, or literal dp in `padding`, `spacedBy`, `Spacer` or `widthIn(max = …)` anywhere else |
| Every format shares one reader and one list row | `ui/components/StoryCards.kt`, `ArticleReader.kt` | Posts cannot carry styling; unknown fields are ignored |
| Front-page order | `FeedLayout.kt` | `FeedLayoutTest` |
| Story types, limits and labels | `scripts/publish-post.py`, `OwnerPosts` parser | `test_publishing.py`, `StoryFormatTest`, the Content workflow |

To change the look, change a token in `Theme.kt`, and the whole app follows.
Adding a one-off value on a screen is not allowed. If a screen genuinely
needs something new, add a named token or role for it first.

## Checks

Run `./gradlew testReleaseUnitTest lintRelease assembleInternalSharing`. Check the first screen, article, listening, model sorting, saved items and dark theme in an emulator. ContrastTest checks text pairings at 4.5:1. Manually check large font scale, TalkBack and speech output on a physical phone before a store submission.

## Measuring performance

Use `scripts/profile-android.py` on a dedicated Android 14 test emulator at 1080 × 2340, 440 dpi, standard text and default animations. Install the minified APK, disable networking to keep the edition fixed, and let the emulator finish booting. Set `ANDROID_SERIAL` to that emulator. Stop local builds before measuring.

```sh
python3 scripts/profile-android.py /tmp/brief-before --reset-emulator-app
# Install the next APK, keeping the display, edition and renderer unchanged.
python3 scripts/profile-android.py /tmp/brief-after --reset-emulator-app
```

The opt-in flag clears AI Brief data on the selected test emulator. One unmeasured launch precedes five measured cold launches. Compare the median Android fully drawn time separately from first display. Each of three journeys scrolls News, returns to the lead, opens and scrolls the reader, goes Back, then switches to Models, scrolls and returns to News. Inspect the screenshots for navigation mistakes before comparing the frame totals. Use the Android janky frame count divided by rendered frames, plus slow UI thread counts and the raw per-step frame dumps. Shorter animations can render fewer frames. Software rendering and host contention affect the results, so repeat on physical hardware before making frame-rate claims.
