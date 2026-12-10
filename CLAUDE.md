# Flotte Sohle

Liste der Tanzveranstaltungen in der Region. Ein Crawler liest die Websites der Locations, Administratoren können Termine
manuell korrigieren. Java 11, Maven, Minimal-J Framework. Gleichzeitig Beispielanwendung für Minimal-J, siehe
`doc/dev_guide.adoc`.

## Build & Start

```bash
# Bauen (inkl. Tests)
mvn clean install

# Nur Tests
mvn test
mvn test -Dtest=ClosingTest
mvn test -Dtest=ClosingTest#testClosing

# Starten (Web)
mvn exec:java -Dexec.mainClass="ch.flottesohle.FlotteSohle"
```

### Wichtige JVM Properties

| Property | Beschreibung |
|---|---|
| `MjDevMode=true` | Dev-Modus: erstellt automatisch Benutzer "Dev" / Passwort "1234" |
| `MjConfig=<datei>` | Konfigurationsdatei wählen |
| `MjFrontendPort=8080` | Port des Webservers |

## Versionen

Semantic Versioning `MAJOR.MINOR.PATCH`, während der Entwicklung `-SNAPSHOT`. Die Version steht in `pom.xml`
(`<version>`). Regeln, die `check-versions.sh` prüft (läuft als git hook und in der CI):

- Keine Version-Ranges (`[...]`, `(...)`) bei Abhängigkeiten. Ranges lösen je nach Inhalt von `~/.m2` und den
  Repositories verschieden auf und machen Builds nicht reproduzierbar. Immer exakte Versionen angeben.

Releases enthalten keine `-SNAPSHOT`-Versionen, auch nicht transitiv. Nächste Entwicklungsversion nach einem Release
ist immer die nächste geplante, z.B. nach `1.8.1` kommt `1.8.2-SNAPSHOT` oder `1.9.0-SNAPSHOT`.

## Git Hooks & CI

- Hooks liegen eingecheckt in `.githooks/`. Aktivieren einmal pro Klon: `git config core.hooksPath .githooks`
- `pre-commit`: `check-versions.sh` (Versionsregeln)
- `pre-push`: `check-versions.sh --pre-push` (gleiche Prüfung; zusätzlich für Nachbar-Repositories, sofern konfiguriert)
- Bewusst übergehen: `git commit --no-verify` / `git push --no-verify`
- GitHub Actions: `.github/workflows/java-build.yaml` prüft die Versionen und baut das Projekt mit Maven.

## Tests

Tests stehen unter `src/test/java` (JUnit 5). Die öffentlichen HTML-Seiten werden mit HtmlUnit gegen die im Dev-Modus
gestartete Anwendung getestet (Beispiel: `PartnerMenuTest`). Crawler-Tests (`backend/provider/*CrawlerTest`) lesen die Websites der
Veranstalter; sie können bei Änderungen dort fehlschlagen, ohne dass der Code falsch ist.

## Projektstruktur

```
src/main/java/ch/flottesohle/
  FlotteSohle.java           # Haupt-Einstiegspunkt, WebApplication
  FlotteSohleAuthentication.java, FlotteSohleRoles.java, FlotteSohleInitTransaction.java
  model/                     # Domain-Modelle (DanceEvent, Location, DeeJay, ...)
  backend/                   # Business-Logik (Transactions, Import-Jobs, Repository)
  backend/provider/          # Crawler und Importer pro Veranstalter (inactive/ ist abgeschaltet)
  frontend/                  # UI-Komponenten (Form, Editor, TablePage)
src/main/resources/          # Ressourcen, Templates
src/test/java/ch/flottesohle/ # Tests
doc/                         # dev_guide.adoc (Dokumentation der Minimal-J Konzepte), links.txt
```

## Minimal-J Framework — Kernkonzepte

