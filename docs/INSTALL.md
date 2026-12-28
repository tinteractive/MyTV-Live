# Installing MyTV Live

MyTV Live runs on **Android TV and Google TV** with Android 8.0 or newer: TVs, boxes and sticks. You need an IPTV
subscription of your own (Xtream Codes or an M3U link); the app has no channels.

- [On the TV only](#on-the-tv-only-recommended) (recommended)
- [With a computer](#with-a-computer)
- [Updates](#updates) · [Removing MyTV Live](#removing-mytv-live) · [If something goes wrong](#if-something-goes-wrong)

## On the TV only (recommended)

You need only the TV and its remote.

1. Open the **Google Play Store** on the TV, search for **Downloader** (by AFTVnews) and install it. Or install it from
   [its page on the Play Store website](https://play.google.com/store/apps/details?id=com.esaba.downloader), where you
   can choose your TV.
2. Open **Downloader**, choose the address field and type the code **8866212**, then **Go**.
3. The TV asks whether Downloader may install apps: choose **Settings**, switch **Downloader** on, and press **Back**.
4. Choose **Install**, then **Open**.

MyTV Live's welcome screen takes it from there: the language, your subscription and the countries you want to see.
The subscription is easiest from your phone: scan the QR code on the TV and fill it in there.

![The welcome screen](screenshots/welcome.png)

## With a computer

Handy when you set up a TV for someone else.

**First, on the TV:**

1. Settings → Device preferences (or System) → About → press OK on **Build** seven times.
2. Settings → Device preferences → **Developer options** → switch on **USB debugging** (and **Network debugging** where
   it exists).
3. Read the TV's address from Settings → Network & Internet → your network (for example 192.168.1.23).

**Then, on a computer on the same network,** with Google's
[platform tools](https://developer.android.com/tools/releases/platform-tools) and
[MyTV-Live.apk](https://github.com/tinteractive/MyTV-Live/releases/latest/download/MyTV-Live.apk):

```
adb connect <tv-address>:5555
adb install -r MyTV-Live.apk
```

The TV asks **"Allow USB debugging?"**: choose **OK**. Afterwards you can switch debugging off again.

## Updates

Settings → System → **Updates** checks for a new version, or switch on **Check every week**. MyTV Live shows what is
new, in your language, and installs it when you choose **Install**; Android asks you to confirm. Downloader works too:
the code always gives the newest version.

On a TV with network debugging on, Settings → System also shows **Install new versions**. Switch it on, choose
**Always allow** when the TV asks once, and from then on Install is the only press: MyTV Live installs the update
through the TV's own debugging connection and opens again by itself.

## Moving to another TV

Settings → Channels → **Organise channels** shows a QR code. On that page on your phone, **Back up and restore** saves
your order, groups, favourites, countries and settings as a file; put it back the same way on the other TV. Fill in the
subscription there again: it is not in the file, and neither are your PIN and locks.

## Removing MyTV Live

Settings → Apps → **MyTV Live** → **Uninstall**. Your subscription details and everything else the app kept go with it.

## If something goes wrong

- **"App not installed":** the TV is usually short of space. Remove apps you don't use. Downloader keeps every file it
  downloaded: in Downloader, open **Files** and delete old MyTV-Live files, then type the code again.
- **"App blocked to protect your device":** choose **More details → Install anyway**.
- **"Could not load the channels":** check the server address, the user name and the password with your provider, and
  that the TV has internet. Many providers allow only one or two devices at a time.
- **A channel does not play:** try another channel. If others play, the channel is down at your provider.
- **Forgotten your PIN:** remove your last subscription (Settings → Subscription) or the app's data: the PIN and the
  locks go too. Fill in your subscription again after that.
- **No TV guide:** not every provider sends one. Settings → Subscription → *Refresh channels and guide* tries again.

Still stuck? [Ask in an issue](https://github.com/tinteractive/MyTV-Live/issues/new/choose), without your provider's
address, user name or password. Does MyTV Live work on your TV, box or stick?
[Tell us](https://github.com/tinteractive/MyTV-Live/issues/new?template=device_report.yml) (two minutes, also when
everything simply works).
