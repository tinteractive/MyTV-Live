# Privacy and permissions

MyTV Live has no account, no tracking, no ads and no analytics. This page lists everything that leaves the TV, and
every permission with what it is used for. The source code is here to check every line.

## What leaves the TV

- **Your provider:** MyTV Live logs in at the server you filled in and fetches the channel list, the TV guide and the
  streams you watch from it. Channel logos are downloaded from the addresses in your provider's list. Most providers
  use plain http for this; MyTV Live uses https wherever your provider's address does.
- **Updates:** only when you check (or weekly, if you switch that on), from GitHub: one small file that says which
  version is newest, and the new version itself when you choose Install.
- **The demo** (only if you choose it): no provider is involved; playing a demo channel fetches one open-licence test
  film from test-streams.mux.dev.

That is all. MyTV Live does not know what you watch and sends it to nobody; only your provider sees which streams
the TV asks for.

## What stays on the TV

- **Your subscription:** the server, user name, password and M3U link. The password and the link are encrypted with a
  key in the Android Keystore that cannot leave the TV. They are never written to the log.
- **Your PIN** for locked channels, encrypted in the same way.
- The channel list, the TV guide, your favourites, your order and groups, the programmes you follow or
  keep to watch later, how far you were in programmes you watched back, which versions of a channel stuttered (as codes,
  without names or addresses), and your settings.
- **The phone page** (filling in the subscription, organising channels): a small web server on your home network that
  runs only while its screen is open on the TV. It asks for the code shown on the TV and closes after five wrong codes.
- **A backup on your phone:** only when you ask for it on that page. The file holds the names of your channels in your
  order, your groups, favourites, countries and settings; never the server, user name, password or stream addresses.
- **Continue watching:** the name and logo of the last channel and what was on go into the TV's own "Watch Next" row,
  where your home screen reads them. Locked channels are left out.

## Permissions

| Permission | What MyTV Live does with it |
|---|---|
| **Internet** and network state | Your provider and, for updates, GitHub. |
| **TV listings** (write) | Puts the last channel in the TV's "Continue watching" row. It reads nothing from the TV's listings. |
| **Install unknown apps** (optional) | Installing an update you chose: only a checked release of MyTV Live itself, and Android asks you to confirm. |
| **Network debugging** (optional) | Only when you switch on *Install new versions*: an update you chose is installed through the TV's own debugging connection, without Android's question. The TV asks you once to allow MyTV Live; its key stays in the Android Keystore. The setting is hidden while network debugging is off. |

Security problems: please report them privately, see [SECURITY.md](../SECURITY.md).
