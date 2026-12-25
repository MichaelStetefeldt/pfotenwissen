## Neu in 0.11.1

- **Lange Fragen:** Auch lange gesprochene Fragen werden jetzt ganz durchsucht, mit bis zu 40 statt 20 Suchwörtern. Bei
  noch längeren Aufzählungen zählen Anfang und Ende. Wird eine Spracheingabe länger als 300 Zeichen, endet sie am
  letzten ganzen Wort statt mitten in einem Wort.
- **„Woran erkenne ich …“:** Wörter wie „woran“ oder „worauf“ zählen nicht mehr als Suchwort. So stehen passende
  Artikel weiter vorn, etwa bei „Woran erkenne ich, dass mein Hund sich wohlfühlt?“.
- **Inhalte:** unverändert, die Pakete bleiben bei Version 2.

**Update von 0.11.0:** Die neue APK über die alte installieren, alles bleibt erhalten. Die Startseite kündigt diese
Version selbst an, solange „Täglich nach neuen Inhalten suchen“ eingeschaltet ist; sofort geht es über „Nach Updates
suchen“ in der Bibliothek.

## Seit 0.10 neu (Version 0.11.0)

- **Suche im Wissen:** Das Suchfeld oben auf der Wissen-Seite durchsucht Titel und ganzen Text aller Artikel. Es
  verzeiht fehlende Umlaute, andere Wortendungen und kleine Tippfehler und versteht auch ganze Sätze wie „Mein Hund
  zieht an der Leine, was kann ich tun?“. Treffer sind fett markiert. Steht ein Treffer in „Mehr Tiefe“, öffnet sich
  der Artikel damit aufgeklappt.
- **Spracheingabe:** Das Mikrofon im Suchfeld nutzt die Spracherkennung des Handys. Die App braucht dafür keine
  Mikrofon-Berechtigung und bittet um Erkennung ohne Internet. Ob doch Ton ins Internet geht, entscheidet dieser Dienst.
- **Name und Erfahrung für Rückmeldungen:** Vor dem ersten neuen Kommentar fragt die App einmal danach. Beides ist
  freiwillig: Der Name darf leer bleiben, „Ohne Angaben weiter“ überspringt alles. Die Angaben stehen nur in
  Kommentaren, die du überträgst – beim „Teilen“ oben im Text, im öffentlichen GitHub-Issue die Erfahrung, der Name
  aber nur mit Häkchen. Ändern lässt sich alles in den Einstellungen.
- **Hinweise auf der Startseite:** Unter „Lernrunde starten“ erscheint ein kurzer Hinweis, wenn Kommentare noch nicht
  übertragen sind, eine neue App-Version bereitliegt (mit Link zum Herunterladen) oder neue Inhalte in der Bibliothek
  warten. Installiert wird nur, was du antippst. „Später“ und „Ausblenden“ lassen die Hinweise verschwinden, bis es
  wieder etwas Neues gibt.
- **Immer die neueste Version:** Releases erscheinen ab jetzt als „neueste Version“, auch mit „Beta“ im Namen. Dieser
  Link führt immer zur Seite der neuesten Version, die APK liegt dort unter **Assets**:
  https://github.com/MichaelStetefeldt/pfotenwissen/releases/latest

**Update von 0.10:** Einfach die neue APK über die alte installieren. Fortschritt, Wochenziel und Kommentare bleiben
erhalten. Vor deinem nächsten neuen Kommentar fragt die App einmal nach Name und Erfahrung – „Ohne Angaben weiter“
genügt. Neuere Versionen kündigt die Startseite dann selbst an, solange „Täglich nach neuen Inhalten suchen“
eingeschaltet ist.

## Installieren

1. Die Datei `pfotenwissen-….apk` unten unter **Assets** auf dem Android-Handy herunterladen.
2. Antippen und installieren. Beim ersten Mal fragt Android, ob der Browser bzw. die Dateien-App Apps installieren
   darf („Unbekannte Apps installieren“) – einmal erlauben.
3. Für ein Update die neue APK genauso installieren. Der Lernfortschritt bleibt erhalten.

Voraussetzung: Android 8.0 oder neuer. Kein Konto, keine Werbung, funktioniert offline. Internet braucht die App nur,
um neue Fragenpakete zu laden und bei GitHub nach einer neuen App-Version zu fragen.

**Zu den Inhalten:** KI-gestützt erstellt und mehrfach gegengeprüft, aber noch nicht von einer zertifizierten
Hundetrainerin oder einem Hundetrainer. Bei den Artikeln ist mit vereinzelten Ungenauigkeiten zu rechnen, vor allem in
Studienbeschreibungen (Prüfbericht: `content/SPEC.md`, Abschnitt 7). Fehler bitte über „Kommentar oder andere Meinung“
in der App oder als Issue mit der Frage- bzw. Artikel-ID melden.

**Signatur:** siehe README, Abschnitt „Signieren“. APKs nur von dieser Release-Seite installieren.
