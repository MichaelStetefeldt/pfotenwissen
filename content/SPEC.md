# Inhalts-Vorgabe für Pfotenwissen

Diese Vorgabe gilt für alle Fragen und Spielinhalte in `content/packs/`, egal ob ein Mensch sie schreibt oder eine KI.
Die mitgelieferten Inhalte wurden KI-gestützt nach genau diesen Regeln erstellt und danach mehrfach gegengeprüft
(siehe „So wurden die mitgelieferten Inhalte geprüft“ am Ende). Das Dateiformat steht in [`README.md`](README.md).

Zielgruppe: Hundehalterinnen und -halter vom Einstieg bis zu Fortgeschrittenen, ausdrücklich auch Menschen mit ADHS.
Darum: kurze, klare Texte, eine Sache pro Frage, Erklärungen, die das *Warum* liefern.

## 1. Fachliche Leitlinien

1. **Stand der Wissenschaft:** Lerntheorie, Ethologie, Verhaltensmedizin. Orientierung an Positionen von
   Fachgesellschaften (z. B. AVSAB, ESVCE, TVT) und an Übersichtsarbeiten. Bevorzugt werden belohnungsbasierte,
   möglichst wenig aversive Methoden (LIMA-Prinzip: „least intrusive, minimally aversive“).
2. **Keine Dominanz- oder Rangordnungsratschläge** und keine Empfehlung aversiver Hilfsmittel (Stachel-, Würge-,
   Stromhalsband, Leinenruck, Wasserspritze, Schreckreize) – außer als Thema, das kritisch erklärt wird.
3. **Keine Rechtsangaben** (Gesetze, Verordnungen, Bundesländer). Sie ändern sich und unterscheiden sich je nach Ort.
4. **Keine Diagnosen, keine Medikamente oder Dosierungen.** Bei Schmerzen, plötzlichen Verhaltensänderungen, starker
   Angst oder Beißvorfällen gehört ein Hinweis auf Tierarztpraxis bzw. qualifizierte Fachleute in die Erklärung.
5. **Keine Rasse-Klischees.**
6. **Ehrlich bei Unsicherheit:** Wo Belege dünn oder gemischt sind oder Fachleute uneinig, steht das im Feld `nuance`
   („Fachlich diskutiert: …“). Zahlen (Wochen, Stunden, Prozent) nur als Richtwerte mit „etwa“, „ca.“ oder „oft“ und
   nur, wenn sie gut belegt sind.
7. **Quellen (`source`):** Nur Quellen, deren Existenz und Aussage sicher sind, zum Beispiel
   „Ziv (2017): The effects of using aversive training methods in dogs – J. Vet. Behav.“ oder
   „AVSAB (2021): Position Statement on Humane Dog Training“. Format: `Autor(en) (Jahr): Kurztitel – Zeitschrift/Herausgeber`.
   Keine URLs. Lieber keine Quelle als eine unsichere.

## 2. Sprache und Stil

- Anrede **du**, „dein Hund“. Einfache, klare Sätze, keine doppelte Verneinung, keine Fangfragen.
- Geschlechtergerecht, wo es leicht geht („Bezugsperson“, „Halterin oder Halter“, „Menschen“).
- Jede Frage ist für sich verständlich: ohne Bild und ohne Bezug auf andere Fragen.
- **Die App mischt die Antworten.** Darum nie „A/B/C“, „oben“, „unten“ oder „Antwort 2“ schreiben und keine
  Antworten wie „Alle genannten“, „Keine der genannten“ oder „Beide …“.
- **Falsche Antworten** sind plausibel, am besten verbreitete Irrtümer, und ähnlich lang und ähnlich formuliert wie
  die richtige. Die richtige Antwort darf nicht systematisch die längste oder die „abgewogenste“ sein.
- Bei Einfachauswahl gibt es genau eine eindeutig richtige Antwort; keine falsche Antwort darf fachlich vertretbar sein.
- **Erklärung** (`explanation`): 2–4 Sätze. Warum stimmt die Lösung, und warum ist der verlockendste Irrtum falsch?
  Direkt mit der Begründung anfangen, nicht mit „Richtig ist …“.
- Aktuelle deutsche Rechtschreibung, echte Umlaute (ä, ö, ü, ß), typografische Anführungszeichen „…“.

## 3. Schwierigkeit

`difficulty`: 1 = Einstieg (Grundwissen für alle mit Hund), 2 = Fortgeschritten, 3 = Detailwissen.
Richtwert je Kapitel: etwa 40 % Stufe 1, 40 % Stufe 2, 20 % Stufe 3.

