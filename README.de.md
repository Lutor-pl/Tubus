# Tubus

🇬🇧 [English version](README.md)

Fernbedienung für [Volumio](https://volumio.com)-Musikplayer – Android-App (WebView) und Weboberfläche.
Radio, eigene Musik, Multiroom, Wecker, Schlummer-Timer und Songtexte.

**[▶ Demo im Browser ausprobieren](https://lutor-pl.github.io/Tubus/)** – läuft ohne Volumio, mit ausgedachten Zimmern, Bands und Sendern.

<img src="web/bilder/player.png" width="300" alt="Tubus auf dem Handy"> <img src="web/bilder/fold.png" width="520" alt="Tubus auf dem aufgeklappten Fold">

## Warum Tubus?

Ein Kumpel hat an den Soundanlagen in mehreren Zimmern kleine Raspberry Pis mit Volumio hängen. Mit der Bedienung war er unzufrieden – vor allem einen Radiosender einzustellen war ihm viel zu kompliziert. Über eine eigene App lässt sich Volumio einfach viel leichter bedienen als über die Weboberfläche von Volumio selbst. So ist Tubus entstanden: schlicht und mit gut erkennbaren Tasten. *Tubus* ist lateinisch für „Röhre“ – passend zu alten Röhrenradios –, und das App-Symbol ist eine glühende Röhre.

## Funktionen

- **Webradio leicht gemacht** – Sender weltweit suchen (radio-browser.info), antippen, mit dem Stern als Favorit merken
- **Eigene Musik** – Bibliothek nach Ordnern, Künstlern, Alben und Playlists durchsuchen, mit Wiedergabeliste
- **Mehrere Zimmer** – jeder Pi ist ein Zimmer; die Musik mit einem Tipp in ein anderes Zimmer mitnehmen oder überall gleichzeitig spielen (Multiroom mit Lautstärke je Zimmer)
- **Favoriten gelten für alle Zimmer gemeinsam**
- **Wecker und Schlummer-Timer** – ein Wecker pro Zimmer mit Lieblingssender, auf Wunsch langsam lauter werdend, mit Schlummern
- **Songtexte** – mitlaufende Songtexte von LRCLIB auf dem Cover, auf Wunsch auf dem Handy übersetzt
- **Sperrbildschirm und Widget** – Steuerung über die Benachrichtigung, das Widget auf dem Startbildschirm und den Sperrbildschirm
- **Geräte verwalten** – Pis automatisch finden oder von Hand eintragen, Musik neu einlesen, neu starten oder ausschalten
- Für Handys und Foldables (breite Ansicht, wenn aufgeklappt)

## Aufbau

- `app/` – Android-App (`de.lutor.tubus`)
- `web/tubus.html` – die Oberfläche, die auch in der App steckt
- `web/demo.html` – Demo mit ausgedachten Zimmern, Bands und Sendern (läuft ohne Volumio)

## Download

Die fertige APK liegt unter [Releases](../../releases).

Tubus ist ein privates Projekt und kein offizielles Produkt von Volumio.
