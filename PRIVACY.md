# AI Brief Privacy Policy

Effective date: 31 December 2026

AI Brief (Android package `com.caceras.aibrief`) is published by Caceras. Contact for privacy, editorial corrections and support: rikicaceras@gmail.com.

## Reader accounts and permissions

AI Brief does not require an account, and reading it needs no name. It does not request location, contacts, microphone, camera, advertising ID, or access to shared files. The app uses Internet access, a media playback foreground service and a wake lock for uninterrupted narration. Android may show the playing article title on your lock screen. It has no advertising or analytics SDKs and does not generate content from reader prompts.

## The forum

Reading the forum sends no information about you beyond an ordinary Internet request. If you write in it, the publisher's server stores:

- the name you choose, which everyone can see. It does not have to be your real name
- what you write and when, which everyone can see
- a fingerprint (one-way hash) of a random key that the app creates on your phone the first time you post. It lets you, and nobody else, delete what you wrote
- if you report a post: the reason, the time and a one-way hash made from your IP address, so that one network counts once

To stop mass sign-ups the server also keeps a hash of IP addresses in working memory. It asks for no email address, phone number or advertising ID, and it does not record what you read.

The server belongs to the publisher and is hosted by HostUp in Sweden. You can delete one post from its menu, or everything you have written and your name with **Delete my forum posts** in the menu on the first page. Deleted text leaves the forum at once and leaves the backup copies as they are replaced. If you clear the app's storage or uninstall first, the key is gone; email us the name and we will remove the posts. Posts that break the [forum rules](https://github.com/Caceras/ai-news-kotlin/blob/main/docs/FORUM.md) are removed. The people you hide are remembered only on your phone.

The legal ground for this processing is our legitimate interest in running the forum you chose to write in. In the EU you may ask for access, correction or erasure, and complain to the data protection authority (in Sweden, IMY).

## Your device

Cached editions, articles saved in earlier versions and the list of stories you have opened stay in private app storage on your device. The reader follows your Android text size. Search runs locally on your device. Images and narration can be cached in private app storage. The audio cache keeps up to 96 MiB of recent playback. Android cloud backup is disabled for app data.

We do not upload your bookmarks, reading history, or search queries. Local data remains until you remove a saved article, tap Clear reading history in the menu on the first page, clear the app’s storage in Android Settings, uninstall the app, or the system removes a cache. These actions do not delete copies of our public articles from the publication.

## Network requests and hosting

When you tap Listen, the app requests a public MP3 from GitHub Releases and its delivery network. The publisher prepares this audio with Kokoro in GitHub Actions. No article text is sent from the phone for synthesis. AI Brief does not record audio. The app downloads public articles, model listings and rankings from GitHub’s raw content hosting over HTTPS. If a story has a cover image, the app requests it from the image URL chosen by the publisher. The bundled illustrative artwork needs no image request. The Play-compatible edition does not request third-party RSS feeds.

Normal Internet requests disclose connection information to the receiving host, including the requesting IP address, the requested URL, the request time, and an app user-agent. Hosting providers may retain this information for content delivery, reliability, security and abuse prevention under their own policies. We do not use these requests to build reader profiles or to show targeted advertising. Provider retention is controlled by the provider, not by clearing app storage.

GitHub’s privacy statement: https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement

The separate direct-install test edition can also check GitHub Releases for app updates and download a new test APK. This self-update feature and its package-install permission are excluded from the Play-compatible edition. It sends no saved articles or search queries.

## Links, sharing and email

Source, contact and privacy links open in your device’s browser. Those websites operate under their own privacy policies. If you email the editor, your email service shares your address and message with the recipient.

Support correspondence may be kept as needed to answer your request and resolve the reported issue. To request deletion of correspondence we control, contact the email below. We cannot delete an email provider’s or hosting provider’s independent records.

## Security, retention and deletion

The app disallows cleartext HTTP traffic and uses private Android app storage. No reader account is created. Forum posts are deleted as described above. To delete local app data, use Android Settings > Apps > AI Brief > Storage > Clear storage, or uninstall. Requests relating to support correspondence can be sent to rikicaceras@gmail.com.

## Changes and contact

If the app’s data practices change, this policy and the Play Console declarations must be updated. Questions or correction requests: rikicaceras@gmail.com. Publisher and contact details: https://github.com/Caceras/ai-news-kotlin/blob/main/CONTACT.md
