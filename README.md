# Tubus

🇩🇪 [Deutsche Version](README.de.md)

A remote control for [Volumio](https://volumio.com) music players – an Android app (WebView) and a web interface.
Web radio, your own music, music from your phone, multiroom, alarm clock, sleep timer and lyrics.

**[▶ Try the demo in your browser](https://lutor-pl.github.io/Tubus/)** – runs without Volumio, with made-up rooms, bands and stations.

<img src="web/bilder/player.png" width="200" alt="Player"> <img src="web/bilder/quelle.png" width="200" alt="Sources as tiles"> <img src="web/bilder/radio.png" width="200" alt="Web radio"> <img src="web/bilder/zimmer.png" width="200" alt="Rooms with volume sliders">

## Why Tubus?

A friend has small Raspberry Pis with Volumio connected to the sound systems in several rooms. He wasn't happy with the stock interface – setting up a web radio station in particular was far too complicated. A dedicated app is simply much easier to use for controlling Volumio than Volumio's own web interface. So Tubus was born: simple, with clearly visible buttons. *Tubus* is Latin for "tube" – a nod to old valve radios – and the app icon is a glowing vacuum tube.

## Features

- **Web radio made easy** – discover stations as tiles: top lists, genres, countries, languages, regions and sound quality, freely combined (e.g. rock from Germany at 256 kbit/s or more). Tap to play, hold to keep as a favorite
- **Everything as tiles** – sources, music, playlists, queue and rooms in simple, dark tiles; a slim source strip at the top, swipe right to go back one level
- **Your own music** – browse the library by folders, artists, albums and playlists, with a queue
- **Music from your phone** – browse albums, artists and folders on the phone and play them on the Volumio players, with progress bar and seeking (MP3, FLAC, WAV)
- **Several rooms** – every Pi is a room; move the music to another room with one tap or play it everywhere at once, with a large volume slider per room
- **Favorites** – hold a tile to keep a station, song, album, artist or folder; shared by all rooms
- **Volume keys** – the phone's buttons with the familiar Android volume bar, in steps of 2, 5 or 10
- **Alarm clock and sleep timer** – one alarm per room with your favorite station, optional slow fade-in, snooze
- **Lyrics** – synced lyrics from LRCLIB on the cover, optionally translated on the phone
- **Notification and widget** – control playback from the notification and the home screen widget
- **Device management** – add Pis automatically or by hand, rescan music, restart or shut down
- Works on phones, narrow phones and foldables (wide layout when unfolded); always dark

## What's new in 0.17

- Lock screen player removed – it never worked reliably

## Repository layout

- `app/` – Android app (`de.lutor.tubus`)
- `web/tubus.html` – the interface that also lives inside the app
- `web/demo.html` – demo with made-up rooms, bands and stations (runs without Volumio)

## Download

The ready-made APK is available under [Releases](../../releases).

Tubus is a private project and not an official Volumio product.