## 4. Themen-Tags

Jede Frage und jedes Spielelement hat 1–4 Tags. Tags sind die Themen, nach denen man in der App den Lernfokus wählt
(z. B. `rueckruf`, `leine`). Das passendste Tag steht vorn. `mythen` für Inhalte, die einen Irrtum aufgreifen,
`wissenschaft` für Inhalte über eine konkrete Studie. Die Beschriftungen stehen im Paket unter `tags`.

## 5. Längen und Mengen

Die App zeigt Texte auf kleinen Bildschirmen, Memory-Karten haben besonders wenig Platz. Zeichenzahlen inklusive
Leerzeichen:

| Art | Feld | Vorgabe |
|---|---|---|
| Frage | `question` | höchstens 240 |
| | `answers` | 4 Antworten (ausnahmsweise 3), je höchstens 140; Mehrfachauswahl (etwa 15 % der Fragen): 4–5 Antworten, davon 2–3 richtig |
| | `explanation` | 80–700 |
| | `nuance` | leer oder 40–500 |
| | `source` | leer oder 10–200 |
| Wahr/Falsch | `statement` | höchstens 160, eindeutig wahr oder falsch (kein „kommt darauf an“); etwa die Hälfte wahr |
| | `explanation` | 30–300 |
| Memory-Paar | `term` / `definition` | 2–26 / 10–64; jede Definition passt nur zu ihrem Begriff |
| Sortier-Set | `categories` | 2–3 Körbe, je 2–20 |
| | `items` | 10–16 Einträge, je 2–38, eindeutig zuzuordnen, mindestens 3 pro Korb; `why` höchstens 120 |
| | `explanation` | 20–300 |
| Reihenfolge | `steps` | 4–6 Schritte, je 3–70, mit **einer** fachlich eindeutigen Reihenfolge, in richtiger Reihenfolge angeben |
| | `instruction` / `explanation` | 10–120 / 30–400 |
| Situation | `title` / `situation` / `question` | 3–50 / 40–420 / 10–160 |
| | `options` | 3–4, je höchstens 140 |
| | `explanation` | 60–600, mit Hinweis auf Kontext und Gesamtbild |

Bei Situationen beschreibt `situation` nur Beobachtbares (Körpersprache, Kontext), keine Deutung – die Deutung ist die Aufgabe.

## 6. IDs

IDs sind dauerhaft, denn der Lernfortschritt hängt an ihnen. Muster: `<präfix>-<kapitel>-<art>-<nummer>`, z. B.
`hund-leine-mc-007`. Arten: `mc` (Frage), `tf` (Wahr/Falsch), `pa` (Memory-Paar), `ka` (Sortier-Set),
`re` (Reihenfolge), `si` (Situation). **Eigene Pakete brauchen ein eigenes Präfix:** Die App lehnt ein Paket ab,
das IDs eines anderen installierten Pakets verwendet.

## Hintergrund-Artikel („Wissen“)

Optionale, kurze Hintergrundtexte. Sie erklären das *Warum* hinter mehreren Fragen eines Kapitels. In der App
erreicht man sie über „Mehr dazu“ unter der Erklärung verknüpfter Fragen und über die Seite „Wissen“. Die App zeigt die
Kurzfassung; „Mehr Tiefe“ klappt man bei Interesse auf. Die App kann Artikel vorlesen.

**Aufbau:**
1. `title` (10–70 Zeichen): sachlich und neugierig machend, keine reißerischen Fragen.
2. `teaser` (30–140): ein Satz – worum es geht und was man davon hat.
3. `summary` – „Das Wichtigste in Kürze“: genau 3 vollständige Sätze. Wer nur diese liest, kennt die Kernaussage.
4. `sections` – die Kurzfassung: 2–4 Abschnitte mit Zwischenüberschrift, optional 2–6 Stichpunkte (`points`).
5. `tip` – „Praxistipp“: ein konkreter, sofort umsetzbarer Tipp.
6. `deeper` – „Mehr Tiefe“: Studienlage, Mechanismen, Grenzen des Wissens, verbreitete Missverständnisse.
7. `sources`: nur sichere Quellen (Regeln wie Abschnitt 1.7). Wird im Text eine Studie erwähnt, steht sie hier.
8. `questions`: die Multiple-Choice-Fragen desselben Kapitels, die der Artikel wirklich erklärt – jede Frage
   höchstens mit einem Artikel.

