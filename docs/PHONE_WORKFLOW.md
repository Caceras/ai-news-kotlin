# AI Brief on your phone

Describe changes in plain language. Codex handles implementation, verification and the repository's release process, then sends a build-specific download link.

## Install and update the phone-test app

[Download the latest phone-test APK](https://github.com/Caceras/ai-news-kotlin/releases/latest/download/ai-brief.apk) from the official GitHub release. The test signing key is public. Verify the download against the checksum included in that release and avoid third-party APK mirrors.

Android may ask to allow installation from your browser. The direct-install test edition checks GitHub for updates at launch and when you tap Latest again or pull down on it. If a new build is offered, tap install and complete Android's installer. The existing sideload signing key is preserved so normal test updates retain saved articles.

If an update is refused, tell Codex the exact message and build number before uninstalling: saved articles are local and uninstalling deletes them. The app does not promise that a differently signed Play/internal-sharing installation can update the sideload one in place.

## Publish daily

Use [Publish a story](https://github.com/Caceras/ai-news-kotlin/issues/new?template=publish-story.yml) from the repository owner account. Edit the same issue for corrections. A scheduled article is visible in the public repository before its publication date. Use only artwork you have permission to publish. The reader automatically provides Listen. No recording or app update is required. See [the publishing guide](CONTENT.md).

## Reader controls

- Latest shows the lead and then every story by date.
- The search action searches headlines and article bodies on your device.
- Tap Listen in any story. Start online to stream the English recording. Tap the player title for seeking and 15-second skips.
- Directory opens companies, tools, people, concepts and models. Models can be ranked by intelligence, our score, value, cost, time, use and date.
- Forum lets you start a discussion, reply, report, hide and delete.
- Open a story, tap its bookmark, then open … on Latest to read it again.
- Source links open in your browser; Share uses Android's share sheet.
- The menu on Latest contains publisher, contact/corrections and privacy links, plus the installed version.

If offline, the app shows bundled or cached original writing and labels that state. Saved article bodies remain readable without an account.

## Google Play delivery

**ai-brief-internal-sharing.apk** is the separate file for Play Console's Internal app sharing upload page. It has no self-updater; Google re-signs uploads on that route. It is not a production-track artifact.

A Play testing/production release uses a **signed AAB** with the correct private upload key and Play App Signing. The public test key is never the production upload key. See [the launch plan](PLAY_LAUNCH_PLAN.md) for today's account actions, closed-testing rules, declarations and the submission gate.
