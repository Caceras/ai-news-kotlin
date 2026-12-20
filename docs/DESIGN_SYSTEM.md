# AI Brief design system

## Reading order

A centered wordmark and search open a single column. Show one 16:10 image, a date and format, the lead headline and a short deck. Latest begins immediately below. Each row has a full headline, quiet metadata and a trailing arrow. Every story appears once. Keep the whole row tappable. Sponsored and unconfirmed items stay out of the lead. A breaking story takes priority for 24 hours, then loses its flag.

All story formats share a reader. The headline, date, byline and Listen button come before the image. The active player stays accessible as the text scrolls. A matching inline cover is omitted. Preserve rating, sponsorship, opinion and uncertainty disclosures. Series navigation belongs inside the article.

## Navigation

News, Models, Saved and About are the primary destinations. Keep search and filters local. Group rankings and selected non-router entries under Models. Show dates and attribution, expose details on tap and keep the source one tap away from details.

## Layout

Use the light or dark paper surface with DM Sans and quiet rules. Use the theme’s 20 dp side margin on headlines and reading text. The page stops at 840 dp and prose at 640 dp. The lead and row text can wrap at system font scale. Screen readers get a section heading, selected states and named controls. Reduced emphasis for read headlines must meet the same contrast target.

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

Run `./gradlew testReleaseUnitTest lintRelease assembleInternalSharing`. Check the first screen, article, listening, model filtering, saved items and dark theme in an emulator. ContrastTest checks text pairings at 4.5:1. Manually check large font scale, TalkBack and speech output on a physical phone before a store submission.