Minimal-J erzwingt eine strikte Schichtenarchitektur: Model, Transaction (Backend), Frontend (UI). Die Konzepte sind in
`doc/dev_guide.adoc` ausführlich erklärt.

### Modelle (`model/`)
Einfache POJOs mit **öffentlichen Feldern** (keine Getter/Setter):

```java
public class DanceEvent {
	public static final DanceEvent $ = Keys.of(DanceEvent.class);

	public Object id;

	@NotEmpty
	public EventStatus status;
}
```

- Jede Modellklasse braucht eine statische `$`-Referenz: `public static final X $ = Keys.of(X.class);`
  Sie wird in Formularen, Spalten und Abfragen verwendet (`$.feld()`).
- Hauptentitäten haben eine `id`. Abhängige Entitäten ohne eigene `id` verwenden die id ihrer Hauptentität.
- `String`-Felder **müssen** `@Size` haben.
- Ganzzahlen als `Integer` (mit `@NotEmpty`, falls Pflicht), keine `int`.
- Annotations wie `@NotEmpty`, `@Width`, `@Size` direkt auf den Feldern. `@Comment` beschreibt die technische Funktion einer Klasse.
- Einbettbare Klassen ohne `id` (z.B. `Location.Closing`) können `public final` deklariert werden.
- Enums (`EventStatus`) sind Werte, keine Lookup-Daten.
- Abgeleitete Werte (z.B. Wochentag) werden per Methode berechnet und nicht persistiert.

### Transaktionen (`backend/`)
Business-Logik als `Transaction<T>`, ausgeführt mit `Backend.execute(new MyTransaction(...))`:

```java
public record CreateSomethingTransaction(String name) implements Transaction<Integer> {
	@Override
	public Integer execute() { ... }
}
```

- Zugriff auf Daten über `repository()`: `read`, `insert`, `update`, Abfragen mit `By.field(...)`, `By.ALL`.
- Autorisierung: `@Role` auf `Transaction` oder `Page`; Laufzeitprüfung über `Subject.hasRole(...)`.
- Crawler und Import-Jobs (`DanceEventImportJob`, `provider/*`) laufen als Transactions bzw. über Quartz.

### UI (`frontend/`)
UI wird programmatisch definiert, kein XML, kein Templating:
- `Form<T>`: Felder per `$`-Referenz, z.B. `form.line($.number, $.date)`.
- `TablePage<T>`: Tabellenansicht.
- `Editor<T>`: Bearbeitung, überschreibt `createForm()`, `save()`, `load()`.
- `Page`: schwere Arbeit in `getContent()` auslagern, nicht im Konstruktor.

### Schema-Migration
Beim Start gleicht Minimal-J das Schema mit dem Modell ab (`SchemaPreparation`: `create` bei leerer DB, sonst `update`).
Datenmigrationen nur unter `if (schemaPreparation == SchemaPreparation.update)`. Die Schema-Vorbereitung läuft im
Konstruktor des Repositories, das Backend existiert dort noch nicht. Migrations-Transactions bekommen das Repository
deshalb im Konstruktor mitgegeben.

## Namenskonventionen

- Package `ch.flottesohle...`, Klassen mit sprechenden Namen.
- Einrückung: **Tabs**.
- Felder: direkter Zugriff, keine Getter/Setter (Minimal-J Konvention).
- Kommentare und Log-Meldungen: **Deutsch**.
- Crawler und Importer pro Veranstalter heissen `<Name>Crawler`, `<Name>Import` oder `<Name>Rule`.

## Line Endings

Das Repository verwendet für Textdateien LF. `.gitattributes` im Repository-Root erzwingt `* text=auto eol=lf`,
Binärformate (`*.jar`, `*.class`, ...) bleiben unverändert.

Achtung: Im Repository liegen noch CRLF-Dateien. Sie lassen sich mit `git add --renormalize .` in einem eigenen Commit
auf LF bringen. Nicht zusammen mit fachlichen Änderungen committen.
