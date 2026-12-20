# AI Brief

[Download AI Brief for Android](https://github.com/Caceras/ai-news-kotlin/releases/latest/download/ai-brief.apk) · [Release history and checksums](https://github.com/Caceras/ai-news-kotlin/releases)

AI Brief is a native Kotlin and Jetpack Compose reader. The GitHub download is the public-key test channel. Use the private Play signing process for store distribution.

## Reading

- **News** opens on one illustrated lead followed by every other story in date order. Use the magnifier to search text, authors, formats and topics. Pull down to refresh.
- **Listen** reads the story with the Android speech engine. Pause, resume from the current sentence or stop. Install an English voice for offline listening. Leaving the reader stops narration and backgrounding pauses it.
- **Models** includes every listing returned by [OpenRouter across all modalities](https://openrouter.ai/api/v1/models?output_modalities=all), plus [selected projects](scripts/collection.json). Search by company, name or input, filter by output, and tap a row for context, available text prices and a source. Each alias and free or batch variant has its own ID.
- **Benchmarks** shows a dated [Artificial Analysis](https://artificialanalysis.ai/leaderboards/models) Intelligence Index snapshot, highest score per model name. Consult the source for configurations and methodology.
- **Saved** keeps articles on this device. **About** includes [privacy](PRIVACY.md), [contact](CONTACT.md) and reading history controls.

## Publishing

[Publish a story](https://github.com/Caceras/ai-news-kotlin/issues/new?template=publish-story.yml) through the owner-only form. The reader automatically gives each story a featured image or topic illustration and a listening option. See [the publishing guide](docs/CONTENT.md).

The daily [refresh workflow](.github/workflows/update-extras.yml) updates the directory, rankings and legacy radar in the edition. The app builds one labelled automated roundup from recent public listings. The remaining reporting, columns and reviews come from the publisher. External RSS is disabled.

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
