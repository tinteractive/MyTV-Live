# Architecture

MyTV Live is one Android app without a server: everything runs on the TV. It talks to the viewer's own IPTV provider
and, for updates, to GitHub. See [PRIVACY.md](PRIVACY.md).

```
android/app/src/main/kotlin/com/tinteractive/mytvlive/
  MainActivity      the one activity: the wizard or the watch screen, the player's lifetime, Continue watching
  AppState          the wizard and the subscriptions (one in use): steps, the form, loading, countries, the daily refresh
  WatchState        everything while watching: the channel, the lists, the guide, options, settings, search
  OrganiseState     the organise screen: moving channels, switching them off, own groups
  GuideMath         the guide grid's time arithmetic (pure, unit tested)
  ChannelLock       the PIN: which channels are locked, asking for it, too many tries
  WatchLater        the programmes kept to watch later, as the screens see them
  SleepTimer, StillWatching, DoublePress    when the app closes, or asks to (pure, unit tested)
  player/           TvPlayer (Media3 ExoPlayer: HLS and MPEG-TS, reconnecting), SubtitlePicture (DVB subtitles),
                    PictureWatch and VersionWatch (a picture that hangs, a version that stutters; pure, unit tested)
  ui/               Compose screens: Setup, Watch, Guide, Schedule, Search, Options, Settings, Organise, PinPad, Look (themes, text size), Glass, Icons
  data/             everything that talks to the provider, the disk or Android (see below)
```

The screens are Compose foundation only (no Material, no TV library). Each screen has one focus owner and keeps its
state in the state classes above, so the remote always acts on exactly one thing and state survives a redraw.

## Data (`data/`)

| File | What | Talks to |
|---|---|---|
| `Xtream`, `M3u`, `Loader` | Reading a subscription: channels, groups, guide address, catch-up | The provider (http or https), streamed so large lists stay small in memory |
| `Guide`, `GuideLoader` | The TV guide (XMLTV), only for the channels shown, one fetch at a time | The provider |
| `Lineup`, `Regions`, `Arrangement` | Channels merged per quality, countries found in the list, the viewer's order and groups | |
| `Reminders`, `Follows`, `Genres` | Reminders, the programmes followed (which broadcast is an episode of it), the genre groups | |
| `Backup` | The arrangement as one file, for the phone page | |
| `Demo` | Made-up channels with a guide, to try the app | |
| `Troubles` | Which versions of channels stuttered, and for how long they are tried last | |
| `Places` | How far the viewer got in programmes from the archive | |
| `Later` | The programmes kept to watch later: until they were watched or the archive lost them | |
| `CatchUpUrl` | The address of a programme from the past, per provider type | |
| `Store`, `ChannelCodec`, `Prefs`, `Secrets` | What is kept on the TV; passwords and links encrypted with an Android Keystore key | Private storage |
| `Logos` | Channel logos, cached on disk | The addresses in the provider's list |
| `PhoneLink`, `PhonePage`, `OrganisePage` | The phone page: subscription form, organising, back up and restore | A small HTTP server on the home network, with a code, only while its screen is open |
| `WatchNextCard` | The last channel in the TV's Continue watching row | Android's TV listings |
| `Updates`, `UpdateRules`, `TvAdb` | The updater: checking, verifying, installing (Android's installer, or the TV's own adb) | GitHub releases (https) |
| `Http`, `JsonObjects` | Shared helpers: bounded reads, streaming JSON | |

## Updates

`update.json` in the newest GitHub release names the version, the APK, its size and SHA-256, and what is new. The APK
is downloaded only after the viewer chooses Install, every hop over https to GitHub's own hosts, and is installed only
when size and SHA-256 match, it is this package with a higher version, and it is signed with the same key.