**Länge:** Kurzfassung (`summary` + `sections` + `tip`) 200–350 Wörter, also ein bis zwei Minuten Lesezeit;
„Mehr Tiefe“ 200–400 Wörter. Je Kapitel 5–6 Artikel zu verschiedenen Kernthemen.

**Sprache:** Alles aus Abschnitt 2, dazu: kurze Sätze (höchstens etwa 20 Wörter), ein Gedanke pro Absatz, Fachbegriffe
beim ersten Auftreten erklären, reiner Text ohne Markdown. Gut vorlesbar: Abkürzungen ausschreiben („zum Beispiel“
statt „z. B.“, „etwa“ statt „ca.“), keine Schrägstrich-Formen. Kein Bezug auf Fragen oder andere Artikel.

**Fachlich:** Abschnitt 1 gilt vollständig. Artikel dürfen den Fragen, Erklärungen und Spielinhalten **nicht
widersprechen**. In der Kurzfassung vorsichtig formulieren („oft“, „kann“), Details und Studienlage in „Mehr Tiefe“.

## 7. So wurden die mitgelieferten Inhalte geprüft

Die Inhalte von Version 1 (beide Pakete) hat eine KI nach dieser Vorgabe geschrieben. Danach haben sie mehrere
Prüfdurchgänge durchlaufen. Jeder Durchgang war eine eigene KI-Instanz mit dem Auftrag, Fehler zu finden – nicht, die
Vorlage zu bestätigen –, meist mit Websuche für Zahlen, Studien und strittige Aussagen.

| Schritt | Was geprüft wurde | Ergebnis |
|---|---|---|
| 1. Erstellen | 10 Kapitel nach dieser Vorgabe | 284 Fragen, 268 Spielinhalte |
| 2. Prüfung | jeder Inhalt: Fakten, Eindeutigkeit, Erklärung, Quelle, Stil | 214 korrigiert (134 Fragen, 80 Spielinhalte) |
| 3. Zweitmeinung | jede Korrektur aus Schritt 2 und eine Stichprobe von 100 unveränderten Inhalten (5 je Datei) | 44 Korrekturen nachgebessert; von den 100 unveränderten 11 überarbeitet – keiner davon sachlich falsch, meist zu lange Erklärungen |
| 4. Querprüfung | Dopplungen und Widersprüche zwischen den Kapiteln | 20 Dopplungen gestrichen, 5 Widersprüche behoben (6 Inhalte) |
| 5. Quellen | alle 53 verschiedenen Quellenangaben | alle gefunden und richtig zitiert; bei 4 stützt die Quelle nur einen Teil der Aussage; 4 uneinheitlich geschriebene vereinheitlicht |
| 6. Endkontrolle | alles, was bis dahin nur einmal geprüft war (228), und jede noch nicht gegengeprüfte Korrektur (58) | 18 korrigiert: 6 fachlich (meist zu absolute Aussagen, eine widersprach einer Studie), 1 mehrdeutig, 3 Ratehilfen, 8 Stil |
| 7. Abnahme-Stichprobe | 80 zufällig gezogene Inhalte (8 je Kapitel), geprüft ohne Kenntnis der bisherigen Prüfungen; dazu Feinschliff an 7 Inhalten, auf die die Endkontrolle hingewiesen hatte | keine falsche Lösung; 2 Erklärungen zu einseitig bzw. zu absolut, 5 Ratehilfen |
| 8. Ratehilfen | 52 maschinell gefundene Verdachtsfälle für Signalwörter (unten erklärt) | 39 echte Ratehilfen umformuliert, 13 Scheintreffer |

Ab Schritt 6 wurde jede Änderung von einem weiteren, unabhängigen Durchgang gegengeprüft – so lange, bis eine Runde
nichts mehr zu ändern fand (höchstens drei Runden; in dem einen Fall, in dem auch die dritte Runde noch etwas änderte,
wurde die Änderung zusätzlich per Recherche bestätigt). Das war nötig: Die Gegenprüfungen besserten 16 Änderungen nach.
Zweimal war eine umformulierte falsche Antwort dabei vertretbar richtig geworden.

**Ergebnis:** 269 Fragen und 263 Spielinhalte. Jeder Inhalt wurde mindestens zweimal unabhängig geprüft, jede
inhaltliche Korrektur gegengeprüft.

### Was das aussagt – und was nicht

