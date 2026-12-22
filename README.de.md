# Tubus

🇬🇧 [English version](README.md)

Fernbedienung für [Volumio](https://volumio.com)-Musikplayer – Android-App (WebView) und Weboberfläche.
Webradio, eigene Musik, Musik vom Handy, Multiroom, Wecker, Schlummer-Timer und Songtexte.

**[▶ Demo im Browser ausprobieren](https://lutor-pl.github.io/Tubus/)** – läuft ohne Volumio, mit ausgedachten Zimmern, Bands und Sendern.

<img src="web/bilder/player.png" width="200" alt="Player"> <img src="web/bilder/quelle.png" width="200" alt="Quellen als Kacheln"> <img src="web/bilder/radio.png" width="200" alt="Webradio"> <img src="web/bilder/zimmer.png" width="200" alt="Zimmer mit Lautstärkereglern">

## Warum Tubus?

Ein Kumpel hat an den Soundanlagen in mehreren Zimmern kleine Raspberry Pis mit Volumio hängen. Mit der Bedienung war er unzufrieden – vor allem einen Radiosender einzustellen war ihm viel zu kompliziert. Über eine eigene App lässt sich Volumio einfach viel leichter bedienen als über die Weboberfläche von Volumio selbst. So ist Tubus entstanden: schlicht und mit gut erkennbaren Tasten. *Tubus* ist lateinisch für „Röhre“ – passend zu alten Röhrenradios –, und das App-Symbol ist eine glühende Röhre.

## Funktionen

- **Webradio leicht gemacht** – Sender als Kacheln entdecken: Toplisten, Genres, Länder, Sprachen, Regionen und Klangqualität, frei kombinierbar (etwa Rock aus Deutschland ab 256 kbit/s). Antippen spielt, Halten merkt als Favorit
- **Alles in Kacheln** – Quellen, Musik, Playlists, Wiedergabeliste und Zimmer in schlichten, dunklen Kacheln; oben eine schmale Quellen-Leiste, nach rechts wischen geht eine Ebene zurück
- **Eigene Musik** – Bibliothek nach Ordnern, Künstlern, Alben und Playlists durchsuchen, mit Wiedergabeliste
- **Musik vom Handy** – Alben, Künstler und Ordner auf dem Handy durchstöbern und über die Volumio-Player abspielen, mit Fortschrittsbalken und Spulen (MP3, FLAC, WAV)
- **Mehrere Zimmer** – jeder Pi ist ein Zimmer; die Musik mit einem Tipp in ein anderes Zimmer mitnehmen oder überall gleichzeitig spielen, mit großem Lautstärkeregler pro Zimmer
- **Favoriten** – Kachel halten merkt Sender, Lied, Album, Künstler oder Ordner; gelten für alle Zimmer gemeinsam
- **Lautstärketasten** – die Tasten am Handy mit dem gewohnten Android-Balken, in Schritten von 2, 5 oder 10
- **Wecker und Schlummer-Timer** – ein Wecker pro Zimmer mit Lieblingssender, auf Wunsch langsam lauter werdend, mit Schlummern
- **Songtexte** – mitlaufende Songtexte von LRCLIB auf dem Cover, auf Wunsch auf dem Handy übersetzt
- **Benachrichtigung und Widget** – Steuerung über die Benachrichtigung und das Widget auf dem Startbildschirm
- **Geräte verwalten** – Pis automatisch finden oder von Hand eintragen, Musik neu einlesen, neu starten oder ausschalten
- Für Handys, schmale Handys und Foldables (breite Ansicht, wenn aufgeklappt); immer dunkel

## Neu in 0.17

- Sperrbildschirm-Player entfernt – er hat nie zuverlässig funktioniert

## Aufbau

- `app/` – Android-App (`de.lutor.tubus`)
- `web/tubus.html` – die Oberfläche, die auch in der App steckt
- `web/demo.html` – Demo mit ausgedachten Zimmern, Bands und Sendern (läuft ohne Volumio)

## Download

Die fertige APK liegt unter [Releases](../../releases).

Tubus ist ein privates Projekt und kein offizielles Produkt von Volumio.
