# OneBerlinMusic

Android-App von OneBerlinMedia: OneBerlinRadio live, Musik und Hörbücher von OneBerlinRecords und Berliner Radiosender.
Bis Version 1.7.2 hieß die App OneStream, bis 2.3.0 Klangblick.

## Aufbau
- `Playback.kt`: ein Abspieler (Media3 ExoPlayer) für Titel, Live-Radio und andere Sender, `PlayerService.kt` hält ihn im Hintergrund am Leben
- `Model.kt`: Katalog von `/wp-json/onestream/v1/catalog`, Anmeldung über das Plugin in `plugin/`
- `Downloads.kt`: Titel zum Hören ohne Internet, `Widgets.kt`: Player- und Radio-Widget
- `Radio.kt`: laufendes Programm, Senderliste, Sendungen
- Paketname `de.onemultimedia.onestream` und `release.keystore` müssen bleiben, sonst bekommen installierte Apps keine Updates mehr.

- `marke/`: Logo-Vorlage. `python3 marke/bauen.py` erzeugt daraus alle Symbole.
- Jede Version enthält die APK auch unter den alten Namen `Klangblick.apk` und `OneStream.apk`. Installierte Apps suchen ihr Update unter diesen Namen.

## Neue Version veröffentlichen
`VERSION` und `CHANGELOG.md` anpassen und auf `main` bringen. GitHub baut, testet auf Android 10, 14 und 16 und veröffentlicht nur bei bestandenem Test.

## Google Play
`gradle :app:bundleRelease -Pplay` baut die Fassung für den Play Store. Sie kann dasselbe wie die Fassung von der Webseite, nur Updates lädt und installiert dort Google (`app/src/play`).
Zum Hochladen gehört der Schlüssel aus `play-key.properties`, der nie ins Repository kommt. Texte, Bilder und Antworten für die Play Console: [`store/play/ANLEITUNG.md`](store/play/ANLEITUNG.md).

## Fremde Bestandteile
- AndroidX Media3 und Material Icons von Google, Apache-Lizenz 2.0
- Logos der Radiosender: Marken der jeweiligen Sender, nur zur Wiedererkennung
