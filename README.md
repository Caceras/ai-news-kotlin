# AI Brief

[Download AI Brief for Android](https://github.com/Caceras/ai-news-kotlin/releases/latest/download/ai-brief.apk) · [Release history and checksums](https://github.com/Caceras/ai-news-kotlin/releases)

AI Brief is a native Kotlin and Jetpack Compose reader. The GitHub download is the public-key test channel. Use the private Play signing process for store distribution.

## Reading

- **News** opens on one illustrated lead. The next four stories have thumbnails, then the list becomes text only. Search stories with the magnifier. Pull down to refresh.
- **Listen** plays English [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M) audio. Tap the floating title for seeking, 15-second jumps or another article. The player follows you across tabs and keeps playing with the phone locked. Tap × to close it. First playback needs a connection.
- **Models** offers one row per model from the [OpenRouter catalogue](https://openrouter.ai/api/v1/models?output_modalities=all) and [editorial additions](scripts/collection.json). Tap a model for its capabilities and available prices. Search by company, name or modality. Tap Newest to sort by name, company, context size, input price or [Artificial Analysis](https://artificialanalysis.ai/leaderboards/models) Intelligence Index. Scores reflect the best reported setting per name in the dated top ten. Unscored entries remain below them.
- Use the **…** button on News for privacy, contact and reading history. Older bookmarks remain available in that menu. These settings stay on the device.

## Publishing

The [news desk](.github/workflows/desk.yml) checks [publisher feeds](scripts/desk/sources.py) every three hours. It writes attributed, illustrated English briefs with a locally run language model and produces Kokoro audio before publishing. Automated summaries can contain mistakes. The [daily refresh](.github/workflows/update-extras.yml) feeds the directory, ranking and model reports. See [operations and safeguards](docs/NEWSROOM.md).

The owner can still [publish original writing](https://github.com/Caceras/ai-news-kotlin/issues/new?template=publish-story.yml). Named opinions, deep reviews and sponsored articles remain editorial. See the [publishing guide](docs/CONTENT.md).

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
