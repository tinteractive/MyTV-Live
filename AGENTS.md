# Instructions for AI coding agents

This file is for an AI agent (Claude Code, Codex, Gemini CLI, …) that a person asks to **install MyTV Live on their
TV**, or to work on its code.

## Installing MyTV Live on a TV

Work with the person step by step. Change nothing on the TV before they have said yes to the plan.

1. **Ask** which TV or box it is and whether it is Android TV or Google TV. The simplest way needs no computer at all:
   the Downloader app on the TV ([docs/INSTALL.md](docs/INSTALL.md)). Offer that first.
2. **With adb**, when they prefer it. They prepare the TV with the remote (you cannot): Settings → Device preferences →
   About → OK on **Build** seven times, then Developer options → **USB debugging** (and **Network debugging** where it
   exists). Then:
   ```
   adb connect <tv-address>:5555
   adb install -r MyTV-Live.apk      # https://github.com/tinteractive/MyTV-Live/releases/latest/download/MyTV-Live.apk
   adb shell am start -n com.tinteractive.mytvlive/.MainActivity
   ```
   The person must accept **"Allow USB debugging?"** on the TV themselves.
3. **Hand over to the app.** The welcome screen asks for the language, the subscription and the countries. Let the
   person fill in the subscription, with the remote or on their phone through the QR code.
4. **Finish:** suggest switching debugging off again in Developer options, unless they want *Install new versions*.

Rules while doing this:

- Never ask for, type, store or repeat the person's provider address, user name, password or playlist link. They fill
  those in themselves.
- Do not suggest providers, playlists or channels.
- Do not accept prompts on the TV for the person, and do not change TV settings they did not ask for.
- Do not clear the app's data or uninstall it without asking: the subscription and their own order go with it.
- Do not copy the person's TV address, channels or provider into issues, logs or commits.

## Working on the code

Read [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) first. In short:

- Build and check from `android/`: `./gradlew :app:testDebugUnitTest :app:lintRelease :app:detekt :app:assembleRelease`.
  All must pass.
- Texts: change them in `tools/strings.py` (every language has every text) and run `python tools/strings.py`; never
  edit `strings.xml` by hand.
- Everything must work with a remote (arrows, OK, Back). Send one key at a time to a real TV and look at the screen in
  between.
- Never log passwords or full stream addresses. Nothing new may be sent off the TV without discussion; no secrets in
  the code.
- Commits are signed off (`git commit -s`).
