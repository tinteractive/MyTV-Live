# Contributing to MyTV Live

Thank you for wanting to help. MyTV Live is a small project with one maintainer; these few rules keep it manageable.

## Ways to help

You do not have to write code.

- **Try it on your TV, box or stick** and report what works and what does not. MyTV Live is developed on one Philips
  Android TV (Android 11), so reports from other brands, Google TV and newer Android versions are the most useful thing
  you can give. Say which device and Android version.
- **Report a problem or suggest an idea:** open an [issue](https://github.com/tinteractive/MyTV-Live/issues/new/choose).
- **Improve a translation**, or check one you speak well.
- **Fix something or build something:** see below.

Never put your provider's address, your user name, your password or a playlist link in an issue, a pull request or a
test. Security problems do not go in a public issue: see [SECURITY.md](SECURITY.md).

## Wanted

Good places to start, roughly from small to large:

- Testing and fixes for other TVs and boxes: decoders, picture subtitles, tunnelled playback and the remote's keys
  differ per device.
- Providers that describe catch-up in a way MyTV Live does not understand yet (with the provider's details removed).
- Accessibility: nothing has been tested with TalkBack on a real TV.
- More languages.

For anything larger than a small fix, open an issue first and wait for a reply, so nobody does work that cannot be
merged.

## What fits MyTV Live

MyTV Live is a calm player for a subscription the viewer already has: no account, no ads, no tracking. Changes should
keep it that way.

- **Better before more.** Everything people do often takes two or three presses; when in doubt, fewer settings.
- Everything works with a remote: arrows, OK and Back. No touch-only or pointer-only controls.
- No channels, playlists, provider lists or links to them: not in the app, not in the repository, not in issues. (The
  demo's channels are made up and play one open-licence film.)
- Nothing new is sent off the TV without discussion, and whatever is sent is listed in [docs/PRIVACY.md](docs/PRIVACY.md).
- No API keys or other secrets in the code.
- New dependencies need a good reason: the APK is about 2 MB and should stay small.
- Out of scope: recording, multiview, themes, social features, VPN, plugins and statistics.

## Making a change

Building, running on a TV and the tools are described in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md); how the app is put
together in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

1. Fork the repository and make a branch from `main`.
2. Keep a pull request to one subject. Small pull requests are reviewed sooner.
3. Run what CI runs, from the `android` folder:
   ```
   ./gradlew :app:testDebugUnitTest :app:lintRelease :app:detekt :app:assembleRelease
   ```
   Add a unit test for new logic that can be tested without a device (parsing, sorting, time rules).
4. In the pull request, say what you tested and on which device.

Some things have their own place:

- **Texts** the viewer sees are in the table in `tools/strings.py` (English, Dutch, German, French) and in one file per
  other language in `tools/strings/`. Change them there
  and run `python tools/strings.py`, which writes the `strings.xml` files; commit both. If you do not speak a language,
  add your best translation and say so. A setting's explanation must fit on one line on a 1080p TV
  (`python tools/check_subtitles.py`).
- **Screenshots** must not show your provider, your channels or broadcasts: use the demo (Demo in the welcome screen).
- **Code style:** Kotlin official style, English names and comments. Comments explain why, not what.

## Sign your work (DCO)

Contributions are accepted under the project's licence, [GPL-3.0-only](LICENSE). Each commit must carry a
`Signed-off-by` line, which states that you wrote the change or have the right to submit it
([Developer Certificate of Origin 1.1](https://developercertificate.org/)):

```
git commit -s -m "Guide: jump to tomorrow"
```

This adds `Signed-off-by: Your Name <you@example.com>` using your git name and e-mail address.

## Conduct

Be kind and to the point; assume the other person means well. See [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).

## Releases

Only the maintainer publishes releases. Release tags (`v*`) and the `main` branch are protected.
