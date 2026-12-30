# 🐾 Pfotenwissen

Lern-App für **Hundeerziehung** auf Android: Multiple-Choice-Fragen mit Erklärungen, ein Fehlertraining nach dem
Karteikasten-Prinzip, Hintergrund-Artikel, Übungen zum Mitmachen und kurze, freiwillige Lernspiele. Funktioniert
komplett **offline**, ohne Konto, ohne Werbung, ohne Tracking. Neue Inhalte lassen sich aus dem Internet nachladen –
geprüft per Prüfsumme. Wann die App ins Internet geht und was dabei übertragen wird, steht unter
[Netzwerk und Datenschutz](#netzwerk-und-datenschutz).

<p>
  <img src="app/screenshots/01_lernen.png" width="200" alt="Startseite mit Wochenziel">
  <img src="app/screenshots/03_erklaerung.png" width="200" alt="Frage mit Erklärung">
  <img src="app/screenshots/13_kloetzchen.png" width="200" alt="Lernspiel Klötzchen-Regen">
  <img src="app/screenshots/16_fortschritt.png" width="200" alt="Fortschritt">
</p>

## Installieren

1. Unter [**Releases → neueste Version**](https://github.com/MichaelStetefeldt/pfotenwissen/releases/latest) die Datei
   `pfotenwissen-x.y.z.apk` auf das Handy laden.
2. Datei öffnen. Android fragt einmalig, ob der Browser bzw. Dateimanager Apps installieren darf – erlauben.
3. Updates: neue APK einfach darüber installieren. Der Lernfortschritt bleibt erhalten. Gibt es eine neue Version, sagt
   die Startseite Bescheid (solange „Täglich nach neuen Inhalten suchen“ eingeschaltet ist).

**Immer die neueste Version:** <https://github.com/MichaelStetefeldt/pfotenwissen/releases/latest> – diesen Link kannst
du dir merken oder weitergeben. Er führt zur Seite der neuesten Version, die APK liegt dort unter „Assets“. Ab Version
0.11 steht dort immer die höchste Version, auch mit „Beta“ im Namen.

Voraussetzung: Android 8.0 oder neuer.

## Was die App kann

- **Lernrunden** mit 5 Fragen (einstellbar: 5/10/15/20). Nach jeder Antwort: Erklärung, „Gut zu wissen“ und ggf. Quelle.
- **Fehlertraining** (Karteikasten): Falsch beantwortete Fragen kommen noch am selben Tag wieder, richtige wandern ein
  Fach weiter und kommen in wachsenden Abständen (2, 4, 8, 16 Tage). Wer eine Frage vor ihrem Termin noch einmal
  richtig beantwortet, übt zusätzlich – die Frage rückt dadurch aber nicht vor, sonst ginge der Abstand verloren.
- **Fokus**: Kapitel, Themen (z. B. „Rückruf“, „Leine“) und Schwierigkeit frei kombinieren.
- **Wochenziel** statt Tages-Serie, z. B. 4 von 7 Tagen. Ein Tag zählt ab 5 Fragen oder einem Lernspiel.
- **8 Lernspiele** (je etwa eine Minute), auf Wunsch als Pause nach einer Lernrunde angeboten.
- **5 Spiele zum Abschalten**, ohne Lernstoff und ohne Zeitdruck: Leinensalat, Patience, „Vorsicht, Häufchen!“,
  Leckerli 2048 und Langer Dackel. Ein angefangenes Spiel merkt sich die App. Mehr unter
  [Zum Abschalten](#zum-abschalten).
- **Wissen**: Hintergrund-Artikel zum Nachlesen, nach Kapiteln. Jeder mit „Das Wichtigste in Kürze“, Praxistipp und
  aufklappbarem „Mehr Tiefe“ (Studienlage, Hintergründe), Quellen und Gelesen-Häkchen; auf Wunsch vorgelesen.
  Unter passenden Erklärungen führt „Mehr dazu“ direkt zum Artikel. Wo Fachleute verschiedene Wege gehen, nennt der
  Artikel den derzeitigen Fachstandard: wer ihn so sieht und mit welchem Stand.
- **Suche im Wissen**: über Titel und ganzen Text aller Artikel, Treffer fett markiert. Sie verzeiht fehlende Umlaute,
  andere Wortendungen und kleine Tippfehler und versteht auch ganze Sätze. Sie kennt auch Alltagswörter: „Schwanz“
  findet die Artikel, in denen „Rute“ steht. Unter dem Suchfeld steht dann klein „auch gesucht: Rute“. Statt zu tippen
  geht auch Sprechen – über die Spracherkennung des Handys, ohne Mikrofon-Berechtigung für die App. Mehr unter
  [Suche im Wissen](#suche-im-wissen).
- **Üben**: 18 Übungspläne zum Mitmachen, Schritt für Schritt: 10 zu Signalen, etwa Sitz, Platz und Rückruf, 5 für
  den Alltag, etwa Alleinbleiben und Abtrocknen, und 3 für Welpen, etwa „Nach Aufregung zur Ruhe kommen“. Jeden
  Schritt hakst du ab, wenn er klappt. Die App liest die ganze Übung oder einen einzelnen Schritt vor. Mehr unter
  [Üben](#üben).
- **Quellen als Links**: Ein Schalter in den Einstellungen, anfangs aus. Ist er an, öffnen sich die Quellen unter
  Artikeln, Fragen und Übungen beim Antippen im Browser, meist bei doi.org oder auf amtlichen Seiten. Ist er aus, sind
  Quellen reiner Text, und die App geht dafür nie ins Internet.
- **Kommentare**: zu jeder Frage (auch zu einer bestimmten Antwort), zu jedem Artikel, zu jeder Übung und zur App. Sie
  bleiben auf dem Handy (und in der Android-Sicherung, falls eingeschaltet), lassen sich ändern und löschen und werden
  nur auf Knopfdruck übertragen – als vorausgefülltes GitHub-Issue oder über „Teilen“ (zum Beispiel per E-Mail). Mit
  dabei sind dann die Frage, der Artikel- oder Übungstitel, gegebenenfalls die gewählte Antwort und die Version von
  App und betroffenen Paketen. Vor dem ersten Kommentar fragt die App einmal nach Name und Erfahrung mit Hunden – beides
  freiwillig, nur für Rückmeldungen und in den Einstellungen änderbar. Der Name darf auch leer bleiben. Beim „Teilen“
  stehen die Angaben oben im Text; im öffentlichen GitHub-Issue steht die Erfahrung, der Name nur mit Häkchen. Die
  Startseite zeigt, wenn noch Kommentare nicht übertragen sind. Mehr unter
  [Rückmeldungen: Name und Erfahrung](#rückmeldungen-name-und-erfahrung).
- **Bibliothek**: installierte Pakete, Updates, eigene Quellen, Import einer Paketdatei. Die Karten nennen, wie viele
  Fragen, Spielinhalte, Artikel und Übungen ein Paket hat.
- **Hinweis auf Neues**: Gibt es eine neue App-Version oder neue Inhalte, zeigt die Startseite unter „Lernrunde starten“
  einen kurzen Hinweis – mit Link zum Herunterladen bzw. zur Bibliothek. „Später“ und „Ausblenden“ lassen ihn
  verschwinden, bis es wirklich etwas Neues gibt. Nach einer neuen App-Version fragt die App bei GitHub: höchstens
  einmal am Tag und bei „Nach Updates suchen“ – aber nur, solange „Täglich nach neuen Inhalten suchen“ eingeschaltet ist.
  Mehr unter [Hinweise auf der Startseite](#hinweise-auf-der-startseite).
- **Nennung**: In den Einstellungen unter „Über“ nennt die App die Hundetrainerin, von der Anregungen kamen. Der Knopf
  „Website öffnen“ öffnet ihre Website im Browser. Mehr unter [Inhalte](#inhalte).

## Warum so? Die Gestaltungsentscheidungen

| Entscheidung | Warum |
|---|---|
| Kurze Runden, sofortiges Feedback | Aufmerksamkeit ist eine knappe Ressource – besonders mit ADHS. Kleine, abgeschlossene Einheiten sind leichter anzufangen und zu beenden. |
| Abrufen statt Lesen | Sich aktiv zu erinnern (*Retrieval Practice*) festigt Wissen nachweislich besser als erneutes Lesen. Darum Quiz statt Lehrtext, mit Erklärung danach. |
| Karteikasten mit wachsenden Abständen | *Verteiltes Lernen* (Spacing) gehört zu den am besten belegten Lerntechniken. |
| „Weiß ich nicht“-Knopf | Ehrlich statt geraten: Die Frage kommt dann gezielt wieder, statt zufällig als „gewusst“ zu gelten. |
| Bernstein statt Rot bei Fehlern | Fehler gehören zum Lernen. Ein Alarm-Rot fühlt sich nach Versagen an; das hält eher vom Weitermachen ab. |
| Wochenziel statt Serie | Serien („Streaks“) erzeugen Druck – reißt die Serie, fühlt sich alles verloren an. Ein Wochenziel verzeiht einen schlechten Tag. |
| Keine Level, Abzeichen oder Punktekonto | Bewusst weggelassen: Motivation kommt aus sichtbarem Fortschritt und Abwechslung, nicht aus Sammelzwang. Die Spiele zeigen nur dein Ergebnis und was du bisher geschafft hast (z. B. „8 von 10“ oder „Entwirrt: 7“) – als Vergleich mit dir selbst. |
| Freiwillige Zwischenspiele | Abwechslung hilft, dranzubleiben. Das Angebot ist immer mit einem Tipp abzulehnen und lässt sich ganz abschalten. |
| Spiele zum Abschalten für sich | Manchmal soll es einfach nur ein Spiel sein. Diese Spiele stehen getrennt von den Lernspielen und zählen nicht für das Wochenziel: Es soll zeigen, wie oft du gelernt hast. Als Pause nach einer Lernrunde bietet die App sie nicht an, weil sie länger dauern können – aus der kurzen Pause würde leicht eine lange. |
| Vibration aus, „Bewegungen reduzieren“ möglich | Was den einen motiviert, lenkt die andere ab. Beides ist einstellbar; die Android-Einstellung „Animationen entfernen“ wird beachtet. |
| Artikel kurz, Tiefe zum Aufklappen | Wer neugierig ist, will das *Warum* – aber eine Textwand schreckt ab. Die Kurzfassung dauert ein bis zwei Minuten; wer mehr will, klappt „Mehr Tiefe“ auf. Vorlesen hilft, wenn Lesen gerade schwerfällt. |
| „Mehr dazu“ erst nach der Antwort | Erst abrufen, dann nachlesen: Der Artikel vertieft, was du gerade versucht hast zu beantworten. Vorher gelesen, wäre die Frage nur noch Wiedererkennen. |
| Suche verzeiht Fehler | Wer etwas nachschlägt, hat oft nur eine Frage im Kopf und tippt schnell. Darum findet die Suche auch „Rueckruf“, „Gewiter“ oder „Mein Hund zieht an der Leine, was kann ich tun?“. Füllwörter wie „mein“, „was“ oder „kann“ zählen nicht. |
| Spracheingabe über das Handy | Sprechen fällt manchmal leichter als Tippen. Die Spracherkennung des Handys nimmt selbst auf und gibt der App nur den erkannten Text. So braucht die App keine Mikrofon-Berechtigung und hört nie mit. |
| Hinweis statt Selbst-Update | Android aktualisiert Apps außerhalb eines App-Stores nicht von selbst. Statt sich mit einer zusätzlichen Berechtigung selbst zu installieren, zeigt die App nur einen Hinweis mit Link – installiert wird nur, was du antippst. |
| Hinweise unter „Lernrunde starten“ | Lernen kommt zuerst: Kein Hinweis verdrängt den Hauptknopf, und die Reihenfolge bleibt immer gleich. Neue App-Version und neue Inhalte können erst nach der Prüfung beim Start auftauchen. Dann erscheinen sie gemeinsam, sobald beide Abfragen fertig sind: So schiebt sich kein Hinweis über einen anderen, den du gerade antippen willst, und die Karten darunter rücken höchstens einmal. |
| Höchstens eine Prüfung am Tag, ohne Geräte- oder Nutzerkennung | Neues soll ankommen, ohne dass die App ständig ins Netz geht. Darum prüft sie höchstens einmal am Tag von selbst und schickt dabei nichts über dich mit. Ein Schalter stellt das ganz ab. |
| Kommentare offline, Übertragen von Hand | Deine Gedanken gehören dir: Die App sendet nichts von selbst. Du entscheidest, ob und wie – öffentlich als GitHub-Issue oder privat über „Teilen“. Eine feste E-Mail-Adresse in der App wäre für alle lesbar und zöge Spam an. |
| Name und Erfahrung freiwillig | Eine Rückmeldung lässt sich besser einordnen, wenn man weiß, ob sie von einer Einsteigerin oder von einem Trainer kommt. Pflicht wäre aber eine Hürde: Die App fragt nur einmal, der Name darf leer bleiben, und „Ohne Angaben weiter“ genügt. Bei GitHub steht der Name nur mit Häkchen, weil Issues öffentlich sind. |
| Verschiedene Trainingsansätze nebeneinander | Hundeschulen und Fachleute arbeiten unterschiedlich. Die Inhalte ordnen Sichtweisen zu, statt sie zu bewerten, und sagen, was Studien zeigen. Wo es einen derzeitigen Fachstandard gibt, steht dabei, wer ihn so sieht. Eigene Übungen und Praxistipps sind belohnungsbasiert. |
| Übungen zum Abhaken, ohne Sperre | Jeder Schritt außer dem letzten sagt, woran du merkst, dass es weitergehen kann. „Jetzt dran“ zeigt den ersten offenen Schritt, gesperrt ist aber keiner: Du entscheidest, was dein Hund schon kann. |
| Quellen-Links anfangs aus | Ein Link führt aus der App hinaus ins Internet. Darum entscheidest du mit einem Schalter, ob Quellen antippbar sind. Ausgeschaltet bleiben sie reiner Text. |
| Silbentrennung nur im Fließtext | Lange deutsche Wörter brechen auf schmalen Handys und mit großer Schrift sonst irgendwo und ohne Bindestrich um. Überschriften, Knöpfe und die Reiterleiste trennen nie; in der Reiterleiste wird die Schrift dafür kleiner. |

## Die Spiele

### Mit Lernstoff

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

### Zum Abschalten

| Spiel | Worum es geht | Spielregeln nach |
|---|---|---|
| 🐩 Leinensalat | 6, 10 oder 15 Hunde verschieben, bis sich keine Leine mehr mit einer anderen kreuzt | „Untangle“ von Simon Tatham |
| 🃏 Patience | Der Kartenklassiker mit sieben Spalten. Jedes Blatt kann aufgehen, und jeder Zug lässt sich zurücknehmen | „Klondike Solitaire for Android“ von qdiaps |
| 💩 Vorsicht, Häufchen! | Die Wiese absuchen; Zahlen verraten, wie viele Häufchen rundherum liegen. Hineintreten beendet nichts | „Minesweeper Multiplatform“ von Alex Barceló |
| 🍖 Leckerli 2048 | Gleiche Zahlen zusammenschieben, bis die 2048 daliegt | „compose-multiplatform-2048“ von Alex Lockwood |
| 🐕 Langer Dackel | Leckerlis sammeln und immer länger werden, Schritt für Schritt oder gemütlich von selbst | „CompoSnake“ von Arkadii Ivanov |

**Warum diese fünf?** Gesucht waren freie Spiele, die offline, ohne Zeitdruck und mit einer Hand gehen. Übernommen ist
jeweils die Spiellogik. Oberfläche, Zeichnungen und Texte sind neu, fremde Bilder oder Klänge sind nicht dabei. Alle
Vorlagen stehen unter der MIT-Lizenz; die Urhebervermerke stehen in
[`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) und in der App unter „Einstellungen“, „Über“, „Lizenztexte anzeigen“.
Spiele unter der GPL kamen nicht infrage: Dann müsste die ganze App unter der GPL stehen.

### Ein neues Spiel einbauen

Die Spiele sind Module. Ein neues Lernspiel braucht drei Schritte:

1. Im Paket `app/src/main/java/.../games/<name>/` ein `object` anlegen, das `MiniGame` implementiert
   (`id`, `title`, `emoji`, `tagline`, `howTo`, `kind`, `minItems`, `calm` und die Composable `Play`).
2. Für die Inhalte eine der vorhandenen Arten nutzen (`truefalse`, `pairs`, `categorize`, `sequences`, `scenarios`) –
   dann funktioniert das Spiel sofort mit allen Paketen.
3. Das Objekt in `MiniGames.all` eintragen (`games/MiniGame.kt`).

Laden der Inhalte, Einführung, Ergebnis, Bestwerte und Wochenziel übernimmt die App. Die Spielregeln am besten als
eigene Klasse ohne UI schreiben (wie `MemoryBoard` oder `BlocksState`), dann lassen sie sich einfach testen
(`GameLogicTest`).

Ein Spiel zum Abschalten implementiert `RelaxGame` in einem Paket unter `games/relax/` und kommt in `RelaxGames.all`
(`games/relax/RelaxGame.kt`). Startseite, Schwierigkeitsgrade, Weiterspielen und Ergebnis übernimmt die App; Steuerkreuz,
Wischen und die Anordnung hoch und quer liefert `RelaxKit.kt`. Steckt fremder Code darin, gehört sein Urhebervermerk in
`THIRD_PARTY_NOTICES.md`; `RelaxGamesTest` prüft, dass er da ist.

## Suche im Wissen

<p>
  <img src="app/screenshots/24_wissen_suche.png" width="200" alt="Wissen-Seite mit Suche und Treffern">
</p>

Das Suchfeld steht oben auf der Wissen-Seite. Gesucht wird im ganzen Artikel, vom Titel bis „Mehr Tiefe“ – nur die
Quellenangaben nicht.

- **Verzeiht Fehler:** Umlaute dürfen fehlen („Rueckruf“), Wortendungen sind egal („Welpe“ findet auch „Welpen“), und
  kleine Tippfehler erkennt die Suche („Gewiter“).
- **Versteht Sätze:** „Mein Hund zieht an der Leine, was kann ich tun?“ findet die Artikel zum Leineziehen. Füllwörter
  wie „mein“, „was“ oder „kann“ zählen nicht.
- **Zerlegt Wörter:** „Silvesterangst“ steht in keinem Artikel – die Suche findet trotzdem den Artikel zu Geräuschangst
  und Silvester. Auch getrennt Geschriebenes passt: „Maul Korb“ findet „Maulkorb“.
- **Kennt Alltagswörter:** „Schwanz“ steht in keinem Artikel, die Suche findet trotzdem die Artikel mit „Rute“. Dafür
  bringen die Pakete Gruppen gleichbedeutender Wörter mit (Synonymgruppen). Hat die Suche so ein Wort dazugenommen,
  steht unter dem Suchfeld klein „auch gesucht: Rute“. Wertende Begriffe verschiedener Trainingsschulen setzt sie nicht
  gleich. Ein Alltagswort wie „Kommando“ führt höchstens in eine Richtung zum Begriff der App, hier „Signal“.
- **Ergebnis:** Oben steht, wie viele Treffer es gibt. Jede Karte zeigt Kapitel, Titel und den passendsten Satz, die
  Treffer fett. Artikel mit den meisten Suchwörtern stehen oben. Steht der Satz in „Mehr Tiefe“, sagt die Karte das,
  und der Artikel öffnet sich mit aufgeklapptem „Mehr Tiefe“.
- **Nichts gefunden?** Dann hilft meist ein anderes oder kürzeres Wort. „Zurück“ löscht zuerst die Suche.

**Spracheingabe:** Das Mikrofon im Suchfeld öffnet die Spracherkennung des Handys. Sie nimmt selbst auf und gibt der App
nur den erkannten Text – deshalb braucht Pfotenwissen keine Mikrofon-Berechtigung. Ob dabei Ton ins Internet geht,
entscheidet dieser Dienst; die App bittet ihn um Erkennung ohne Internet. Hat das Handy keine Spracherkennung, gibt es
kein Mikrofon.

## Üben

<p>
  <img src="app/screenshots/28_ueben.png" width="200" alt="Reiter „Üben“ mit Übungen nach Kapiteln und dem Stand je Übung">
  <img src="app/screenshots/29_uebung.png" width="200" alt="Übung „Platz“ mit Ziel, Abgrenzung, Erwartung, Sicherheit und dem ersten Schritt">
  <img src="app/screenshots/29_uebung_dunkel.png" width="200" alt="Schritte einer Übung mit Häkchen und „Jetzt dran“ im dunklen Design">
</p>

Der Reiter „Üben“ steht zwischen „Wissen“ und „Spiele“. Er zeigt die Übungen nach Kapiteln, jede mit ihrem Ziel und
deinem Stand, etwa „2 von 4 Schritten“. Die Pläne hat Pfotenwissen selbst zusammengestellt und mit Fachliteratur
abgeglichen. Fachlich gegengelesen sind sie noch nicht.

- **Aufbau:** Ziel, Abgrenzung (etwa „Platz“ gegenüber „Decke“), realistische Erwartung, Sicherheitshinweise, die
  Schritte, Regeln und andere Wege mit ihren Vor- und Nachteilen. „Grundlage: …“ sagt, wie gut die Übung belegt ist,
  etwa „vor allem Praxiswissen“. Darunter stehen passende Artikel und die Quellen.
- **Abhaken:** Jeder Schritt außer dem letzten sagt, wann es weitergeht („Weiter, wenn …“). Klappt ein Schritt, hakst
  du ihn ab; die App speichert das sofort. „Jetzt dran“ markiert den ersten offenen Schritt. Gesperrt ist keiner, du
  kannst in jeder Reihenfolge abhaken.
- **Vorlesen:** Der Knopf oben liest die ganze Übung vor, der Knopf neben einem Schritt nur diesen Schritt. Das hilft,
  wenn beim Training die Hände voll sind. Solange eine Übung offen ist, bleibt der Bildschirm an.
- **Zurücksetzen:** „Übung zurücksetzen“ entfernt die Häkchen dieser einen Übung. „Lernfortschritt zurücksetzen“ in
  den Einstellungen entfernt alle Häkchen mit. Ein Update der Inhalte lässt sie stehen.
- **Kommentare** gibt es zu jeder Übung, wie zu Fragen und Artikeln.
- **Wochenziel:** Üben zählt nicht dafür.

Die Reiterleiste hat jetzt sechs Reiter: Lernen · Wissen · Üben · Spiele · Fortschritt · Bibliothek. Auf schmalen
Handys und mit großer Schrift werden die Beschriftungen kleiner, statt mitten im Wort umzubrechen.

<p>
  <img src="app/screenshots/33_reiterleiste.png" width="320" alt="Reiterleiste mit sechs Reitern auf einem schmalen Handy">
  <img src="app/screenshots/33_reiterleiste_grosse_schrift.png" width="320" alt="Dieselbe Reiterleiste mit großer Schrift">
</p>

## Rückmeldungen: Name und Erfahrung

<p>
  <img src="app/screenshots/25_name_und_erfahrung.png" width="200" alt="Frage nach Name und Erfahrung vor dem ersten Kommentar">
  <img src="app/screenshots/23_kommentare.png" width="200" alt="Meine Kommentare mit Häkchen für den Namen">
</p>

Vor dem ersten neuen Kommentar fragt die App einmal nach deinem Namen und deiner Erfahrung mit Hunden – egal ob zu
einer Frage, einem Artikel, einer Übung oder zur App.

- **Freiwillig:** Der Name darf leer bleiben. Wenn du einen angeben magst, genügt ein Vorname oder Spitzname.
  „Ohne Angaben weiter“ überspringt beides. Danach fragt die App nie wieder von selbst.
- **Erfahrung:** Keine Angabe · Einsteigerin oder Einsteiger · Erfahren · Profi · Trainerin, Trainer oder Fachperson.
  Sie hilft nur, Rückmeldungen einzuordnen, und ändert sonst nichts in der App.
- **Wo die Angaben stehen:** nur in Kommentaren, die du überträgst. Beim „Teilen“ stehen sie immer oben im Text
  („Von: …“, „Erfahrung: …“) – an wen der Text geht, wählst du selbst. Im GitHub-Issue steht die Erfahrung, falls
  angegeben. Den Namen nennt die App dort nur, wenn du das Häkchen dafür setzt („Meinen Namen … im Issue nennen“). Es
  ist anfangs aus, denn Issues sind öffentlich. Das Issue selbst erscheint immer unter deinem GitHub-Konto, auch ohne
  Häkchen.
- **Ändern:** in den Einstellungen unter „Name und Erfahrung für Rückmeldungen“.

## Hinweise auf der Startseite

<p>
  <img src="app/screenshots/27_lernen_hinweise.png" width="200" alt="Startseite mit drei Hinweisen unter „Lernrunde starten“">
</p>

Unter „Lernrunde starten“ stehen bei Bedarf bis zu drei Hinweise, immer in dieser Reihenfolge:

1. **Kommentare, die noch nicht übertragen sind** – mit „Meine Kommentare übertragen“. Ohne solche Kommentare gibt es
   keinen Hinweis.
2. **Neue App-Version** – „Herunterladen“ öffnet die Release-Seite im Browser; installiert wird nur, was du dort
   antippst. „Später“ blendet genau diese Version aus, jede andere erscheint wieder. Denselben Hinweis zeigt auch die
   Bibliothek unter „Neue Inhalte und Updates“.
3. **Neue Inhalte** – ein neues Paket oder ein Update in der Bibliothek, mit „Ansehen“ und „Ausblenden“. Ausgeblendet
   bleibt es, bis eine höhere Version kommt. Ein Paket, das du selbst entfernt hast, gilt danach nicht gleich als neu.
   Dieser Hinweis gilt, solange die App läuft: Nach einem Neustart kommt er mit der nächsten Prüfung wieder (der
   täglichen oder einer von Hand), falls du ihn nicht ausgeblendet hast.

Neue App-Version und neue Inhalte können erst nach der Prüfung beim Start auftauchen. Die Startseite zeigt sie dann
gemeinsam, sobald beide Abfragen fertig sind – so schiebt sich kein Hinweis über einen anderen. Was die App schon vorher
wusste, steht sofort da. Von selbst sucht die App nur, solange „Täglich nach neuen Inhalten suchen“ eingeschaltet ist.

## Netzwerk und Datenschutz

Pfotenwissen braucht kein Konto, zeigt keine Werbung und hat kein Tracking. Lernen, Spiele, Artikel, Suche und Übungen
funktionieren offline. Ins Internet geht die App nur in diesen Fällen:

| Was | Wann | Wohin |
|---|---|---|
| Paketliste (`index.json`, wenige KB) | von selbst höchstens einmal am Tag beim Start, solange „Täglich nach neuen Inhalten suchen“ an ist; außerdem bei „Nach Updates suchen“ in der Bibliothek und beim Hinzufügen einer eigenen Quelle | `raw.githubusercontent.com`, dazu eigene Quellen, falls du welche hinzugefügt hast |
| Neueste App-Version | nur solange dieser Schalter an ist: höchstens einmal am Tag beim Start und bei „Nach Updates suchen“ | `api.github.com` |
| Ein Paket | nur wenn du es in der Bibliothek installierst oder aktualisierst | die Quelle des Pakets, meist `raw.githubusercontent.com` |
| Release- oder Projektseite | nur wenn du „Herunterladen“ oder „Projekt auf GitHub öffnen“ antippst – im Browser | `github.com` |
| Quellen-Links | nur wenn „Quellen als Links“ eingeschaltet ist (anfangs aus) und du einen Link antippst – im Browser | meist `doi.org` (von dort weiter zur Seite des Verlags), sonst Seiten von Behörden und Fachgesellschaften |
| Website der Trainerin | nur wenn du unter „Über“ in den Einstellungen „Website öffnen“ antippst – im Browser | ihre Website |
| Kommentare | nur auf Knopfdruck: als GitHub-Issue im Browser oder über „Teilen“ an eine App deiner Wahl | `github.com` oder wohin du teilst |

- **Was GitHub bei Paketliste und App-Version sieht:** wie bei jedem Abruf im Internet deine IP-Adresse, dazu an der
  Kennung der App (User-Agent) die App-Version. Mitgeschickt wird nichts über dich – kein Konto, keine Gerätekennung,
  kein Lernstand, keine Kommentare.
- **Schalter aus:** Dann geht die App nie von selbst ins Internet. Nach einer neuen App-Version fragt sie dann gar
  nicht, auch nicht von Hand. Die Paketliste lädt sie nur, wenn du in der Bibliothek „Nach Updates suchen“ antippst
  oder eine Quelle hinzufügst.
- **Links:** Quellen-Links und Websites öffnet die App nie von selbst, nur auf Tippen, und dann im Browser. Ist „Quellen
  als Links“ aus, ist an den Quellen nichts antippbar. Neben jedem Quellen-Link steht sein Host, etwa „doi.org“. Diese
  Links und die unter „Über“ prüft die App vor dem Öffnen noch einmal: nur `https://`, keine IP-Adresse, kein
  `localhost`. Gibt es keinen Browser, zeigt sie die Adresse zum Kopieren.
- **Spracheingabe und Vorlesen** übernehmen Spracherkennung und Sprachausgabe des Handys. Ob diese Dienste dafür das
  Internet nutzen, hängt von ihnen und ihren Einstellungen ab. Für die Spracheingabe bittet die App um Erkennung ohne
  Internet.
- **Name und Erfahrung** liegen wie alle Einstellungen auf dem Handy (und in der Android-Sicherung, falls
  eingeschaltet). Hinaus gehen sie nur in Kommentaren, die du überträgst.

## Inhalte

Mitgeliefert (offline ab dem ersten Start): **Hundeerziehung – Grundwissen** mit 359 Fragen, 298 Spielinhalten,
90 Hintergrund-Artikeln und 18 Übungen in zehn Kapiteln: So lernen Hunde · Belohnung, Timing & Marker · Signale &
Grundgehorsam · Leine & Spaziergang · Welpen & Junghunde · Körpersprache & Kommunikation · Stress, Angst &
Wohlbefinden · Alltag & Zusammenleben · Problemverhalten verstehen · Trainingsansätze. Dazu kommen Links für 283 der
323 Quellenangaben.

Online in der Bibliothek: **Mythen & Faktencheck** (34 Fragen, 26 Spielinhalte, 8 Artikel, Links für 35 der 38
Quellenangaben) – auch als Beispiel dafür, wie Updates und neue Pakete ankommen.

Beide Pakete sind in Version 3. Für die Suche bringen sie zusammen 147 Synonymgruppen mit. Auch ältere App-Versionen
laden die Pakete: 0.10 und 0.11 ohne Übungen, Synonymgruppen und Quellen-Links, 0.9 zusätzlich ohne Artikel. Die
Übungen gibt es erst ab 0.12. Steigst du danach auf 0.12 um, lädt die App das mitgelieferte Grundwissen beim ersten
Start vollständig neu. Hat die ältere App ein Paket aus der Bibliothek schon in Version 3 geladen, bietet 0.12 dafür
eine „Ergänzung“ an. Mehr dazu in [`content/README.md`](content/README.md#ältere-app-versionen).

**So sind die Inhalte entstanden – und wo die Grenzen liegen:** Die Inhalte sind KI-gestützt nach einer festen
Vorgabe entstanden ([`content/SPEC.md`](content/SPEC.md)). Sie stellen verschiedene Trainingsansätze nebeneinander und
sagen, was Studien dazu zeigen. Wo es einen derzeitigen Fachstandard gibt, steht dabei, wer ihn so sieht und mit
welchem Stand. Eigene Übungen und Praxistipps sind belohnungsbasiert. Wo die Forschung uneinig ist, steht das dabei.

Für Version 1 und 2 gilt: Unabhängige KI-Prüfdurchgänge haben jeden Inhalt mindestens zweimal geprüft und jede
Korrektur gegengeprüft. Außerdem wurden Dopplungen und Widersprüche zwischen den Kapiteln bereinigt, alle
Quellenangaben recherchiert und Ratehilfen beseitigt. In einer abschließenden Zufallsstichprobe von 80 Inhalten war
keine Lösung falsch; 2 Erklärungen waren zu einseitig oder zu absolut und wurden korrigiert. Die 60 Artikel (seit
Version 2 der Pakete) wurden genauso geprüft. Weil in ihrer Abnahme-Stichprobe noch jeder vierte eine Korrektur
brauchte, bekamen danach alle eine Schlussprüfung und eine gezielte Runde für Kurzfassungen und Studienangaben. Dabei
zeigte sich: In vielen Kurzfassungen fehlte der Hinweis, wann fachliche Hilfe nötig ist – er stand nur in „Mehr
Tiefe“. In einer zweiten Stichprobe danach hatten 2 von 12 Artikeln noch eine inhaltliche Ungenauigkeit, keine davon
sicherheitsrelevant. Version 3 stellt die Inhalte auf „Sichtweisen statt Belehrung“ um (Abschnitt 1.2 der Vorgabe)
und bringt Neues: das Kapitel „Trainingsansätze“, weitere Artikel, darunter neun rund um Beißen und Kauen, die
Übungen, die Synonymgruppen und die Quellen-Links. Auch diese Inhalte haben mehrere unabhängige KI-Prüfdurchgänge
durchlaufen. Wie genau geprüft wurde und was das aussagt:
[`content/SPEC.md`, Abschnitt 7](content/SPEC.md#7-so-wurden-die-mitgelieferten-inhalte-geprüft).

**Von einer Fachperson gegengelesen sind die Inhalte noch nicht, auch die Übungen nicht.** Unter „Über“ nennt die
App die Hundetrainerin, von der Anregungen kamen. Gleich danach steht: „Die App stellt mehrere Trainingsansätze
nebeneinander; nicht jede Aussage gibt ihre Meinung wieder.“ Wer einen Fehler findet: in der App „Kommentar oder
andere Meinung“ antippen und später gesammelt übertragen, oder ein Issue mit der Frage-, Artikel- oder Übungs-ID
anlegen – die App zeigt sie unter jeder Erklärung und am Ende jedes Artikels und jeder Übung.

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
  Wochenziel, Fokus, Suche, Versionsvergleich. Schnell testbar auf der JVM.
- `app/` – Android-App: Jetpack Compose (Material 3), Room-Datenbank, Download und Import, Spiele.
- `content/` – die Inhaltspakete, `index.json` und `retired.json` (ausgemusterte IDs).

Die GitHub Action baut bei jedem Push auf `main` und bei Pull Requests, führt alle Tests aus und legt die APK als
Artefakt ab. Für ein Tag `v*` (etwa `v1.0.0` oder `v1.0.0-beta.1`) erstellt sie zusätzlich ein Release mit der APK. Auch
Beta-Tags werden nicht als Vorabversion markiert, denn GitHub überspringt Vorabversionen bei `…/releases/latest`: Dieser
Link (oben unter „Installieren“) und die Abfrage der App über die GitHub-API sollen immer die neueste Version finden.
Als neueste Version markiert die Action nur das höchste Tag; ein erneuter Lauf für ein älteres Tag ändert daran nichts.

## Signieren – und warum der Schlüssel im Repo liegt

Android installiert ein Update nur, wenn es mit demselben Schlüssel signiert ist wie die installierte App.
Zurzeit signiert der Build mit einem **öffentlichen Schlüssel** aus `keystore/debug.keystore`.

- **Pro:** Einfach. Jede Build-Umgebung (CI, eigener Rechner) signiert gleich, ihre APKs können sich also gegenseitig
  aktualisieren. Es gibt kein Geheimnis, das verloren gehen kann. Einschränkung: Android lehnt ein Update mit
  kleinerer Versionsnummer ab. Ein lokaler Build hat `versionCode` 1, CI-Builds die Laufnummer. Über eine Version
  aus den Releases also lokal mit höherer Nummer bauen: `./gradlew :app:assembleDebug -PversionCode=1000`. Ein lokaler
  Build heißt „dev-local“ und fragt GitHub nicht nach einer neuen App-Version; um das auszuprobieren, eine kleine
  Versionsnummer mitgeben, etwa `-PversionName=0.0.1`.
- **Contra:** Da der Schlüssel öffentlich ist, könnte jemand eine manipulierte APK bauen, die sich als Update ausgibt.
  Sie könnte dann alles lesen, was die App gespeichert hat: Lernfortschritt und deine Kommentare. Darum: APKs nur von
  der Release-Seite dieses Repositorys installieren – und auf einen privaten Schlüssel wechseln, bevor viele Menschen
  die App nutzen.

Wechsel auf einen **privaten Schlüssel**: Keystore erzeugen und in den Repository-Secrets hinterlegen:
`PFOTEN_KEYSTORE_B64` (Keystore als Base64), `PFOTEN_KEYSTORE_PASSWORD`, `PFOTEN_KEY_ALIAS`, `PFOTEN_KEY_PASSWORD`.
Die Action nutzt ihn dann automatisch. Achtung: Ein Schlüsselwechsel erfordert einmal Deinstallieren und
Neuinstallieren – dabei geht der Lernfortschritt verloren. Also am besten früh entscheiden.

## Lizenz

Zwei Lizenzen für das Eigene, weil Code und Texte unterschiedliche Bedürfnisse haben:

| Was | Lizenz | Datei |
|---|---|---|
| Quellcode (App, `core/`, `tools/`, Build-Dateien) | **MIT** | [`LICENSE`](LICENSE) |
| Inhalte: Fragen, Erklärungen, Spielinhalte, Artikel und Übungen (`content/`) | **CC BY-SA 4.0** | [`content/LICENSE`](content/LICENSE) |
| Fremdes: Vorlagen der Spiele „Zum Abschalten“, Bibliotheken | **MIT** und **Apache 2.0** ihrer Urheber | [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) |

**Warum nicht alles unter Creative Commons?** Creative Commons rät selbst davon ab, CC-Lizenzen für Software zu
verwenden: Sie regeln weder die Weitergabe des Quellcodes noch Patente und passen schlecht zu den üblichen
Software-Lizenzen. MIT ist kurz, verbreitet und mit allem kompatibel, was die App nutzt (AndroidX, Kotlin und
kotlinx stehen unter der Apache-Lizenz 2.0).

**Was CC BY-SA 4.0 für die Inhalte bedeutet:** Alle dürfen die Inhalte kopieren, verändern und weitergeben, auch
kommerziell (zum Beispiel eine Hundeschule für ihre Kurse). Bedingungen: den Ursprung nennen und Bearbeitungen
wieder unter derselben Lizenz freigeben. So bleiben Verbesserungen für alle nutzbar. Vorschlag für die Nennung:
*„Pfotenwissen-Inhalte, github.com/MichaelStetefeldt/pfotenwissen, CC BY-SA 4.0“*.

- **Pro:** Wissen bleibt frei, niemand kann eine verbesserte Fassung exklusiv machen.
- **Contra:** Wer die Inhalte in eigenes, nicht frei lizenziertes Material einbauen will, darf das mit Bearbeitungen
  nicht. Dafür bräuchte es CC BY (ohne „SA“). Für künftige Versionen lässt sich das noch ändern, solange es nur einen
  Rechteinhaber gibt; bereits veröffentlichte Fassungen bleiben unter CC BY-SA.

**Eine ehrliche Einschränkung:** Die Inhalte sind KI-gestützt entstanden. Nach deutschem Recht schützt das
Urheberrecht nur „persönliche geistige Schöpfungen“ eines Menschen (§ 2 Abs. 2 UrhG). Rein maschinell erzeugte Texte
sind deshalb nach herrschender Meinung gar nicht geschützt. Dann läuft die Lizenz für diese Teile ins Leere – sie
schadet aber nicht: Sie gilt überall dort, wo doch Rechte bestehen (menschliche Auswahl und Überarbeitung, ggf. das
Datenbankrecht nach § 87a UrhG, das CC 4.0 ausdrücklich mit abdeckt), und sie zeigt klar, wie die Inhalte genutzt
werden sollen. Das ist eine Einordnung, keine Rechtsberatung.