- **Fehlerquote:** In der Abnahme-Stichprobe (Schritt 7) war keine Lösung falsch. Statistisch heißt das: Bei den
  übrigen Inhalten liegt der Anteil falscher Lösungen mit 95 % Sicherheit unter etwa 4 %. Zu einseitige oder zu
  absolute Erklärungen fanden sich in 2 von 80 Inhalten; hochgerechnet ist mit etwa 0,3 bis 9 % solcher Schwächen
  in den nicht gezogenen Inhalten zu rechnen. Die gefundenen Fälle sind korrigiert.
- **Ratehilfen:** Wer Antworten nicht kennt, kann manchmal an der Form raten. Typisch: Falsche Antworten enthalten
  „immer“, „nur“ oder „jeder“, die richtige ist als einzige vorsichtig formuliert („oft“, „kann“). Bei den
  Multiple-Choice-Fragen hilft das nach Schritt 8 nicht mehr: Wer so rät, trifft 24 % der Fragen mit einer Lösung –
  so viel wie reiner Zufall (25 %). **Bekannte Schwäche:** Bei Wahr/Falsch-Aussagen sind wahre Aussagen häufiger
  vorsichtig formuliert, weil Hundeverhalten selten absolut ist. Wer danach rät, trifft etwa 60 % statt 50 %. Das
  bleibt bewusst so: Eine falsche Aussage vorsichtig zu formulieren, macht sie leicht mehrdeutig.
- **Grenzen:** Alle Prüfungen waren KI-Durchgänge. Getrennte Durchgänge können denselben blinden Fleck haben, gerade
  bei Behauptungen, die oft wiederholt, aber falsch sind. Die Quellenprüfung stützte sich auf Abstracts,
  Bibliothekskataloge und Verlagsseiten; Volltexte waren in der Prüfumgebung nicht abrufbar. **Eine Prüfung durch
  eine zertifizierte Hundetrainerin, einen Hundetrainer oder eine Fachtierärztin bzw. einen Fachtierarzt für
  Verhaltenskunde steht noch aus.**

### Hintergrund-Artikel und Änderungen in Version 2

Version 2 beider Pakete bringt 60 Hintergrund-Artikel, 6 je Kapitel. Geschrieben sind sie nach dem Abschnitt
„Hintergrund-Artikel („Wissen“)“, geprüft so:

| Schritt | Was geprüft wurde | Ergebnis |
|---|---|---|
| 1. Erstellen | 10 Kapitel, je 6 Kernthemen passend zu den vorhandenen Fragen | 60 Artikel; 268 der 269 Multiple-Choice-Fragen führen zu einem Artikel |
| 2. Prüfung | jeder Artikel: Fakten, Widersprüche zu den Fragen des Kapitels, Verknüpfungen, Aufbau, Vorlesbarkeit, Sicherheit, Quellen | 32 korrigiert: 20 fachlich (meist zu absolut oder ungenau), 5 Aufbau, 4 Quellenangaben, 2 Widersprüche, 1 sonstiges |
| 3. Querprüfung | Überschneidungen zwischen den Kapiteln; Widersprüche zwischen allen Artikeln und allen Fragen und Spielinhalten | 5 Artikel auf den Blickwinkel ihres Kapitels geschärft; 6 Widersprüche behoben, meist uneinheitliche Fachbegriffe, einmal ein Praxistipp, der einer Frage widersprach |
| 4. Hinweise | 41 Meldungen zu 32 bestehenden Fragen und Spielinhalten, die beim Schreiben und Prüfen der Artikel auffielen | 23 korrigiert, 9 unbegründet. Eine Lösung hat sich geändert: Im Auto ist eine gut befestigte Box am sichersten, ein Sicherheitsgeschirr nur nach bestandenem unabhängigem Crashtest (im Test von Stiftung Warentest und TCS 2018 waren alle sechs Geschirre unsicher) |
| 5. Quellen | alle 162 verschiedenen Quellenangaben der Artikel | alle gefunden und richtig zitiert; nach Abstracts und Katalogeinträgen stützt jede die Aussagen, für die sie steht |
| 6. Abnahme-Stichprobe | 20 zufällig gezogene Artikel (2 je Kapitel), geprüft ohne Kenntnis der bisherigen Prüfungen | 5 korrigiert: 3 ungenau wiedergegebene Studien, 1 zu weit gehende Empfehlung in der Kurzfassung (Futter verteidigen: fachliche Hilfe schon bei Knurren oder Schnappen), 1 ungenaue Beschreibung |
| 7. Endkontrolle | die übrigen 40 Artikel, genauso gründlich – weil die Stichprobe noch zu viel fand | 10 korrigiert, 7 davon in der Kurzfassung: Meist fehlte dort der Hinweis, wann fachliche Hilfe nötig ist, oder eine Aussage war zu absolut. Dazu 2 Spielinhalte: Im Auto nie am Halsband anschnallen; „Trigger-Stacking“ ist eine Vermutung, keine gesicherte Erklärung |
| 8. Gezielte Runde | alle 60 Artikel mit engem Auftrag, weil Stichprobe und Endkontrolle immer wieder dieselben Muster fanden: in der Kurzfassung Hilfe- und Sicherheitshinweise, zu absolute Aussagen und weggelassene Bedingungen; in „Mehr Tiefe“ jede erwähnte Studie gegen ihr Abstract; danach alle Änderungen über alle Kapitel abgeglichen | 50 Artikel geändert. Kurzfassung bei 37 nachgeschärft: Meist steht jetzt in der Kurzfassung selbst, wann fachliche Hilfe nötig ist, oder „oft“ wurde zu „manchmal“, wo die Belege nicht mehr tragen. Studienangaben und Fachbegriffe bei 28 präzisiert, meist Studienform, Gruppen, untersuchte Hunde oder Zahlen. 26 Fragen und Spielinhalte angeglichen, meist an die vorsichtigere Formulierung |
| 9. Abnahme 2 | 12 neu ausgeloste Artikel, geprüft ohne Kenntnis der bisherigen Prüfungen | 4 korrigiert, inhaltlich davon 2: Eine Studie zur Nasenarbeit war einseitig beschrieben (die Halterinnen und Halter berichteten danach auch von mehr Unruhe), und eine Aussage war zu absolut. Sonst ging es um Sprache und Aufbau: ein mehrdeutiger Kernsatz, ein unerklärter Fachbegriff, eine Wiederholung in „Mehr Tiefe“. Danach 3 Fragen und 1 Spielinhalt an die korrigierten Artikel angeglichen |

