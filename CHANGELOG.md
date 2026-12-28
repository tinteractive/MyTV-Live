# Changelog

All notable changes to MyTV Live are listed here, newest first. Versions are `<year>.<month>.<build>`: the month in
two digits, the build counted from 0 in every month (2027.01.0, 2027.01.1, …, then 2027.02.0).
The notes the app itself shows (in every app language) are in [tools/releases.json](tools/releases.json).

## Unreleased

- **Picture that stands still:** when the TV's video decoder hangs while the sound goes on, the app notices and connects
  again by itself.
- **New logo:** a play triangle that broadcasts, with two red waves for the live stream. On the TV's home screen, in
  the app and here.
- **Sleep timer:** in Options (▶): MyTV Live closes by itself after 30, 60 or 90 minutes, or when the programme ends. A
  minute before, OK watches 30 minutes longer and Back stops the timer.
- **Closing the app:** press Back twice quickly while watching, or choose *Close MyTV Live* in Settings → System. The app
  asks first, and says so when a reminder is still set. "Back to live TV?" is asked in the same compact card.
- **Back up and restore:** on the phone page of *Organise channels*, save your order, groups, favourites, countries and
  settings as a file on your phone, and put it back on a new TV or after installing again. Your subscription is not in it.

## 2026.12.4

- **Reminders:** OK on a programme that has not begun (TV guide, a channel's programmes) sets a reminder. Two minutes
  before it begins the app says so, and OK goes to that channel. Reminders work while the app is open.
- **Watching back:** a short press of ◀ ▶ now skips 10 seconds; hold the key, or use the remote's rewind and forward
  keys, for a minute a time. The bar shows where you are going while you skip. (Channels whose archive cannot seek
  keep skipping a minute.)
- **Pause and rewind live TV:** on a channel with catch-up, the remote's pause and rewind keys take the programme
  that is on into the archive, a moment behind live. Forward past "now" returns to live TV.
- **Channel list:** holding ▲ or ▼ in a long list scrolls evenly and no longer stops half-way.
- **Genre:** shown with the programme (information card, TV guide) when the guide gives one.
- **A channel that does not play:** the message now says whether the TV has no internet or the channel itself is the
  problem, and what you can do.
- **Channel list:** opens on your favourites at start-up when you have any.
- **Organise channels:** a card over Settings (or the picture) instead of a screen of its own.
- **Demo:** try the app without a subscription: made-up channels with a guide and catch-up, playing an open film.
- **Languages:** Spanish, Italian and Portuguese.

## 2026.12.3

- **Continue watching:** the card on your home screen now opens what it shows. On a channel with catch-up it names
  the programme you were watching and plays it from the start; on other channels it names the channel and opens it
  live, so a programme that ended long ago is no longer shown.
- **Updates:** what is new is shown per version, with its date and a label for every note (New, Improved, Fixed,
  Security), also for the versions you skipped. A check that finds a new version shows it right away.

## 2026.12.2

- **Updates:** after you allow MyTV Live to install apps, the update goes on by itself; you no longer have to choose
  Install a second time.
- Screenshots in the README and the docs, made with demo content.
- Built with Android Gradle plugin 9.5.3 and Gradle 9.9.3.

## 2026.12.1

The first public version.

- Your own subscription: Xtream Codes or an M3U link, typed on the TV or on your phone with a QR code.
- Starts on the last channel; zapping with ▲ ▼ or a channel number; reconnects by itself when a stream stops.
- Channel list with groups, favourites, recently watched and search, with what is on now and next.
- TV guide from seven days back to three days ahead; catch-up and "from the start" where the provider offers it.
- Sound, subtitles and picture size per channel; sharper picture subtitles.
- Countries, your own order and your own groups, also from your phone.
- The last channel in Continue watching on the home screen.
- Updates from GitHub, with what is new; one press on TVs with network debugging on.
- English, Dutch, German and French.
