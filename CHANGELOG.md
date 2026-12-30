# Changelog

All notable changes to MyTV Live are listed here, newest first. Versions are `<year>.<month>.<build>`: the month in
two digits, the build counted from 0 in every month (2027.01.0, 2027.01.1, …, then 2027.02.0).
The notes the app itself shows (in every app language) are in [tools/releases.json](tools/releases.json).

## Unreleased

- **Appearance:** four themes (Dark, Black, Blue and High contrast) and three text sizes, in Settings → Appearance. They
  go along in a backup.
- **Channel list:** holding Up or Down, or pressing quickly, now goes through the groups without the list falling behind
  or the group in focus running out of view; the channels of a group follow as soon as the keys rest. Going through the
  channels takes less work too.

## 2026.12.6

- **Watch later:** hold OK on a programme in the TV guide or in a channel's programmes to keep it, also one that is
  still to come. The group *Watch later* at the top of the channel list shows them, with until when the archive has
  them. What you watched to the end, or what the archive no longer has, goes away by itself. For channels with catch-up.
- **Watch on where you were:** a programme from the archive goes on where you left it, also from the Continue watching
  card on your home screen. For a few seconds OK plays it from the start. A programme you nearly finished begins at its
  start again.
- **Channels that stutter:** when your provider has a channel several times and the one playing stops three times within
  three minutes, MyTV Live goes to the next version by itself. When that one plays well, the one that stuttered is tried
  last for a day, and for a week when it happens again. The quality in the information card is of the version playing.

## 2026.12.5

- **New logo:** a play triangle that broadcasts, with two red waves for the live stream. On the TV's home screen, in
  the app and here.
- **More subscriptions:** keep as many as you like in Settings → Subscription and choose which one to watch with; one is
  in use at a time. Each keeps its own countries, order and TV guide; favourites, reminders and locks are for all.
- **Follow a programme:** a reminder for every episode. OK on a coming programme asks *This time* or *Every episode*;
  for what is on now it is in Options (▶). Repeats are left out when the guide numbers the episodes.
- **On now by genre:** groups such as *On now: films* and *On now: sport* in the channel list and the TV guide, when
  your guide gives genres.
- **PIN:** lock a channel or a whole group (hold OK on it in the channel list). Locked channels are passed over while
  zapping, show no programmes, and play after the PIN.
- **Are you still watching?** After four hours without a key the app asks, and closes when nobody answers.
- **Back up and restore:** on the phone page of *Organise channels*, save your order, groups, favourites, countries and
  settings as a file on your phone, and put it back on a new TV or after installing again. Your subscription is not in it.
- **Sleep timer:** in Options (▶): MyTV Live closes by itself after 30, 60 or 90 minutes, or when the programme ends. A
  minute before, OK watches 30 minutes longer and Back stops the timer.
- **Closing the app:** press Back twice quickly while watching, or choose *Close MyTV Live* in Settings → System. The app
  asks first, and says so when a reminder is still set. "Back to live TV?" is asked in the same compact card.
- **Updates:** a new version is shown in a card over Settings, like the other screens that follow from a setting. The
  notes say when there are more below, ▲ ▼ scroll through them, and the labels sit closer to their text.
- **Picture that stands still:** when the TV's video decoder hangs while the sound goes on, the app notices and connects
  again by itself.
- **TV guide after switching a country on:** its channels had no programmes until the next daily refresh; the guide is
  now fetched right away.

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
