# Inhalte: Fragenpakete für Pfotenwissen

Die App lädt ihre Fragen aus **Paketen** (JSON-Dateien). Ein Paket gehört zu einem **Thema** (z. B. „Hundeerziehung“)
und enthält Kapitel, Fragen und Inhalte für die Minispiele.

```
content/
├── index.json          ← Liste aller Pakete mit Version, Prüfsumme und Größe
└── packs/
    ├── hundeerziehung-grundwissen.json   ← in der APK enthalten ("bundled": true)
    └── hundeerziehung-mythen.json        ← nur online, in der App unter „Bibliothek“ ladbar
```

## Wie Updates in die App kommen

1. Paketdatei ändern oder neu anlegen, dabei die `version` im Paket **erhöhen**. Die Datei heißt immer `<id>.json`.
2. `python3 tools/build_index.py` ausführen – das trägt Prüfsumme (SHA-256), Größe und Zähler in `index.json` ein.
3. Committen und pushen. Die App holt sich `index.json` von
   `https://raw.githubusercontent.com/MichaelStetefeldt/pfotenwissen/main/content/index.json`
   und bietet neue oder aktualisierte Pakete in der Bibliothek an.

**Warum die Prüfsumme?** Die App installiert ein Paket nur, wenn die heruntergeladene Datei exakt zu Prüfsumme und
Größe im Index passt; ein Index ohne Prüfsumme wird nicht installiert. So landet weder ein abgebrochener Download noch
eine unterwegs veränderte Datei in der Datenbank. Danach prüft die App den Inhalt noch einmal selbst (Format, IDs,
Lösungen, Längen).

Damit das funktioniert, muss das Repository **öffentlich** sein – private Repos liefern über
`raw.githubusercontent.com` nichts ohne Anmeldung aus.

Eigene Quellen sind möglich: Jede https-Adresse einer `index.json` im selben Format kann in der App unter
„Bibliothek → Quellen“ eingetragen werden. Einzelne Paketdateien lassen sich auch direkt per „Paket aus Datei“ importieren.

Damit eine zusätzliche Quelle die geprüften Inhalte nicht still ersetzen kann, gilt: Ein installiertes Paket wird nur
aus der Quelle aktualisiert, aus der es stammt – mitgelieferte Pakete nur aus der offiziellen Quelle. Bietet die
offizielle Quelle ein Paket an, hat sie Vorrang vor anderen Quellen mit derselben Paket-ID.

## Paketformat (Format 1)

```json
{
  "format": 1,
  "id": "hundeerziehung-grundwissen",
  "version": 1,
  "title": "Hundeerziehung – Grundwissen",
  "description": "…",
  "language": "de",
  "topic": { "id": "hundeerziehung", "title": "Hundeerziehung", "description": "…", "icon": "🐕" },
  "tags": { "rueckruf": "Rückruf", "leine": "Leinenführigkeit" },
  "categories": [ { "id": "leine", "title": "Leine & Spaziergang", "description": "…" } ],
  "questions": [ … ],
  "games": { "truefalse": [ … ], "pairs": [ … ], "categorize": [ … ], "sequences": [ … ], "scenarios": [ … ] },
  "articles": [ … ]
}
```

- **IDs** sind dauerhaft: Der Lernfortschritt hängt an der Fragen-ID. Beim Überarbeiten einer Frage die ID behalten,
  bei einer inhaltlich neuen Frage eine neue ID vergeben. Muster: `hund-<kapitel>-<art>-<nummer>`, z. B. `hund-leine-mc-007`.
- IDs gehören dem Paket, das sie mitbringt. **Eigene Pakete brauchen ein eigenes Präfix** (z. B. `hundeschule-…` statt
  `hund-…`): Die App lehnt ein Paket ab, das IDs eines anderen installierten Pakets verwendet. Sonst würde es dessen
  Fragen still übernehmen.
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
Die Antworten werden in der App gemischt – deshalb keine Verweise wie „Antwort A“ und kein „Alle genannten“.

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

### Minispiel-Inhalte

| Art | Spiele | Felder |
|---|---|---|
| `truefalse` | Blitzrunde | `statement`, `isTrue`, `explanation` |
| `pairs` | Memory | `term` (≤ 26 Zeichen), `definition` (≤ 64 Zeichen) |
| `categorize` | Fließband, Klötzchen-Regen, Sortierkörbe | `title`, `categories` (2–3), `items` [`text`, `category` (Index), `why`] |
| `sequences` | Reihenfolge | `title`, `instruction`, `steps` (4–6, in richtiger Reihenfolge – die App mischt) |
| `scenarios` | Hund verstehen | `title`, `situation`, `question`, `options` (3–4), `correct` (Index), `explanation` |

Jedes Spielelement hat außerdem `id`, `category` und `tags`.

## Inhaltliche Leitlinien

Die mitgelieferten Fragen wurden nach diesen Regeln erstellt und mehrfach gegengeprüft. Die vollständige Vorgabe und
den Prüfweg mit Zahlen beschreibt [`SPEC.md`](SPEC.md). Kurz:

- Stand des Wissens: belohnungsbasiertes, gewaltfreies Training (LIMA-Prinzip). Keine Dominanz- oder „Rudelführer“-Erklärungen.
- Ehrlich bei Unsicherheit: Wo die Forschung uneinig ist, steht das in `nuance`.
- Keine Diagnosen, keine Medikamente, keine Rechtsfragen, keine Rasse-Klischees.
- Ansprache mit „du“, Alltagssprache, Fachbegriffe kurz erklärt.
- Falsche Antworten sind plausible Irrtümer, keine Scherzantworten.

Fehler gefunden? Bitte ein Issue im Repository anlegen – mit Frage-ID (steht in der App unter jeder Erklärung) und
Begründung, gern mit Quelle.

## Lizenz

Alle Inhalte in diesem Ordner stehen unter **CC BY-SA 4.0** (Volltext: [`LICENSE`](LICENSE)). Beiträge zu den
Paketen werden unter derselben Lizenz aufgenommen. Hintergrund und Einschränkungen: siehe Abschnitt „Lizenz“ in der
[Haupt-README](../README.md#lizenz).
