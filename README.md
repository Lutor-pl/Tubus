# Tubus

🇩🇪 [Deutsche Version](README.de.md)

A remote control for [Volumio](https://volumio.com) music players – an Android app (WebView) and a web interface.
Radio, your own music, multiroom, alarm clock, sleep timer and lyrics.

**[▶ Try the demo in your browser](https://lutor-pl.github.io/Tubus/)** – runs without Volumio, with made-up rooms, bands and stations.

<img src="web/bilder/player.png" width="300" alt="Tubus on a phone"> <img src="web/bilder/fold.png" width="520" alt="Tubus on an unfolded Fold">

## Why Tubus?

A friend has small Raspberry Pis with Volumio connected to the sound systems in several rooms. He wasn't happy with the stock interface – setting up a web radio station in particular was far too complicated. A dedicated app is simply much easier to use for controlling Volumio than Volumio's own web interface. So Tubus was born: simple, with clearly visible buttons. *Tubus* is Latin for "tube" – a nod to old valve radios – and the app icon is a glowing vacuum tube.

## Features

- **Web radio made easy** – search stations worldwide (radio-browser.info), tap to play, star to keep as a favorite
- **Your own music** – browse the library by folders, artists, albums and playlists, with a queue
- **Several rooms** – every Pi is a room; move the music to another room with one tap or play it everywhere at once (multiroom with volume per room)
- **Favorites shared by all rooms**
- **Alarm clock and sleep timer** – one alarm per room with your favorite station, optional slow fade-in, snooze
- **Lyrics** – synced lyrics from LRCLIB on the cover, optionally translated on the phone
- **Lock screen and widget** – control playback from the notification, the home screen widget and the lock screen
- **Device management** – add Pis automatically or by hand, rescan music, restart or shut down
- Works on phones and foldables (wide layout when unfolded)

## Repository layout

- `app/` – Android app (`de.lutor.tubus`)
- `web/tubus.html` – the interface that also lives inside the app
- `web/demo.html` – demo with made-up rooms, bands and stations (runs without Volumio)

## Download

The ready-made APK is available under [Releases](../../releases).

Tubus is a private project and not an official Volumio product.
