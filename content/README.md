# Inhalte: Pakete für Pfotenwissen

Die App lädt ihre Inhalte aus **Paketen** (JSON-Dateien). Ein Paket gehört zu einem **Thema** (z. B. „Hundeerziehung“)
und enthält Kapitel, Fragen, Inhalte für die Lernspiele und Hintergrund-Artikel. Seit App-Version 0.12 kann es auch
Übungen, Synonymgruppen für die Suche und Links zu den Quellen mitbringen.

```
content/
├── index.json          ← Liste aller Pakete mit Version, Prüfsumme, Größe und Zählern
├── retired.json        ← ausgemusterte IDs: Sie kommen nie wieder in ein Paket
└── packs/
    ├── hundeerziehung-grundwissen.json   ← in der APK enthalten ("bundled": true)
    └── hundeerziehung-mythen.json        ← nur online, in der App unter „Bibliothek“ ladbar
```

## Wie Updates in die App kommen

1. Paketdatei ändern oder neu anlegen, dabei die `version` im Paket **erhöhen**. Die Datei heißt immer `<id>.json`.
2. `python3 tools/build_index.py` ausführen – das trägt Prüfsumme (SHA-256), Größe und Zähler in `index.json` ein.
3. `./gradlew :core:test :app:testDebugUnitTest` ausführen und erst weitermachen, wenn alles grün ist. Denn `main` ist
   live: Die Apps lesen `index.json` von dort, sobald sie gepusht ist, und die CI prüft erst danach.
4. Committen und pushen. Die App holt sich `index.json` von
   `https://raw.githubusercontent.com/MichaelStetefeldt/pfotenwissen/main/content/index.json`
   und bietet neue oder aktualisierte Pakete in der Bibliothek an.

**Warum die Prüfsumme?** Die App installiert ein Paket nur, wenn die heruntergeladene Datei exakt zu Prüfsumme und
Größe im Index passt; ein Index ohne Prüfsumme wird nicht installiert. So landet weder ein abgebrochener Download noch
eine unterwegs veränderte Datei in der Datenbank. Danach prüft die App den Inhalt noch einmal selbst (Format, IDs,
Lösungen, Längen).

