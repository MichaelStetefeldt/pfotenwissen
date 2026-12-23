# 🐾 Pfotenwissen

Lern-App für **Hundeerziehung** auf Android: Multiple-Choice-Fragen mit Erklärungen, ein Fehlertraining nach dem
Karteikasten-Prinzip und kurze, freiwillige Lernspiele. Funktioniert komplett **offline**, ohne Konto, ohne Werbung,
ohne Tracking. Neue Fragenpakete lassen sich aus dem Internet nachladen – geprüft per Prüfsumme.

<p>
  <img src="app/screenshots/01_lernen.png" width="200" alt="Startseite mit Wochenziel">
  <img src="app/screenshots/03_erklaerung.png" width="200" alt="Frage mit Erklärung">
  <img src="app/screenshots/13_kloetzchen.png" width="200" alt="Minispiel Klötzchen-Regen">
  <img src="app/screenshots/16_fortschritt.png" width="200" alt="Fortschritt">
</p>

## Installieren

1. Unter [**Releases**](https://github.com/MichaelStetefeldt/pfotenwissen/releases) die neueste Datei
   `pfotenwissen-x.y.z.apk` auf das Handy laden.
2. Datei öffnen. Android fragt einmalig, ob der Browser bzw. Dateimanager Apps installieren darf – erlauben.
3. Updates: neue APK einfach darüber installieren. Der Lernfortschritt bleibt erhalten.

Voraussetzung: Android 8.0 oder neuer.

## Was die App kann

- **Lernrunden** mit 5 Fragen (einstellbar: 5/10/15/20). Nach jeder Antwort: Erklärung, „Gut zu wissen“ und ggf. Quelle.
- **Fehlertraining** (Karteikasten): Falsch beantwortete Fragen kommen noch am selben Tag wieder, richtige wandern ein
  Fach weiter und kommen in wachsenden Abständen (2, 4, 8, 16 Tage). Wer eine Frage vor ihrem Termin noch einmal
  richtig beantwortet, übt zusätzlich – die Frage rückt dadurch aber nicht vor, sonst ginge der Abstand verloren.
- **Fokus**: Kapitel, Themen (z. B. „Rückruf“, „Leine“) und Schwierigkeit frei kombinieren.
- **Wochenziel** statt Tages-Serie, z. B. 4 von 7 Tagen. Ein Tag zählt ab 5 Fragen oder einem Spiel.
- **8 Minispiele** (je etwa eine Minute), auf Wunsch als Pause nach einer Lernrunde angeboten.
- **Wissen**: Hintergrund-Artikel zum Nachlesen, nach Kapiteln. Jeder mit „Das Wichtigste in Kürze“, Praxistipp und
  aufklappbarem „Mehr Tiefe“ (Studienlage, Hintergründe), Quellen und Gelesen-Häkchen; auf Wunsch vorgelesen.
  Unter passenden Erklärungen führt „Mehr dazu“ direkt zum Artikel.
- **Kommentare**: zu jeder Frage (auch zu einer bestimmten Antwort), zu jedem Artikel und zur App. Sie bleiben auf dem
  Handy (und in der Android-Sicherung, falls eingeschaltet), lassen sich ändern und löschen und werden nur auf Knopfdruck
  übertragen – als vorausgefülltes GitHub-Issue oder über „Teilen“ (zum Beispiel per E-Mail). Mit dabei sind dann die
  Frage bzw. der Artikeltitel, die gewählte Antwort und die Version von App und betroffenen Paketen.
- **Bibliothek**: installierte Pakete, Updates, eigene Quellen, Import einer Paketdatei.

## Warum so? Die Gestaltungsentscheidungen

| Entscheidung | Warum |
|---|---|
| Kurze Runden, sofortiges Feedback | Aufmerksamkeit ist eine knappe Ressource – besonders mit ADHS. Kleine, abgeschlossene Einheiten sind leichter anzufangen und zu beenden. |
| Abrufen statt Lesen | Sich aktiv zu erinnern (*Retrieval Practice*) festigt Wissen nachweislich besser als erneutes Lesen. Darum Quiz statt Lehrtext, mit Erklärung danach. |
| Karteikasten mit wachsenden Abständen | *Verteiltes Lernen* (Spacing) gehört zu den am besten belegten Lerntechniken. |
| „Weiß ich nicht“-Knopf | Ehrlich statt geraten: Die Frage kommt dann gezielt wieder, statt zufällig als „gewusst“ zu gelten. |
| Bernstein statt Rot bei Fehlern | Fehler gehören zum Lernen. Ein Alarm-Rot fühlt sich nach Versagen an; das hält eher vom Weitermachen ab. |
| Wochenziel statt Serie | Serien („Streaks“) erzeugen Druck – reißt die Serie, fühlt sich alles verloren an. Ein Wochenziel verzeiht einen schlechten Tag. |
| Keine Level, Abzeichen oder Punktekonto | Bewusst weggelassen: Motivation kommt aus sichtbarem Fortschritt und Abwechslung, nicht aus Sammelzwang. Die Minispiele zeigen nur dein Ergebnis und deinen persönlichen Bestwert (z. B. „8 von 10“) – als Vergleich mit dir selbst. |
| Freiwillige Zwischenspiele | Abwechslung hilft, dranzubleiben. Das Angebot ist immer mit einem Tipp abzulehnen und lässt sich ganz abschalten. |
| Vibration aus, „Bewegungen reduzieren“ möglich | Was den einen motiviert, lenkt die andere ab. Beides ist einstellbar; die Android-Einstellung „Animationen entfernen“ wird beachtet. |
| Artikel kurz, Tiefe zum Aufklappen | Wer neugierig ist, will das *Warum* – aber eine Textwand schreckt ab. Die Kurzfassung dauert ein bis zwei Minuten; wer mehr will, klappt „Mehr Tiefe“ auf. Vorlesen hilft, wenn Lesen gerade schwerfällt. |
| „Mehr dazu“ erst nach der Antwort | Erst abrufen, dann nachlesen: Der Artikel vertieft, was du gerade versucht hast zu beantworten. Vorher gelesen, wäre die Frage nur noch Wiedererkennen. |
| Kommentare offline, Übertragen von Hand | Deine Gedanken gehören dir: Die App sendet nichts von selbst. Du entscheidest, ob und wie – öffentlich als GitHub-Issue oder privat über „Teilen“. Eine feste E-Mail-Adresse in der App wäre für alle lesbar und zöge Spam an. |

## Die Minispiele

| Spiel | Inhalt | Ablauf | Zeitdruck |
|---|---|---|---|
| ⚡ Blitzrunde | Wahr/Falsch | Bis zu 10 Aussagen in 60 Sekunden; Raten lohnt sich nicht, es zählt, was stimmt | ja |
| 🧠 Memory | Begriff ↔ Bedeutung | 6 Paare; Kartenrückseite verrät „Begriff“ oder „Bedeutung“ | nein |
| 🔢 Reihenfolge | Abläufe | Schritte der Reihe nach antippen (geht auch einhändig und mit Screenreader) | nein |
| 🐕 Hund verstehen | Alltagssituationen | Situation lesen, Deutung wählen, Erklärung lesen | nein |
| 📦 Fließband | Sortieren | Karte fährt übers Band – vorher in den richtigen Korb tippen | ja |
| 🧱 Klötzchen-Regen | Sortieren | Fallende Klötzchen in die richtige Spalte lenken; falsche bleiben liegen | ja |
| 🧺 Sortierkörbe | Sortieren | Die ruhige Variante: ohne Zeit, mit Begründung nach jeder Karte | nein |
| 🎱 Snooker-Quiz | Wahr/Falsch | Aussage lesen, dann mit der Weißen die gelbe Kugel („stimmt“) oder die blaue („stimmt nicht“) einlochen; 3 Stöße pro Aussage | nein |

**Zum Klötzchen-Regen:** Gewünscht war etwas „wie Tetris“. Das Spiel ist bewusst eine eigene Idee im Genre
„fallende Blöcke“ – ohne Tetris-Formen, ohne Drehen, ohne Reihen auflösen. Zwei Gründe: Tetris ist als Marke geschützt, und ein
US-Gericht hat 2012 einen Klon mit gleichem Aussehen als Urheberrechtsverletzung eingestuft (*Tetris Holding v. Xio*).
Außerdem haben Tetris-Steine mit Hundewissen nichts zu tun. Hier ist das Sortieren nach Wissen die eigentliche Aufgabe.

**Zum Snooker-Quiz:** Snooker als Sportart ist frei, geschützt wären nur konkrete Spiele mit ihrer Grafik und ihren
Figuren. Das Quiz übernimmt deshalb nur, was zum Sport gehört (Tisch mit sechs Taschen, Baulk-Linie, „D“) und ist
sonst eigenständig: nur drei Kugeln, keine Snooker-Regeln, Zielen per Zurückziehen mit Hilfslinie. Warum überhaupt ein
Geschicklichkeitsspiel? Es trennt Wissen und Geschick: Die Entscheidung („stimmt“ oder „stimmt nicht“) fällt im Kopf,
der Stoß ist die kleine Belohnung danach. Mit TalkBack lässt sich die Antwort auch ohne Stoß direkt geben.

### Ein neues Minispiel einbauen

Die Spiele sind Module. Ein neues Spiel braucht drei Schritte:

1. Im Paket `app/src/main/java/.../games/<name>/` ein `object` anlegen, das `MiniGame` implementiert
   (`id`, `title`, `emoji`, `tagline`, `howTo`, `kind`, `minItems`, `calm` und die Composable `Play`).
2. Für die Inhalte eine der vorhandenen Arten nutzen (`truefalse`, `pairs`, `categorize`, `sequences`, `scenarios`) –
   dann funktioniert das Spiel sofort mit allen Paketen.
3. Das Objekt in `MiniGames.all` eintragen (`games/MiniGame.kt`).

Laden der Inhalte, Einführung, Ergebnis, Bestwerte und Wochenziel übernimmt die App. Die Spielregeln am besten als
eigene Klasse ohne UI schreiben (wie `MemoryBoard` oder `BlocksState`), dann lassen sie sich einfach testen
(`GameLogicTest`).

## Inhalte

Mitgeliefert (offline ab dem ersten Start): **Hundeerziehung – Grundwissen** mit 241 Fragen, 239 Spielinhalten und
54 Hintergrund-Artikeln in neun Kapiteln: So lernen Hunde · Belohnung, Timing & Marker · Signale & Grundgehorsam · Leine & Spaziergang · Welpen &
Junghunde · Körpersprache & Kommunikation · Stress, Angst & Wohlbefinden · Alltag & Zusammenleben · Problemverhalten
verstehen.

Online in der Bibliothek: **Mythen & Faktencheck** (28 Fragen, 24 Spielinhalte, 6 Artikel) – auch als Beispiel dafür,
wie Updates und neue Pakete ankommen.

**So sind die Fragen entstanden – und wo die Grenzen liegen:** Die Inhalte wurden KI-gestützt nach einer festen
Vorgabe erstellt ([`content/SPEC.md`](content/SPEC.md)): belohnungsbasiertes Training nach aktuellem Wissensstand,
keine Dominanz-Mythen, ehrliche Hinweise, wo die Forschung uneinig ist. Danach haben unabhängige KI-Prüfdurchgänge
jeden Inhalt mindestens zweimal geprüft und jede Korrektur gegengeprüft. Außerdem wurden Dopplungen und Widersprüche
zwischen den Kapiteln bereinigt, alle Quellenangaben recherchiert und Ratehilfen beseitigt. In einer abschließenden
Zufallsstichprobe von 80 Inhalten war keine Lösung falsch; 2 Erklärungen waren zu einseitig oder zu absolut und wurden
korrigiert. Die 60 Artikel (seit Version 2 der Pakete) wurden genauso geprüft. Weil in ihrer Abnahme-Stichprobe noch
jeder vierte eine Korrektur brauchte, bekamen danach alle eine Schlussprüfung und eine gezielte Runde für Kurzfassungen
und Studienangaben. Dabei zeigte sich: In vielen Kurzfassungen fehlte der Hinweis, wann fachliche Hilfe nötig ist – er
stand nur in „Mehr Tiefe“. In einer zweiten Stichprobe danach hatten 2 von 12 Artikeln noch eine inhaltliche
Ungenauigkeit, keine davon sicherheitsrelevant. Wie genau geprüft wurde und was das aussagt:
[`content/SPEC.md`, Abschnitt 7](content/SPEC.md#7-so-wurden-die-mitgelieferten-inhalte-geprüft).
**Eine Prüfung durch eine zertifizierte Hundetrainerin oder einen Hundetrainer steht noch aus.** Wer einen Fehler
findet: in der App „Kommentar oder andere Meinung“ antippen und später gesammelt übertragen, oder ein Issue mit der
Frage- bzw. Artikel-ID anlegen – die App zeigt sie unter jeder Erklärung und am Ende jedes Artikels.

Die App ersetzt keinen tierärztlichen Rat und keine Verhaltensberatung.

Eigene Pakete und Themen: siehe [`content/README.md`](content/README.md).

## Selbst bauen

Voraussetzungen: JDK 17 oder neuer (empfohlen 21) und das Android-SDK (Plattform 37.2 lädt Gradle bei Bedarf selbst).

```bash
./gradlew :app:assembleDebug                      # APK unter app/build/outputs/apk/debug/
./gradlew :core:test :app:testDebugUnitTest       # alle Tests
./gradlew :app:recordRoborazziDebug               # Screenshots nach app/screenshots/
python3 tools/build_index.py                      # nach Änderungen an Paketen: Index aktualisieren
```

Aufbau:

- `core/` – reine Kotlin-Logik ohne Android: Paketformat und -prüfung, Karteikasten, Rundenzusammenstellung,
  Wochenziel, Fokus. Schnell testbar auf der JVM.
- `app/` – Android-App: Jetpack Compose (Material 3), Room-Datenbank, Download und Import, Minispiele.
- `content/` – die Fragenpakete und `index.json`.

Die GitHub Action baut bei jedem Push auf `main` und bei Pull Requests, führt alle Tests aus und legt die APK als
Artefakt ab. Für ein Tag `v*` (z. B. `v1.0.0`) erstellt sie zusätzlich ein Release mit der APK; Tags mit Bindestrich
(z. B. `v1.0.0-beta.1`) werden als Vorabversion markiert.

## Signieren – und warum der Schlüssel im Repo liegt

Android installiert ein Update nur, wenn es mit demselben Schlüssel signiert ist wie die installierte App.
Zurzeit signiert der Build mit einem **öffentlichen Schlüssel** aus `keystore/debug.keystore`.

- **Pro:** Einfach. Jede Build-Umgebung (CI, eigener Rechner) signiert gleich, ihre APKs können sich also gegenseitig
  aktualisieren. Es gibt kein Geheimnis, das verloren gehen kann. Einschränkung: Android lehnt ein Update mit
  kleinerer Versionsnummer ab. Ein lokaler Build hat `versionCode` 1, CI-Builds die Laufnummer. Über eine Version
  aus den Releases also lokal mit höherer Nummer bauen: `./gradlew :app:assembleDebug -PversionCode=1000`.
- **Contra:** Da der Schlüssel öffentlich ist, könnte jemand eine manipulierte APK bauen, die sich als Update ausgibt.
  Sie könnte dann alles lesen, was die App gespeichert hat: Lernfortschritt und deine Kommentare. Darum: APKs nur von
  der Release-Seite dieses Repositorys installieren – und auf einen privaten Schlüssel wechseln, bevor viele Menschen
  die App nutzen.

Wechsel auf einen **privaten Schlüssel**: Keystore erzeugen und in den Repository-Secrets hinterlegen:
`PFOTEN_KEYSTORE_B64` (Keystore als Base64), `PFOTEN_KEYSTORE_PASSWORD`, `PFOTEN_KEY_ALIAS`, `PFOTEN_KEY_PASSWORD`.
Die Action nutzt ihn dann automatisch. Achtung: Ein Schlüsselwechsel erfordert einmal Deinstallieren und
Neuinstallieren – dabei geht der Lernfortschritt verloren. Also am besten früh entscheiden.

## Lizenz

Zwei Lizenzen, weil Code und Texte unterschiedliche Bedürfnisse haben:

| Was | Lizenz | Datei |
|---|---|---|
| Quellcode (App, `core/`, `tools/`, Build-Dateien) | **MIT** | [`LICENSE`](LICENSE) |
| Fragen, Erklärungen und Spielinhalte (`content/`) | **CC BY-SA 4.0** | [`content/LICENSE`](content/LICENSE) |

**Warum nicht alles unter Creative Commons?** Creative Commons rät selbst davon ab, CC-Lizenzen für Software zu
verwenden: Sie regeln weder die Weitergabe des Quellcodes noch Patente und passen schlecht zu den üblichen
Software-Lizenzen. MIT ist kurz, verbreitet und mit allem kompatibel, was die App nutzt (AndroidX, Kotlin und
kotlinx stehen unter der Apache-Lizenz 2.0).

**Was CC BY-SA 4.0 für die Inhalte bedeutet:** Alle dürfen die Fragen kopieren, verändern und weitergeben, auch
kommerziell (zum Beispiel eine Hundeschule für ihre Kurse). Bedingungen: den Ursprung nennen und Bearbeitungen
wieder unter derselben Lizenz freigeben. So bleiben Verbesserungen für alle nutzbar. Vorschlag für die Nennung:
*„Pfotenwissen-Inhalte, github.com/MichaelStetefeldt/pfotenwissen, CC BY-SA 4.0“*.

- **Pro:** Wissen bleibt frei, niemand kann eine verbesserte Fassung exklusiv machen.
- **Contra:** Wer die Fragen in eigenes, nicht frei lizenziertes Material einbauen will, darf das mit Bearbeitungen
  nicht. Dafür bräuchte es CC BY (ohne „SA“). Für künftige Versionen lässt sich das noch ändern, solange es nur einen
  Rechteinhaber gibt; bereits veröffentlichte Fassungen bleiben unter CC BY-SA.

**Eine ehrliche Einschränkung:** Die Inhalte sind KI-gestützt entstanden. Nach deutschem Recht schützt das
Urheberrecht nur „persönliche geistige Schöpfungen“ eines Menschen (§ 2 Abs. 2 UrhG). Rein maschinell erzeugte Texte
sind deshalb nach herrschender Meinung gar nicht geschützt. Dann läuft die Lizenz für diese Teile ins Leere – sie
schadet aber nicht: Sie gilt überall dort, wo doch Rechte bestehen (menschliche Auswahl und Überarbeitung, ggf. das
Datenbankrecht nach § 87a UrhG, das CC 4.0 ausdrücklich mit abdeckt), und sie zeigt klar, wie die Inhalte genutzt
werden sollen. Das ist eine Einordnung, keine Rechtsberatung.