Jede Korrektur wurde unabhängig gegengeprüft, bis eine Runde nichts mehr fand (höchstens drei Runden, ab Schritt 8
vier). Die Gegenprüfungen besserten 16 Korrekturen nach. Mehrmals hatte eine Korrektur dabei selbst einen neuen
Widerspruch oder eine neue Unschärfe eingebaut. Auch deshalb wird nicht beliebig oft nachgebessert: Jede Änderung ist
eine neue Fehlerquelle.

**Was das aussagt:** In der ersten Abnahme-Stichprobe brauchte jeder vierte Artikel noch eine inhaltliche Korrektur
(5 von 20, mit 95 % Sicherheit zwischen etwa 11 und 47 %). Zwei davon betrafen die Sicherheit: die Impf- und
Entwurmungsvoraussetzungen für Welpenkurse und die Hilfeschwelle, wenn ein Hund Futter verteidigt. Die Endkontrolle
fand bei den übrigen 40 Artikeln genauso viel (10 von 40). Die gezielte Runde zeigte dann, dass breite Prüfungen eine
Fehlerart unterschätzen: Mit engem Auftrag fanden sich in 37 von 60 Kurzfassungen fehlende Hilfehinweise, zu
sichere Formulierungen oder weggelassene Bedingungen. Meist stand die nötige Vorsicht schon in „Mehr Tiefe“, aber
nicht in der Kurzfassung, die die meisten lesen; ein falscher Rat war selten. In der zweiten Stichprobe danach hatten 2
von 12 Artikeln noch eine inhaltliche Ungenauigkeit (mit 95 % Sicherheit zwischen etwa 5 und 45 %); keine betraf die
Sicherheit. Bei so kleinen Stichproben ist das ein Hinweis, kein Beweis, dass die Fehler seltener geworden sind. Dass
jede neue Prüfung noch sprachliche Kleinigkeiten findet, ist bei Texten normal. Mit vereinzelten Ungenauigkeiten, vor
allem in Studienbeschreibungen, ist weiter zu rechnen. Die Kurzfassungen sind bewusst vorsichtig formuliert; viele
Studien in „Mehr Tiefe“ sind klein, und das steht dann dabei. Die Grenzen oben gelten genauso: Alle Prüfungen waren
KI-Durchgänge, und die Quellenprüfung stützte sich auf Abstracts und Kataloge.

Fehler gefunden? Bitte ein Issue mit der Frage-ID anlegen. Die App zeigt sie unter jeder Erklärung an
(z. B. `hund-leine-mc-007`), bei Artikeln steht die Artikel-ID am Ende. Noch einfacher: In der App „Kommentar oder
andere Meinung“ antippen und später gesammelt übertragen.
