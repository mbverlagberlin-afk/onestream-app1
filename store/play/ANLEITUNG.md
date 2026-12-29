# OneBerlinMusic in die Google Play Console bringen

Alles zum Ausfüllen, Schritt für Schritt. Diese Seite kann auch ein Helfer im Browser abarbeiten.
An der App wird nichts geändert: Alle Funktionen und Zugriffe bleiben. Die Zustimmung zu Googles Verträgen und Erklärungen gibt der Besitzer des Kontos selbst.

| | |
|---|---|
| App-Name | OneBerlinMusic: Musik & Radio |
| Paketname | `de.onemultimedia.onestream` |
| Version | 2.1.0 (Versionscode 20100) |
| Datei | [Klangblick-2.1.0-play.aab](https://raw.githubusercontent.com/mbverlagberlin-afk/eigener-app-store-auf-webseite/app-dateien/Klangblick-2.1.0-play.aab) |
| Sprache | Deutsch – de-DE |
| Art | App, kostenlos |
| Kategorie | Musik & Audio |
| E-Mail | kontakt@oneberlinmedia.de |
| Website | https://oneberlinmedia.de/app-store/ |
| Datenschutzerklärung | https://oneberlinmedia.de/datenschutz/ |

## Store-Eintrag

**Kurze Beschreibung**

```
OneBerlinRadio live, Musik und Hörbücher. Kostenlos, auch ohne Internet.
```

**Vollständige Beschreibung**

```
OneBerlinMusic bringt Musik, Hörbücher und Radio aus Berlin auf dein Handy. Du kannst sofort loshören, ein Konto brauchst du nicht.

ONEBERLINRADIO LIVE
• Mit einem Tipp einschalten
• Sehen, was gerade läuft und was danach kommt
• Sendungen mit ihren Zeiten im Überblick

MUSIK UND HÖRBÜCHER
• Alben und einzelne Titel von OneBerlinRecords
• Hörbücher mit Kapiteln
• Suche nach Titel, Album oder Künstler
• Zufällige Wiedergabe und Wiederholen

HÖREN OHNE INTERNET
• Titel, Alben und Hörbücher herunterladen
• Alles Gespeicherte steht unter „Downloads“

WEITERE RADIOSENDER
• Livestreams von Radiosendern aus Berlin in einer Liste

PRAKTISCH IM ALLTAG
• Wiedergabe läuft weiter, wenn der Bildschirm aus ist
• Steuerung in der Benachrichtigung und auf dem Sperrbildschirm
• Zwei Widgets für Player und Radio
• Weiterhören, wo du aufgehört hast

OHNE HAKEN
• Kostenlos, mit einem Banner auf der Startseite
• Keine Analysedienste und keine Werbenetzwerke
• Anmeldung mit einem Konto von oneberlinmedia.de ist freiwillig

Im laufenden Radioprogramm können Werbespots zu hören sein. Beim Hören über das Mobilfunknetz wird Datenvolumen verbraucht. Namen und Logos anderer Radiosender gehören den jeweiligen Sendern. OneBerlinMusic ist kein Angebot dieser Sender.

Eine App von OneBerlinMedia aus Berlin.
```

**Bilder** (in diesem Ordner)

- App-Symbol: [symbol.png](https://raw.githubusercontent.com/mbverlagberlin-afk/onestream-app1/main/store/play/symbol.png)
- Vorstellungsgrafik: [titelbild.png](https://raw.githubusercontent.com/mbverlagberlin-afk/onestream-app1/main/store/play/titelbild.png)
- Screenshots in dieser Reihenfolge: [1-start](https://raw.githubusercontent.com/mbverlagberlin-afk/onestream-app1/main/store/play/1-start.png), [2-player](https://raw.githubusercontent.com/mbverlagberlin-afk/onestream-app1/main/store/play/2-player.png), [3-radio](https://raw.githubusercontent.com/mbverlagberlin-afk/onestream-app1/main/store/play/3-radio.png), [4-downloads](https://raw.githubusercontent.com/mbverlagberlin-afk/onestream-app1/main/store/play/4-downloads.png), [5-widgets](https://raw.githubusercontent.com/mbverlagberlin-afk/onestream-app1/main/store/play/5-widgets.png)

## App-Inhalte

| Frage | Antwort |
|---|---|
| Werbung | Ja (eigenes Banner auf der Startseite, ohne Werbenetzwerk) |
| App-Zugriff | Alle Funktionen sind ohne besonderen Zugang nutzbar |
| Zielgruppe | „16 bis 17“ und „18 Jahre und älter“ |
| Werbe-ID | Nein |
| Nachrichten-App, Behörden-App | Nein |
| Finanzfunktionen | Keine |
| Gesundheit | Keine Gesundheitsfunktionen |

**Altersfreigabe:** Kategorie „Alle anderen App-Typen“. Gewalt, Sexualität, Drogen, Glücksspiel, Käufe, Austausch zwischen Nutzern: Nein. Bei Fragen nach Musik, Streaming oder Online-Inhalten: **Ja**. Einzelne Titel tragen den Hinweis „Parental Advisory“, deshalb bei derber Sprache wahrheitsgemäß **Ja, gelegentlich**.

**Datensicherheit:**

- Daten erhoben oder weitergegeben: **Ja** (nur bei freiwilliger Anmeldung)
- Verschlüsselt übertragen: **Ja**
- Konto: In der App kann man kein Konto anlegen, aber sich mit einem Konto von oneberlinmedia.de anmelden
- Löschung anfordern: **Ja**, Adresse https://oneberlinmedia.de/datenschutz/ (Abschnitt 13 „Konto löschen“)
- Datentypen: **E-Mail-Adresse** und **Nutzer-IDs**, erhoben, nicht weitergegeben, freiwillig, Zweck Kontoverwaltung

## Erklärung zum Dienst im Vordergrund

„App-Inhalte“ → „Berechtigungen für Dienste im Vordergrund“ → **Medienwiedergabe**, Video: https://github.com/mbverlagberlin-afk/onestream-app1/blob/main/store/play/video-hintergrund.mp4

```
The user starts music, an audiobook or live radio. Playback must continue when the screen is off or another app is open. The service shows a media notification with controls and stops when the user pauses or closes playback.
```

**Radiosender:** Die App enthält Namen und Logos anderer Sender und spielt deren öffentliche Livestreams. Fragt Google nach Rechten, muss der Besitzer der App antworten. In den Bildern für den Store kommen die fremden Logos nicht vor.

## Test und Veröffentlichung

1. „Testen“ → „Geschlossener Test“ → Länder Deutschland, Österreich, Schweiz.
2. Tester: E-Mail-Liste „AppVorkoster OneBerlinMusic“ mit der CSV aus AppVorkoster (WordPress). Rückmeldungen an kontakt@oneberlinmedia.de.
3. Release erstellen, bei der App-Signatur Googles Vorschlag annehmen und die AAB hochladen.
4. Versionshinweise eintragen und zur Überprüfung senden:

```
<de-DE>
Erste Fassung im Play Store. Danke fürs Ausprobieren!
</de-DE>
```

Bei einem privaten Entwicklerkonto, das nach dem 13. November 2023 erstellt wurde, verlangt Google 12 Tester über 14 Tage. Danach lässt sich der Zugriff auf die Produktion beantragen.

## Gut zu wissen

- **Updates:** Die App sucht selbst nach neuen Fassungen. In der Play-Fassung lädt und installiert Google, in der Fassung von der Webseite macht es die App selbst.
- Nur die AAB hochladen, nie die APK von der Webseite.
- Wer die App schon von der Webseite hat, muss sie vor der Play-Fassung entfernen, weil Google anders signiert. Daten in der App gehen dabei verloren, wenn es keine eigene Sicherung gibt.
