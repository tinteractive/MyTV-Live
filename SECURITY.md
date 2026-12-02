# Security policy

## Supported versions

Only the newest release of MyTV Live gets security fixes. Update through Settings → System → Updates, or install the
newest APK from the [Releases page](https://github.com/tinteractive/MyTV-Live/releases/latest).

## Reporting a vulnerability

Please report security problems **privately**, not in a public issue:

- Use GitHub's private report form: <https://github.com/tinteractive/MyTV-Live/security/advisories/new>

Include, as far as you can:

- the MyTV Live version (Settings → About MyTV Live);
- the TV or box and its Android version;
- what an attacker needs (same Wi-Fi network, another app on the TV, a hostile provider, physical access) and what
  they gain;
- steps to reproduce, or a proof of concept, without real provider addresses or logins.

You can expect a first reply within a week. MyTV Live is maintained by one person in spare time; a fix for a confirmed
problem is released as soon as it is ready, and the report is credited in the release notes unless you prefer otherwise.
Please give a reasonable time for a fix before publishing details.

## What MyTV Live exposes

This helps to judge whether something is a vulnerability.

- **The provider's data** (channel list, TV guide, logos, streams) is treated as untrusted: sizes are bounded, and
  nothing in it can start anything but playing a stream. Most providers serve plain http, so the app allows it; someone
  on the network path can then see or change what the provider sends, as with any player.
- **The subscription:** the password and the M3U link are encrypted with an Android Keystore key and are never logged.
- **Phone page** (filling in the subscription, organising channels): a small web server on the home network, running
  only while its screen is open on the TV. It is protected by a code shown on the TV and closes after five wrong codes.
- **Updates:** MyTV Live downloads `update.json` and the APK from this repository's releases over HTTPS, checks the
  size, the SHA-256, the package name, the version and the signing key, and hands the file to Android's installer,
  which asks the viewer to confirm.
- **The TV's own adb:** used only to install such a checked update, only when the viewer switched on *Install new
  versions* and allowed MyTV Live on the TV, and only while network debugging is on.
- **Continue watching card:** a read-only content provider that serves nothing but the card's picture.

Out of scope: problems that need a rooted TV, an attacker who already has adb access to the TV, changes to the TV's
system software, and what a provider does with the logins of its own customers.
