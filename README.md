# RetroBox

Retro cable TV for your TorBox. Themed channels (90s Sitcoms, Saturday Morning, Rewatchables, Midnight Horror and about 35 more) with a real guide. Turn it on and it's already playing: you join each show where it "is" right now, like real TV.

RetroBox is the Android TV app. The channels, guide and TorBox work live in **[PlayBox](https://github.com/skaterdav21/PlayBox)** (v0.3.0 or newer) on your Home Assistant NUC.

**Download:** [RetroBox.apk](https://github.com/skaterdav21/RetroBox/releases/latest/download/RetroBox.apk) (always the newest build). The app checks this repo and offers updates in Settings.

## Remote

| Button | Does |
| --- | --- |
| Up / Down, CH+ / CH- | Change channel |
| Numbers | Go straight to a channel |
| Left, Guide | Open the guide (OK on something airing tunes to it) |
| OK, Right, Info | What's on now and next |
| Menu | Settings: updates, kids channels only, corner logo, re-pair |
| Back twice | Turn off |

## Setup

1. Update PlayBox to v0.3.0, open its admin page, go to **Channels** and press **Build guide now**.
2. Install RetroBox on the TV.
3. On first launch the TV shows a QR code. Scan it with your phone (same Wi-Fi), paste your RetroBox link from your PlayBox page, tap **Send to TV**.

## Nuvio Prime and other IPTV apps

Every PlayBox user page also has an M3U playlist and XMLTV guide for the same channels, so they show up in Nuvio Prime's Live TV guide or any IPTV app.