**Die Zähler müssen zum Paket passen.** Für jedes Paket stehen im Index die Längen seiner Listen: `questions`,
`gameItems`, `articles`, `exercises`, `synonyms` und `sourceLinks`. Die letzten vier gehören zu einer Regel: Hat eine
App dieselbe Version mit weniger davon, bietet sie das Paket noch einmal an („Ergänzung“). So bekommt sie, was eine
ältere App beim Laden weggelassen hat (siehe [Ältere App-Versionen](#ältere-app-versionen)). Deshalb müssen die Zähler
genau den Listen im Paket entsprechen. Sind sie zu hoch, bietet die App eine Ergänzung an, die nichts ergänzt. Sind
sie zu niedrig, bleibt eine unvollständige Kopie, wie sie ist. Das mitgelieferte Paket importiert die App dagegen
selbst neu, wenn ihm etwas fehlt. Dafür zählt sie die Listen der Datei in der APK, nicht die Zähler im Index.
`build_index.py` zählt selbst; die CI prüft mit `build_index.py --check` und `ContentFilesTest`, dass der Index
aktuell ist.

Damit das funktioniert, muss das Repository **öffentlich** sein – private Repos liefern über
`raw.githubusercontent.com` nichts ohne Anmeldung aus.

Eigene Quellen sind möglich: Jede https-Adresse einer `index.json` im selben Format kann in der App unter
„Bibliothek → Quellen“ eingetragen werden. Für ihre Zähler gilt dasselbe. Einzelne Paketdateien lassen sich auch
direkt per „Paket aus Datei“ importieren.

Damit eine zusätzliche Quelle die geprüften Inhalte nicht still ersetzen kann, gilt: Ein installiertes Paket wird nur
aus der Quelle aktualisiert, aus der es stammt – mitgelieferte Pakete nur aus der offiziellen Quelle. Bietet die
offizielle Quelle ein Paket an, hat sie Vorrang vor anderen Quellen mit derselben Paket-ID.

## Paketformat (Format 1)

```json
{
  "format": 1,
  "id": "hundeerziehung-grundwissen",
  "version": 3,
  "title": "Hundeerziehung – Grundwissen",
  "description": "…",
  "language": "de",
  "topic": { "id": "hundeerziehung", "title": "Hundeerziehung", "description": "…", "icon": "🐕" },
  "tags": { "rueckruf": "Rückruf", "leine": "Leinenführigkeit" },
  "categories": [ { "id": "leine", "title": "Leine & Spaziergang", "description": "…" } ],
  "questions": [ … ],
  "games": { "truefalse": [ … ], "pairs": [ … ], "categorize": [ … ], "sequences": [ … ], "scenarios": [ … ] },
  "articles": [ … ],
  "exercises": [ … ],
  "synonyms": [ … ],
  "sourceLinks": [ … ]
}
```

**Neue Felder bleiben Format 1.** `exercises`, `synonyms` und `sourceLinks` kamen mit App-Version 0.12 dazu. Sie sind
optional und gehören zu Format 1. Ältere Apps übergehen Felder, die sie nicht kennen, und laden den Rest. So bekommen
sie weiter jedes Inhalts-Update. Damit das so bleibt, gilt:

- Ein Feld ändert nie seinen Typ oder seine Bedeutung. Neues kommt als neues, optionales Feld in Format 1.
- Ein neues `format` gibt es nur für Änderungen, die ältere Apps falsch lesen würden. Ein Paket mit höherem Format
  lädt eine App nicht: Sie zeigt „braucht eine neuere App-Version“ und behält, was sie hat.
- Ein Paket ohne `format` gilt als Format 1. Die offiziellen Pakete und ihre Einträge im Index bleiben Format 1;
  `ContentFilesTest` prüft das.
- Auch `index.json` selbst hat `"format": 1`. Das bleibt so, solange sich der Aufbau der Liste nicht ändert. Ab 0.12
  überspringt eine App eine Liste mit höherem Format ganz. Ein neues Paketformat gehört deshalb in die Einträge, nie
  in die Liste.

**IDs:**

- **IDs** sind dauerhaft: An ihnen hängen Lernfortschritt, Gelesen-Häkchen, abgehakte Schritte und Kommentare. Beim
  Überarbeiten die ID behalten, für einen inhaltlich neuen Inhalt eine neue ID vergeben. Ändert sich die Lösung einer
  Frage, bekommt sie eine neue ID: Der Lernfortschritt der alten gehört zur alten Lösung. Muster:
  `hund-<kapitel>-<art>-<nummer>`, z. B. `hund-leine-mc-007` (Arten: [`SPEC.md`](SPEC.md), Abschnitt 6).
- **Ausgemusterte IDs** stehen in `retired.json`, in den Listen `questions`, `games`, `articles`, `exercises` und
  `steps`. Eine ID dort kommt nie wieder in ein Paket, auch nicht als andere Art. Das gilt auch für Übungen und ihre
  Schritte: Ein Schritt steht dort als `übungs-id#schritt-id`, in der Form `hund-signale-ue-005#s3`.
  `ContentFilesTest` prüft das bei jedem Lauf.
- IDs gehören dem Paket, das sie mitbringt. **Eigene Pakete brauchen ein eigenes Präfix** (z. B. `hundeschule-…` statt
  `hund-…`): Die App lehnt ein Paket ab, das IDs eines anderen installierten Pakets verwendet. Sonst würde es dessen
  Inhalte still übernehmen.
- **Tags** sind die „Wunschfokus“-Themen. Eine Frage darf mehrere Tags haben; die Beschriftung steht im Paket unter `tags`.
- Ein neues **Thema** (z. B. Katzen) ist einfach ein Paket mit einer anderen `topic.id`. Die App zeigt dann eine Themenauswahl.

### Frage (Multiple Choice)

```json
{
  "id": "hund-belohnung-mc-001",
  "category": "belohnung",
  "question": "Wann sollte ein Markersignal kommen?",
  "answers": ["…", "…", "…", "…"],
  "correct": [1],
  "explanation": "2–4 Sätze: warum die Lösung stimmt und die anderen nicht.",
  "nuance": "Optional: Einschränkung oder „Es kommt darauf an“.",
  "source": "Optional: nur eine Quelle, die die Aussage wirklich belegt.",
  "difficulty": 1,
  "tags": ["marker", "timing"]
}
```

Mehrere Einträge in `correct` bedeuten „Wähle alle richtigen“. Die App zeigt dann an, wie viele Antworten richtig sind.
Die Antworten werden in der App gemischt – deshalb keine Verweise wie „Antwort A“ und kein „Alle genannten“. Eine URL
gehört nie in `source`; Links stehen in `sourceLinks` (siehe unten).

### Artikel („Wissen“)

Optionale Hintergrundtexte. Die App zeigt die Kurzfassung (`summary`, `sections`, `tip`), „Mehr Tiefe“ (`deeper`)
klappt man auf; die App kann Artikel vorlesen. Unter der Erklärung jeder Frage aus `questions` steht „Mehr dazu“.

```json
{
  "id": "hund-leine-ar-001",
  "category": "leine",
  "title": "Warum Hunde an der Leine ziehen",
  "teaser": "Ein Satz: worum es geht.",
  "summary": ["Das Wichtigste in Kürze – drei Sätze.", "…", "…"],
  "sections": [ { "heading": "Zwischenüberschrift", "text": "…", "points": ["optionale Stichpunkte", "…"] } ],
  "tip": "Ein konkreter Praxistipp.",
  "deeper": [ { "heading": "Was Studien sagen", "text": "…" } ],
  "sources": ["Autor (Jahr): Kurztitel – Zeitschrift"],
  "questions": ["hund-leine-mc-001", "hund-leine-mc-004"],
  "tags": ["leine"]
}
```

- `questions` dürfen nur Fragen **desselben Pakets** nennen; die App prüft das beim Import.
- Ältere App-Versionen ignorieren `articles` einfach. Ein Paket mit Artikeln braucht deshalb kein neues Format, aber
  weiterhin Fragen oder Spielinhalte: Ein Paket nur aus Artikeln würde die erste Beta anbieten und erst nach dem
  Download ablehnen. Bekommt ein Paket Artikel dazu, erhöhe die Version – die App holt fehlende Artikel aber auch bei
  gleicher Version nach.
- Ein Artikel ist in der App eine Datenbankzeile: höchstens 60 000 Zeichen insgesamt, keine Steuerzeichen.
- Inhaltliche Regeln (Länge, Aufbau, Vorlesbarkeit): [`SPEC.md`](SPEC.md), Abschnitt „Hintergrund-Artikel („Wissen“)“.

### Übung („Üben“, ab App-Version 0.12)

Übungspläne zum Mitmachen, Schritt für Schritt. Die App zeigt sie im Reiter „Üben“, nach Kapiteln geordnet. Jeder
Schritt lässt sich abhaken. Beispiel, gekürzt:

```json
{
  "id": "hund-signale-ue-005",
  "category": "signale",
  "title": "Platz auf Signal",
  "goal": "Dein Hund legt sich auf dein Signal hin und bleibt liegen, bis du ihn freigibst.",
  "distinction": "Bei „Platz“ legt sich dein Hund dort hin, wo er gerade ist. Bei „Decke“ geht er erst auf seine Decke …",
  "steps": [
    { "id": "s1", "title": "Ins Liegen locken", "text": "…", "criterion": "Weiter, wenn er sich in 8 von 10 Versuchen hinlegt." },
    { "id": "s2", "title": "Leere Hand als Handzeichen", "text": "…", "criterion": "…" },
    …
  ],
  "rules": ["…"],
  "alternatives": ["…"],
  "expectation": "…",
  "safety": ["…"],
  "basis": "vor allem Praxiswissen",
  "articles": ["hund-signale-ar-003", "hund-signale-ar-001", …],
  "sources": ["…"],
  "tags": ["signale", "methoden", "impulskontrolle"]
}
```

- **Pflicht** sind `id`, `category`, `title`, `goal` („Ziel“, ein Satz, zugleich die Zeile in der Liste) und `steps`.
  `category` ist ein Kapitel des Pakets und zugleich die Gruppe im Reiter.
- **Schritte:** 1–12, je mit `id`, `title`, `text` und `criterion` („Weiter, wenn …“; nur beim letzten Schritt leer).
  Eine Schritt-ID besteht nur aus a–z, A–Z, Ziffern, `.`, `_` und `-`, ohne Umlaute, höchstens 32 Zeichen. Sie kommt
  in der Übung nur einmal vor.
- **Optional:** `distinction` („Abgrenzung“), `expectation` („Realistische Erwartung“), `safety`
  (Sicherheitshinweise), `rules` („Regeln“), `alternatives` („Andere Wege“), `basis` („Grundlage: …“), `sources` und
  `tags` wie bei Artikeln.
- `articles` nennt Artikel **desselben Pakets** („Passende Artikel“), auch aus anderen Kapiteln. Einen Artikel, den es
  nicht gibt, blendet die App aus. Für die offiziellen Pakete prüft `ContentFilesTest`, dass jeder Verweis stimmt.
- **Schritt-IDs bleiben dauerhaft.** Die Häkchen hängen nur an Übungs-ID und Schritt-ID. Ein umformulierter oder
  verschobener Schritt behält seine ID, ein Schritt mit neuer Bedeutung bekommt eine neue. Eine entfernte Schritt-ID
  wird nie wieder vergeben und kommt als `übungs-id#schritt-id` in `retired.json`. Sonst stünde ein altes Häkchen an
  einem neuen Schritt.
- Ein Update ersetzt die Übungen des Pakets, die Häkchen bleiben. Angezeigt werden nur die Häkchen der Schritte, die
  es noch gibt.
- Wie bei Artikeln reichen Übungen allein nicht: Ein Paket braucht weiterhin Fragen oder Spielinhalte. Eine Übung ist
  eine Datenbankzeile: höchstens 60 000 Zeichen, keine Steuerzeichen. Ein Paket hat höchstens 2 000 Übungen.
- Inhaltliche Regeln: [`SPEC.md`](SPEC.md), Abschnitt „Übungen („Üben“)“.

### Synonymgruppen (`synonyms`, ab App-Version 0.12)

Wörter, die die Suche im Wissen als gleichbedeutend behandelt. Beispiele aus dem Paket Grundwissen:

```json
"synonyms": [
  { "terms": ["Rute", "Schwanz"] },
  { "terms": ["Donner", "Unwetter", "Donnergrollen"], "to": ["Gewitter"] },
  { "terms": ["Kommando", "Befehl"], "to": ["Signal"] }
]
```

- Ohne `to` findet jeder Begriff auch die anderen der Gruppe. Mit `to` führen die `terms` nur zu `to`, nicht zurück:
  für Oberbegriffe und für Alltagswörter, die auf den Begriff der App verweisen.
- Die App sucht mit den Gruppen aller installierten Pakete eines Themas, ohne Ketten über mehrere Gruppen.
- Gefunden werden Artikel über Begriffe aus einem Wort. Ein Begriff aus zwei Wörtern („frei laufen“) wirkt nur als
  Suchanfrage. Füllwörter zählen nicht mit; mehr als zwei Inhaltswörter kann die Suche nicht nutzen.
- Beim Import prüft die App nur den Aufbau: höchstens 2 000 Gruppen, `terms` nicht leer, `terms` und `to` zusammen
  2–12 Begriffe, je Begriff höchstens 60 Zeichen ohne Steuer- oder Formatzeichen. Begriffe, die die Suche nicht nutzen
  kann, überspringt sie.
- Für die offiziellen Pakete prüft `ThesaurusFilesTest` mit den Regeln der Suche: Jeder Begriff hat ein oder zwei
  Inhaltswörter, und jede Gruppe findet etwas in den Artikeln der offiziellen Pakete ihres Themas.
- Inhaltliche Regeln (nur gleichbedeutende Wörter): [`SPEC.md`](SPEC.md), Abschnitt „Synonymgruppen für die Suche“.

### Quellen-Links (`sourceLinks`, ab App-Version 0.12)

Ist in der App „Quellen als Links“ eingeschaltet, öffnet sich eine Quelle beim Antippen im Browser. Die Links stehen
getrennt von den Texten, geschlüsselt über den exakten Quelltext. Beispiele aus dem Paket Grundwissen:

```json
"sourceLinks": [
  { "source": "Ziv (2017): The effects of using aversive training methods in dogs – Journal of Veterinary Behavior",
    "links": [ { "url": "https://doi.org/10.1016/j.jveb.2017.02.004" } ] },
  { "source": "Byosiere, Espinosa & Smuts (2016): Investigating the function of play bows in adult pet dogs – Behavioural Processes; Bekoff (1995): Play signals as punctuation – Behaviour",
    "links": [ { "url": "https://doi.org/10.1016/j.beproc.2016.02.007", "label": "Byosiere 2016" },
               { "url": "https://doi.org/10.1163/156853995x00649", "label": "Bekoff 1995" } ] }
]
```

- `source` ist der Text genau so, wie er bei einer Frage in `source` (ohne Leerraum am Rand) oder bei einem Artikel
  oder einer Übung in `sources` steht. Jeder Text steht nur einmal da. Ein Eintrag, dessen Text kein Inhalt des Pakets
  nennt, ergibt eine Warnung.
- Die Texte in `source` und `sources` bleiben, wie sie sind: Eine URL gehört nie hinein.
- Je Text 1–4 Links. Hat ein Text mehr als einen Link, braucht jeder ein `label`.
- **Nur sichere Adressen:** `https://` mit einem Host-Namen – keine IP-Adresse, kein `localhost`, keine
  Benutzerangabe (`https://name@host`), kein Leerraum, keine Steuer- oder unsichtbaren Zeichen, höchstens 300 Zeichen.
  Der Host ist reines ASCII, internationale Domains stehen als `xn--…` da. Zeichen wie `<` oder `|` sind
  prozentkodiert. Ein Paket mit einer anderen Adresse lehnt die App ab, und vor dem Öffnen prüft sie jede Adresse noch
  einmal. Eine DOI steht als `https://doi.org/10.…` da.
- **Labels sind schlichte Werknamen „Autor Jahr“.** Ein Label nennt ein Werk aus dem eigenen Quelltext: den ersten
  Autor, auch mit „et al.“, oder bei zwei Autoren beide mit „&“, dann das Jahr. Namen und Jahr stehen so da wie im
  Text, etwa „Wells 2001“, „Feuerbacher & Wynne 2014“ oder „Hiby et al. 2004“. Ein Label hat höchstens 60 Zeichen.
  Neben jedem Link zeigt die App seinen Host („Wells 2001 · doi.org“). Ein Label mit anderen Zeichen als lateinischen
  Buchstaben, Ziffern, Leerzeichen und `& , ' ’ ( ) - –` oder mit einem Punkt außer in „et al.“ lässt sie weg, also
  auch eines mit Adresse oder Host. Für die offiziellen Pakete prüft `ContentFilesTest` die Form,
  `OfficialLinkLabelsTest` das Werk und dass jeder Link eines Texts mit mehreren Werken ein Label hat.
- Die App schlägt Links nur im **eigenen Paket** nach. Ein anderes Paket kann die Links der offiziellen Quellen also
  nicht ändern. Für die offiziellen Pakete prüft `ContentFilesTest` außerdem: Derselbe Text hat in jedem Paket
  dieselben Links.
- Welche Links in die offiziellen Pakete kommen (nur geprüfte): [`SPEC.md`](SPEC.md), Abschnitt „Quellen-Links“.

### Lernspiel-Inhalte

| Art | Spiele | Felder |
|---|---|---|
| `truefalse` | Blitzrunde, Snooker-Quiz | `statement`, `isTrue`, `explanation` |
| `pairs` | Memory | `term` (≤ 26 Zeichen), `definition` (≤ 64 Zeichen) |
| `categorize` | Fließband, Klötzchen-Regen, Sortierkörbe | `title`, `categories` (2–3), `items` [`text`, `category` (Index), `why`], `explanation` |
| `sequences` | Reihenfolge | `title`, `instruction`, `steps` (4–6, in richtiger Reihenfolge – die App mischt), `explanation` |
| `scenarios` | Hund verstehen | `title`, `situation`, `question`, `options` (3–4), `correct` (Index), `explanation` |

Jedes Spielelement hat außerdem `id`, `category` und `tags`.

## Ältere App-Versionen

Die Apps 0.9 bis 0.11 kennen `exercises`, `synonyms` und `sourceLinks` nicht. Sie laden Pakete mit diesen Feldern
trotzdem und lassen die drei Listen still weg. 0.9 kennt auch `articles` nicht und lässt die Artikel ebenso weg. Ab
0.12 erkennt die App eine so geladene Kopie:

- Das mitgelieferte Paket importiert 0.12 beim ersten Start noch einmal, diesmal vollständig. Dafür vergleicht sie
  die Kopie mit den Listen der Datei in der APK.
- Für ein Paket aus der Bibliothek vergleicht sie die Kopie mit den Zählern im Index und zeigt „Ergänzung zu
  Version …“ mit dem Knopf „Ergänzen“. Die Startseite weist wie bei einem Update darauf hin.
- Danach sind die Zähler gleich, und nichts wird erneut angeboten. Lernfortschritt, Gelesen-Häkchen, abgehakte
  Schritte und Kommentare bleiben, wie bei jedem Import.

`LegacyAppsTest` prüft das mit eingefrorenen Kopien des Inhalts-Codes von 0.9, 0.10 und 0.11: Jede dieser Versionen
nimmt die Pakete in `content/` an und sieht ihre Einträge im Index als Update, nie als „braucht eine neuere
App-Version“.

## Inhaltliche Leitlinien

Die mitgelieferten Inhalte wurden nach diesen Regeln erstellt und mehrfach gegengeprüft. Die vollständige Vorgabe und
den Prüfweg mit Zahlen beschreibt [`SPEC.md`](SPEC.md). Kurz:

- **Sichtweisen statt Belehrung:** Verschiedene Trainingsansätze stehen nebeneinander, mit ihren Argumenten, ihren
  Nachteilen und dem, was Studien zeigen. Strittiges wird zugeordnet, nicht bewertet. Wo es einen derzeitigen
  Fachstandard gibt, steht er mit Quelle und Stand dabei.
- Eigene Übungen und Praxistipps sind belohnungsbasiert. Zu schmerzhaften oder einschüchternden Methoden leiten die
  Inhalte nicht an.
- Ehrlich bei Unsicherheit: Wo die Forschung uneinig ist, steht das in `nuance`.
- Keine Diagnosen, keine Medikamente, keine Rasse-Klischees. Rechtshinweise nur kurz, geprüft, mit Land und Stand.
- Ansprache mit „du“, Alltagssprache, Fachbegriffe kurz erklärt.
- Falsche Antworten sind plausible Irrtümer, keine Scherzantworten.

Fehler gefunden? Bitte ein Issue im Repository anlegen – mit der Frage-, Artikel- oder Übungs-ID (die App zeigt sie
unter jeder Erklärung und am Ende jedes Artikels und jeder Übung) und einer Begründung, gern mit Quelle.

## Lizenz

Alle Inhalte in diesem Ordner stehen unter **CC BY-SA 4.0** (Volltext: [`LICENSE`](LICENSE)). Beiträge zu den
Paketen werden unter derselben Lizenz aufgenommen. Hintergrund und Einschränkungen: siehe Abschnitt „Lizenz“ in der
[Haupt-README](../README.md#lizenz).
