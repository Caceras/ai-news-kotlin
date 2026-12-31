# AI Brief

[Download AI Brief for Android](https://github.com/Caceras/ai-news-kotlin/releases/latest/download/ai-brief.apk) · [Release history and checksums](https://github.com/Caceras/ai-news-kotlin/releases)

AI Brief is a native Kotlin and Jetpack Compose reader. The GitHub download is the public-key test channel. Use the private Play signing process for store distribution.

## Reading

- **Latest** opens on the day's biggest story, then lists the rest by date. Search with the magnifier. Pull down to refresh. Every story has a writer with a page of their own. The writers are AI and say so.
- **Listen** plays English [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M) audio. Tap the floating title for seeking, 15-second jumps or another article. The player follows you across tabs and keeps playing with the phone locked.
- **Directory** holds companies, tools, people, organisations, concepts and every model, each with its own page: facts, relations, stories and discussions. Rank models by intelligence, our own score, intelligence per dollar, cost per task, time per task, use on OpenRouter or age, separately for text, images, video and voice. Figures come from [Artificial Analysis](https://artificialanalysis.ai/) and [OpenRouter](https://openrouter.ai/rankings).
- **Forum** lets anyone start a discussion about anything, or comment on a story. No account. See [the forum](docs/FORUM.md).
- The **…** button on Latest holds privacy, contact, forum rules and reading history.

## Publishing

Four stories a day are researched, written and illustrated by Claude from a scheduled task that follows [the newsroom runbook](docs/NEWSROOM.md). `scripts/edition/publish.py` refuses stories that are old, thinly sourced or already told. GitHub Actions adds [narration](.github/workflows/desk.yml) and [refreshes the model figures](.github/workflows/update-extras.yml) daily.

The owner can still [publish original writing](https://github.com/Caceras/ai-news-kotlin/issues/new?template=publish-story.yml). See the [publishing guide](docs/CONTENT.md).

## Delivery identities

| Variant | Purpose | Signing | Self-updater |
|---|---|---|---|
| sideload | Existing direct phone-test channel | Preserved signing/sideload.jks, intentionally low-trust/public | Yes |
| internalSharing | Play Console Internal app sharing upload | Debug/test key; Google re-signs uploads | No |
| release | Play testing tracks and production AAB | Private upload key via keystore.properties or repository secrets | No |

Application ID: **com.caceras.aibrief**. Minimum SDK **26**, compile/target SDK **36**, Kotlin **2.1.21**, Android Gradle Plugin **8.10.1**, JDK **17**, Gradle **8.11.1**.

The test signing key is not a Play key. In-place phone-test updates preserve the package, certificate and increasing version code. A different Play/internal-sharing certificate cannot update that installation in place.

## Build and verify

```bash
python3 scripts/test_publishing.py
python3 scripts/publish-post.py --validate
./gradlew testReleaseUnitTest lintRelease
./gradlew assembleSideload assembleInternalSharing -PbuildNumber=12
./gradlew bundleRelease  # requires the private Play upload key
```

Versions come from gradle.properties; trusted main builds add the Actions run number to the version-code base. Development follows the repository's existing direct-main model. The Android workflow validates, publishes a signed phone-test APK and a separate internal-sharing APK, and exposes update.json for the existing sideload updater.

The manual **Build signed Play bundle** workflow needs PLAY_KEYSTORE_BASE64, PLAY_STORE_PASSWORD, PLAY_KEY_ALIAS, and PLAY_KEY_PASSWORD. It produces an AAB artifact for review and upload; it does not silently publish to Play.

See [store listing/reviewer text](docs/STORE_LISTING.md), [phone workflow](docs/PHONE_WORKFLOW.md), and [release evidence](docs/release/VERIFICATION.md). Google approval and a cleared inactivity notice must be checked in the actual Console account.
