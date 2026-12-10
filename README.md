# ttreasurysvkg

Team Treasury System für kleine Fußballmannschaften.

## Überblick

Dieses Projekt ist eine Webanwendung zur Verwaltung von Mannschaftsfinanzen, Teammitgliedern, Trainern, Trikotsätzen und Turnierplanung. Die Anwendung ist mit Spring Boot umgesetzt und bietet eine einfache Oberfläche für organisatorische Aufgaben im Vereinsalltag.

## Hauptfunktionen

- Verwaltung von Benutzerkonten und Rollen
- Verwaltung von Konten und Transaktionen der Mannschaftskasse
- Teamverwaltung mit Mitgliederlisten
- Verwaltung von Trainern und Trainingszeiten
- Erstellung und Pflege von Trikotsätzen
- Turnierplanung und Turnier-Übersichten
- Import und Export von Daten wie CSV, Excel und PDF
- Upload von Bildern und anderen Dateien

## Rollen und Berechtigungen

### Admin
- Verwalten von Nutzern und Rollen
- Zuweisen von Berechtigungen für andere Nutzer

### Kassenwart
- Zugriff auf allgemeine Verwaltung und Mannschaftskasse
- Verwaltung von Transaktionen und Konten
- Bei der Registrierung wird automatisch eine eindeutige Kontonummer erzeugt

### Trainer
- Zugriff auf Trikotsätze, Teamübersicht, Turnierplanung und Trainingsmeldungen

## Technischer Stack

- Java 21
- Spring Boot 4.2.0
- Spring MVC und Thymeleaf
- Spring Security
- Spring Data JPA
- Apache Derby 10.17.1 als eingebettete Datenbank
- iText 9.8.1 für PDF-Erzeugung
- Apache POI 6.0.0 für Excel-Operationen
- Thumbnailator für Bildverarbeitung

## Voraussetzungen

- JDK 21 oder höher
- Maven oder die mitgelieferte Maven-Wrapper-Datei

## Ausführen der Anwendung

Mit Maven Wrapper:

```bash
./mvnw spring-boot:run
```

Oder im gebauten Zustand:

```bash
./mvnw clean package
java -jar target/ttreasurysvkg-3.0.0.jar
```

Unter Windows verwenden Sie den Befehls-Wrapper `mvnw.cmd`:

```powershell
.\mvnw.cmd spring-boot:run
```

Nach dem Start ist die Anwendung unter [http://localhost:9014](http://localhost:9014)
erreichbar. Anmeldung und Registrierung erfolgen über `/login` beziehungsweise
`/register`.

## Konfiguration

- Die Anwendung läuft standardmäßig auf Port 9014
- Die Datenbank ist als eingebettete Derby-Datenbank konfiguriert
- Die lokalen Daten liegen standardmäßig im Ordner `database`
- Hochgeladene Bilder werden im Ordner `uploaded-images` gespeichert
- Die Standard-Sprachdateien befinden sich unter src/main/resources

## Projektstruktur

- src/main/java: Backend-Logik, Controller und Services
- src/main/resources/templates: Thymeleaf-Templates
- src/main/resources/static: statische Dateien wie CSS, JavaScript und Bilder
- src/test/java: Tests

## Tests

Die vorhandenen Tests können mit dem Maven Wrapper ausgeführt werden:

```bash
./mvnw test
```

## Hinweise

Die Anwendung ist bewusst auf den Einsatz in kleinen Fußballteams ausgelegt und bietet eine einfache, aber funktionale Verwaltungslösung für den täglichen Betrieb.
