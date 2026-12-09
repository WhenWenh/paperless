# Paperless

Paperless ist ein modulares Dokumentenmanagementsystem im Rahmen von SWEN3. Dokumente werden über eine Angular-Weboberfläche verwaltet; eine Spring-Boot-API speichert Metadaten in PostgreSQL und Originaldateien in einem S3-kompatiblen Objektspeicher. Keycloak übernimmt die Anmeldung. Java-Worker verarbeiten PDF-Uploads asynchron über RabbitMQ: Tesseract extrahiert den Text, Elasticsearch stellt ihn für die Inhaltssuche bereit.

## Technologie-Stack

| Bereich | Technologie |
| --- | --- |
| Backend | Java 25, Spring Boot 4.1.1, Maven Wrapper |
| Frontend | Angular 21.2, TypeScript, Nginx |
| Datenbank | PostgreSQL 17 |
| Messaging | RabbitMQ 4.3.2 |
| Authentifizierung | Keycloak 26.3, OpenID Connect, JWT |
| Worker | Go für OCR, Indexierung und Zusammenfassung |
| OCR | Tesseract, Poppler (`pdftoppm`) |
| Objektspeicher | S3-Schnittstelle mit libreFS, einem MinIO-Fork |
| Suchindex | Elasticsearch 9.4.3 |
| Tests | JUnit, JaCoCo, Go-Tests, Postman/Newman |
| Betrieb | Docker Compose |

## Projektstruktur

```text
paperless/
├── api/                   # REST-API, Services, Persistenz und Security
├── share/                 # Gemeinsame Java-Nachrichten und Queue-Konstanten
├── ocr/                   # Java-OCR-Worker mit S3-Zugriff und Tesseract
├── genai/                 # Java-Worker für Indexierung und Zusammenfassungen
├── batch/                 # Java-Batch-Worker: zeitgesteuerter Import von XML-Zugriffsprotokollen
├── genai-go/              # Go-Worker mit Ollama- und Gemini-Anbindung
├── ocr-go/                # Separates Go-Worker-Modul mit eigenen Tests
├── batch-data/            # Ein-, Ausgabe- und Archivordner des Batch-Workers (Bind-Mount)
├── _filestore/            # Dockerfile für den S3-kompatiblen Objektspeicher
├── webui/                 # Angular-Frontend und Nginx-Konfiguration
├── _docs/                 # OpenAPI, Datenmodell und Sprint-Dokumentation
├── _postman/              # API-Tests, Umgebungen und Testdateien
├── compose-infra.yaml     # PostgreSQL, RabbitMQ, Keycloak, Dateispeicher, Elasticsearch
├── docker-compose.yaml    # API, WebUI, Java-Worker und Newman
├── init.sql               # Initiales Datenbankschema
├── paperless-realm.json   # Keycloak-Realm für die lokale Entwicklung
├── .env.example           # Vorlage für lokale Konfiguration
└── pom.xml                # Maven-Multi-Modul-Projekt
```

## Aktueller Funktionsumfang

- Dokumente mit Datei hochladen, auflisten, umbenennen und löschen.
- Dokumentzugriff anhand des angemeldeten Benutzers einschränken.
- Tags erstellen, auflisten, löschen und Dokumenten zuweisen; je Dokument ist höchstens ein Tag vorgesehen.
- Dokumente nach Tag filtern und Tag-Statistiken abrufen.
- Uploads hinsichtlich Titel, Dateigröße und Content-Type validieren.
- Für PDF-Uploads Nachrichten in der Queue `document.uploaded` veröffentlichen.
- Originaldateien unter eindeutigen Objektschlüsseln im S3-Speicher ablegen und den Originaldateinamen als Metadatum erhalten.
- PDF-Dateien im OCR-Worker aus dem Objektspeicher laden und seitenweise mit Tesseract erkennen.
- OCR-Ergebnisse über `document.ocr.completed` an den Indexierungs-Worker übergeben.
- OCR-Texte im Elasticsearch-Index `documents` unter der Dokument-ID speichern und bei erneuter Indexierung derselben ID aktualisieren.
- Dokumentinhalte über die Suchseite abfragen und Treffer mit Titel und Link zur Detailseite anzeigen.
- Ladezustand, leere Suchergebnisse und Suchfehler in der Weboberfläche darstellen.

## Architektur und Upload-Ablauf

```text
Browser ──> Angular / Nginx ──> Spring-Boot-API ──> PostgreSQL
   │                                  │
   └──> Keycloak                      ├──> S3-Objektspeicher (filestore)
                                      ├──> Elasticsearch (Suche)
                                      └──> RabbitMQ: document.uploaded
                                                    │
                                                    v
                                               OCR-Worker
                                               │ S3-Download
                                               │ Poppler + Tesseract
                                               v
                                      RabbitMQ: document.ocr.completed
                                                    │
                                                    v
                                         Indexierungs-Worker (genai-go)
                                                    │
                                                    v
                                               Elasticsearch
```

1. Der Benutzer meldet sich über Keycloak an; API-Aufrufe verwenden ein JWT.
2. Die API validiert den Multipart-Upload und speichert die Datei über den S3-Client im konfigurierten Bucket.
3. Eine neu erzeugte `storageUuid` dient als Objektschlüssel. PostgreSQL speichert die Dokument-ID, den Eigentümer, die Speicherreferenz und weitere Metadaten einschließlich Originaldateiname und Tag-Zuordnung. Gleichnamige Uploads erhalten unterschiedliche Objektschlüssel.
4. Für den Content-Type `application/pdf` veröffentlicht die API einen Auftrag in `document.uploaded`.
5. Der OCR-Worker empfängt die Nachricht und lädt die tatsächlichen Dateidaten anhand der `storageUuid` aus dem Objektspeicher in eine lokale temporäre Datei.
6. Poppler wandelt die PDF-Seiten mit `pdftoppm -png` in Bilder um. Tesseract erkennt den Text jeder Seite; der Worker fügt die Ergebnisse in Seitenreihenfolge zusammen.
7. Der Worker veröffentlicht den Text zusammen mit Dokument-ID, Speicherreferenz und Metadaten in `document.ocr.completed`. Verarbeitungsfehler werden mit Dokument-ID und Speicherreferenz protokolliert und als Fehler weitergegeben.
8. Der Indexierungs-Worker empfängt das Ergebnis und speichert es über Spring Data Elasticsearch im Index `documents`. Die Dokument-ID ist zugleich die Elasticsearch-ID; erneutes Speichern derselben ID aktualisiert den Eintrag.
9. Die Suchseite ruft `/api/v1/documents/search` auf. Die API sucht im indexierten OCR-Text für den angemeldeten Benutzer, lädt die zugehörigen Dokumentdaten aus PostgreSQL und wendet die gewählten Tag-Filter an.

## Worker und Speicher im Containerbetrieb

### Eigenständige Worker-Anwendungen

`ocr-go` übernimmt in Docker Compose die Texterkennung. [`genai-go`](genai-go/README.md) indexiert die OCR-Ergebnisse und erstellt Zusammenfassungen mit Ollama oder Gemini. Die Java-Worker `ocr` und `genai` stehen auskommentiert als Alternativen in der Compose-Datei. RabbitMQ verbindet die Verarbeitungsschritte asynchron. Das Modul `share` enthält die gemeinsamen Java-Nachrichtenmodelle und Queue-Namen.

### Tesseract und PDF-Konvertierung

Das OCR-Image installiert `tesseract-ocr`, die englischen Sprachdaten `tesseract-ocr-eng` und `poppler-utils`. `pdftoppm` übernimmt die PDF-Konvertierung, Tesseract liefert den erkannten Text über die Standardausgabe. Das für Konvertierung und Texterkennung erzeugte Arbeitsverzeichnis wird anschließend aufgeräumt. Auch ein leerer erkannter Text kann als Ergebnis weitergegeben werden.

### S3-Dateispeicher mit MinIO-kompatibler Anbindung

Der REST-Server und der OCR-Worker verwenden den AWS-S3-Client. Der Compose-Service `filestore` startet libreFS aus dem Dockerfile unter `_filestore`; die S3-API ist im Container-Netzwerk unter `http://filestore:9000` erreichbar. Die Objektdaten liegen unter `/data` im persistenten Volume `filestore-data`.

API und OCR verwenden dieselben Speicherparameter aus `.env`:

| Variable | Zweck |
| --- | --- |
| `STORAGE_TYPE=s3` | S3-Speicherimplementierung auswählen |
| `STORAGE_ENDPOINT=http://filestore:9000` | Interne Adresse des Objektspeichers |
| `STORAGE_REGION=us-east-1` | Region für den S3-Client |
| `STORAGE_BUCKET=paperless` | Bucket für Originaldateien |
| `STORAGE_ACCESS_KEY` | Zugangsschlüssel; zugleich Root-Benutzer des Dateispeichers |
| `STORAGE_SECRET_KEY` | Geheimer Schlüssel; zugleich Root-Passwort des Dateispeichers |

### Elasticsearch und gemeinsamer Start

`compose-infra.yaml` definiert Elasticsearch im Single-Node-Modus mit persistentem Volume `elasticsearch-data` und Cluster-Healthcheck. API und Indexierungs-Worker greifen intern über `http://elasticsearch:9200` darauf zu. Der Index enthält OCR-Text, Dokument-ID, Eigentümer-ID, Titel, Originaldateiname und Tag-ID.

`docker-compose.yaml` bindet die Infrastrukturdatei über `include` ein und ergänzt API, WebUI, OCR-Worker, Indexierungs-Worker und Newman. Die Dienste kommunizieren über `paperless_network` mit Compose-Service-Namen wie `rabbitmq`, `postgres`, `filestore` und `elasticsearch`. Healthchecks und `depends_on` koordinieren den Start der abhängigen Dienste. Die Verarbeitung vom Upload bis zur Suche läuft über diese Container.

## XML-Format für Zugriffsprotokolle

Ein externes System meldet Dokumentzugriffe in einer UTF-8-kodierten XML-Datei. Es legt die Datei im Eingangsordner des Batch-Workers ab (standardmäßig `batch-data/input/`). Der Dateiname muss zum konfigurierten Muster passen (standardmäßig `access-*.xml`). Jeder Zugriff erhält einen eigenen Eintrag.

```xml
<?xml version="1.0" encoding="UTF-8"?>
<accessLog source="partner-portal">
    <entry id="evt-001"
           timestamp="2026-11-30T09:15:00+01:00"
           documentId="af0ed936-78df-48f3-a317-d8945e60ef42"
           action="DOWNLOAD"
           accessedBy="anna.huber"/>
</accessLog>
```

| Element oder Attribut | Regel |
| --- | --- |
| `accessLog` | Wurzelelement mit mindestens einem direkten Kindelement `entry`. |
| `accessLog/@source` | Pflichtfeld. Nichtleere Kennung des externen Systems, das die Zugriffe meldet. |
| `entry/@id` | Pflichtfeld. Nichtleere, innerhalb des Quellsystems eindeutige Kennung des Zugriffsereignisses. |
| `entry/@timestamp` | Pflichtfeld. Zeitpunkt des Zugriffs im ISO-8601-Format mit `Z` oder UTC-Offset, beispielsweise `+01:00`. |
| `entry/@documentId` | Pflichtfeld. UUID des betroffenen Paperless-Dokuments. |
| `entry/@action` | Pflichtfeld. `VIEW` für das Ansehen oder `DOWNLOAD` für das Herunterladen des Dokuments. |
| `entry/@accessedBy` | Optional. Benutzername der zugreifenden Person, höchstens 255 Zeichen. |

Zum Ausprobieren kann eine der Beispieldateien in den Eingangsordner kopiert werden. [Ein Zugriff](batch/examples/access-single.xml) · [Zwei Zugriffe](batch/examples/access-multiple.xml)

Die vorhandene `batch-data/input/access-demo.xml` dient zur Prüfung des Dateinamensfilters. Ihr leeres Element `<accessLog/>` enthält weder die erforderliche Quelle noch einen Zugriffseintrag.

## Batch-Import von Zugriffsprotokollen

Der Dienst `batch` liest zeitgesteuert XML-Dateien im [oben beschriebenen Format](#xml-format-für-zugriffsprotokolle) aus einem Eingangsordner und schreibt jeden gültigen Eintrag in die Tabelle `document_access`.

- **Zeitplan:** Standardmäßig täglich um 01:00 Uhr (`BATCH_CRON`, Zeitzone `BATCH_ZONE`).
- **Dokument unbekannt:** Einträge, deren `documentId` nicht in `documents` existiert, werden übersprungen und gezählt; sie brechen den Lauf nicht ab.
- **Wiederholbar:** Ein Ereignis (`source` + `id`) wird höchstens einmal gespeichert. Eine erneut gelieferte Datei erzeugt keine Dubletten.
- **Erfolg:** Die Datei wird in den Archivordner verschoben.
- **Fehler:** Eine ungültige oder nicht lesbare Datei wird in den Fehlerordner verschoben und protokolliert; die übrigen Dateien werden weiter verarbeitet.
- **Datenbank nicht erreichbar:** Die Datei bleibt im Eingangsordner und wird im nächsten Lauf erneut versucht.
- **Dateinamen:** Eine Datei wird nie überschrieben. Gibt es den Namen im Zielordner bereits, wird ein Zeitstempel (`access-a-20261202010000.xml`) und bei Bedarf ein Zähler angehängt.
- Pro Lauf erscheint eine Zusammenfassung im Log (`Import run finished: filesSeen=…, entriesImported=…, entriesSkipped=…`).

### Konfiguration

| Variable | Standard | Zweck |
| --- | --- | --- |
| `BATCH_CRON` | `0 0 1 * * *` | Spring-Cron-Ausdruck mit Sekunden |
| `BATCH_ZONE` | `Europe/Vienna` | Zeitzone des Cron-Ausdrucks |
| `BATCH_FILENAME_PATTERN` | `access-*.xml` | Glob-Muster für Dateinamen im Eingangsordner |
| `BATCH_DATA_DIR` | `./batch-data` | Host-Ordner, der als `/data` in den Container eingebunden wird |

Im Container liegen die Ordner fest unter `/data/input`, `/data/archive` und `/data/error`; auf dem Host entsprechend unter `batch-data/input`, `batch-data/archive` und `batch-data/error`. Fehlende Ordner legt der Dienst beim Start an.

### Ausprobieren

**Frisches Volume (Schnellstart):** `init.sql` legt beim ersten Start ein Demo-Dokument mit der ID `00000000-0000-4000-8000-000000000001` an, auf das die mitgelieferten Beispieldateien in `batch-data/input/` verweisen. Sie lassen sich daher ohne Anpassung importieren (1 + 2 = 3 Einträge):

```bash
docker compose down -v
docker compose up -d --build --wait
# BATCH_CRON="*/30 * * * * *" setzen (siehe Schritt 2), nach einem Lauf prüfen:
docker compose exec postgres psql -U <DB_USER> -d <DB_NAME> -c "SELECT COUNT(*) FROM document_access;"
```

Erwartet wird `count = 3`. Die Dateien `access-single.xml` und `access-multiple.xml` liegen danach in `batch-data/archive/`, `access-demo.xml` in `batch-data/error/`.

**Bestehendes Volume:** `init.sql` läuft nur bei einem leeren Datenbank-Volume, das Demo-Dokument fehlt dort. Dann gelten die folgenden Schritte mit einer eigenen Dokument-ID.

1. Dienste starten und warten, bis alles läuft: `docker compose up -d --build --wait`. Dann im Frontend ein Dokument hochladen (oder ein vorhandenes verwenden).
2. Zum Testen nicht bis 01:00 Uhr warten: in `.env` einen häufigen Zeitplan setzen, etwa alle 30 Sekunden, und den Dienst neu erzeugen.

   ```bash
   BATCH_CRON="*/30 * * * * *"
   docker compose up -d batch
   ```

   Die Variable wird beim Erzeugen des Containers übernommen. Nach der Demo den Eintrag wieder entfernen und `docker compose up -d batch` erneut ausführen.
3. Die ID eines vorhandenen Dokuments ermitteln:

   ```bash
   docker compose exec postgres psql -U <DB_USER> -d <DB_NAME> -c "SELECT id, title FROM documents LIMIT 5;"
   ```

4. Eine Beispieldatei kopieren und deren `documentId` durch diese ID ersetzen. Als Muster dient [`batch/examples/access-single.xml`](batch/examples/access-single.xml); der Dateiname muss zu `access-*.xml` passen:

   ```bash
   cp batch/examples/access-multiple.xml batch-data/input/access-demo-1.xml
   # documentId in batch-data/input/access-demo-1.xml auf die ID aus Schritt 3 setzen
   ```

   Optional eine absichtlich kaputte Datei ablegen: `echo "<accessLog" > batch-data/input/access-broken.xml`.
5. Log ansehen: `docker compose logs --tail 20 batch`. Erwartet wird zum Beispiel `Imported access log: … imported=2, skipped=0` und `Import run finished: filesSeen=2, archived=1, rejected=1 …`.
6. Ergebnis in der Datenbank prüfen:

   ```sql
   SELECT COUNT(*) FROM document_access;
   SELECT d.title, a.accessed_by, a.action, a.accessed_at
   FROM document_access a JOIN documents d ON d.id = a.document_id
   ORDER BY a.accessed_at DESC LIMIT 20;
   ```

   Gegen den laufenden Stack:

   ```bash
   docker compose exec postgres psql -U <DB_USER> -d <DB_NAME> -c "SELECT COUNT(*) FROM document_access;"
   docker compose exec postgres psql -U <DB_USER> -d <DB_NAME> -c "SELECT d.title, a.accessed_by, a.action, a.accessed_at FROM document_access a JOIN documents d ON d.id = a.document_id ORDER BY a.accessed_at DESC LIMIT 20;"
   ```

7. Dateien prüfen: die gültige Datei liegt jetzt in `batch-data/archive/`, die kaputte in `batch-data/error/`, `batch-data/input/` enthält nur noch nicht passende Dateien.

Die mitgelieferten Dateien in `batch-data/input/` (`access-demo.xml`, `access-single.xml`, `access-multiple.xml`) sind Teil des Repositorys. `access-demo.xml` ist ungültig und landet im Fehlerordner. Die anderen beiden verweisen auf das von `init.sql` angelegte Demo-Dokument und werden auf einer frischen Datenbank importiert und archiviert. Diese Verschiebungen erscheinen in `git status`; sie nicht committen.

## Lokal starten

Voraussetzung ist Docker mit Docker Compose v2 und Unterstützung für Compose-`include`. Für den Containerbetrieb sind keine lokalen Java-, Node.js- oder Go-Installationen nötig.

Alle folgenden Befehle werden im Projekt-Root ausgeführt, sofern kein anderes Verzeichnis angegeben ist.

### 1. Konfiguration anlegen

Unter PowerShell, falls noch keine `.env` existiert:

```powershell
Copy-Item .env.example .env
```

Unter Linux/Bash/WSL entsprechend `cp .env.example .env` verwenden. In `.env` die Platzhalter `<change-me>` für Datenbank, RabbitMQ, Keycloak und den S3-Dateispeicher ersetzen. Eine vorhandene `.env` beibehalten.

### 2. Container bauen und starten

```bash
docker compose build
docker compose up -d --wait
docker compose ps
```

Beim ersten Start werden Images gebaut sowie Datenbank und Keycloak-Realm initialisiert. Der Newman-Container bleibt für spätere Testaufrufe bereit; er führt beim Start keine Tests aus.

### 3. Dienste öffnen

Die Adressen entsprechen den Ports aus `.env.example`:

| Dienst | Adresse |
| --- | --- |
| Weboberfläche | http://localhost |
| API-Healthcheck | http://localhost:8081/health |
| Keycloak | http://localhost:9445 |
| RabbitMQ Management | http://localhost:15672 |
| PostgreSQL | `localhost:5432` |
| S3-API | http://localhost:9000 |
| Dateispeicher-Webkonsole | http://localhost:9001 |
| Elasticsearch | http://localhost:9200 |

Die Keycloak-Administrationsanmeldung verwendet `KEYCLOAK_ADMIN` und `KEYCLOAK_ADMIN_PASSWORD`, RabbitMQ verwendet `RABBITMQ_USER` und `RABBITMQ_PASSWORD` aus `.env`. Die Dateispeicher-Webkonsole verwendet `STORAGE_ACCESS_KEY` und `STORAGE_SECRET_KEY`. Anwendungs- und Testbenutzer werden über den Realm-Import eingerichtet; Hinweise zum Testlogin stehen in der [Postman-Dokumentation](_postman/README.md).

Bei Änderungen der Ports müssen gegebenenfalls auch Frontend-OIDC-Konfiguration, Keycloak-Redirect-URIs und Postman-Umgebungen angepasst werden. Ein Realm-Import aktualisiert einen bereits vorhandenen Realm nicht automatisch.

### Logs und Beenden

```bash
docker compose logs -f api ocr-go genai-go filestore elasticsearch
docker compose down
```

`docker compose down` erhält die benannten Volumes mit Datenbank, Dateien und Dienstzuständen. Der Zusatz `-v` würde diese Daten löschen.

## Build und Tests

### Java-Module

Für einen lokalen Build wird JDK 25 benötigt. Maven wird über den Wrapper bereitgestellt.

```powershell
.\mvnw.cmd clean verify
```

Unter Bash/WSL:

```bash
./mvnw clean verify
```

Der Reactor baut `share`, `api`, `ocr`, `genai` und `batch`. JaCoCo ist an die Phase `verify` gebunden; der API-Bericht wird unter `api/target/site/jacoco/index.html` erzeugt. Der Go-Worker wird separat gebaut und getestet.

### Go-Worker

Im Verzeichnis `ocr-go` mit einer Go-Version gemäß `go.mod`:

```bash
go test ./...
go vet ./...
go build -o bin/ocr-worker ./cmd/worker
```

Weitere Befehle und Coverage-Hinweise stehen in der [Worker-README](ocr-go/README.md).

Die Go-Tests liegen unter `ocr-go/test/`, die getestete Worker-Logik unter
`ocr-go/internal/worker/`. Für Coverage im Projekt-Root
`bash test-coverage-go.sh` ausführen. Die Berichte landen unter
`ocr-go/coverage/`, lokale Go-Binaries unter `ocr-go/bin/`; beide Ordner
sind in `.gitignore` ausgeschlossen. IntelliJ-Dateien (`*.iml`) sind ebenfalls
ignoriert und werden bei Bedarf von der IDE aus dem Maven-Projekt erzeugt.

### Frontend

Für lokale Frontend-Builds kann Node.js 24 wie im Dockerfile verwendet werden. Im Verzeichnis `webui`:

```bash
npm ci
npm run build
npm test -- --watch=false
```

### API-Integrationstests

Nach dem Start der Container unter Bash/WSL:

```bash
bash tests-newman.sh
```

Alternativ direkt aus PowerShell oder Bash:

```bash
docker compose exec -T newman newman run /etc/newman/postman.json -e /etc/newman/docker-environment.json
```

Die Collection meldet den Testbenutzer bei Keycloak an und prüft anschließend API-Anfragen.

**Getesteter Epic:** Der Ordner `Epic: Upload, OCR and Search` prüft die gesamte Verarbeitungskette: `_postman/HelloWorld.pdf` (Inhalt `Hello World`) hochladen → OCR → Indexierung in Elasticsearch → Volltextsuche nach `Hello` findet das Dokument, ein zufälliger Suchbegriff findet es nicht. OCR und Indexierung laufen asynchron; die Anfrage `Wait Until Searchable` fragt deshalb alle 3 Sekunden erneut an und gibt nach etwa 180 Sekunden mit einem fehlgeschlagenen Test auf. Der Ordner `Cleanup` löscht das Dokument wieder. Ein vollständiger Lauf dauert dadurch etwa eine bis zwei Minuten.

**Zusammenfassung prüfen (optional):** Die Zusammenfassung stammt vom GenAI-Anbieter (Ollama oder Gemini) und wird nur geprüft, wenn die Umgebungsvariable `checkSummary` den Wert `true` hat. Standardmäßig ist sie `false`, die Anfrage `Wait For Summary` wird dann übersprungen. Mit konfiguriertem und erreichbarem GenAI-Anbieter:

```bash
docker compose exec -T newman newman run /etc/newman/postman.json -e /etc/newman/docker-environment.json --env-var checkSummary=true
```

Ohne laufenden Anbieter schlägt diese Prüfung nach etwa 180 Sekunden fehl. Import, Testdaten und einzelne Testordner sind in der [Postman-Dokumentation](_postman/README.md) beschrieben. Für einen manuellen Queue-Nachweis ist im aktuellen Compose-Setup der Service `ocr-go` zu stoppen und anschließend wieder zu starten.

## Verarbeitung und Suche prüfen

1. Über die Weboberfläche eine PDF mit einem gut lesbaren Begriff hochladen, beispielsweise `HelloWorld.pdf` mit dem Inhalt `Hello World`.
2. Die Dokument-ID aus der Upload-Antwort beziehungsweise der Detailseite notieren.
3. Mit `docker compose logs -f api ocr-go genai-go` die Verarbeitung verfolgen. Der OCR-Worker protokolliert den Empfang, das Laden des Dokuments und die Veröffentlichung des Ergebnisses. Der Indexierungs-Worker meldet `Successfully indexed document` mit derselben Dokument-ID.
4. Nach abgeschlossener Indexierung die Suchseite öffnen und nach `Hello` suchen. Der Treffer zeigt den Dokumenttitel und führt zur Detailseite.
5. Mit `No Tag` oder einem konkreten Tag die Ergebnisse filtern. Das Leeren des Suchfelds zeigt die eigenen Dokumente entsprechend der gewählten Filter an.

Der gespeicherte OCR-Text lässt sich zusätzlich direkt aus Elasticsearch abrufen:

```bash
DOCUMENT_ID='DOKUMENT-ID-AUS-DEM-UPLOAD'
curl -sS "http://localhost:9200/documents/_doc/$DOCUMENT_ID?pretty"
```

Die Antwort enthält im Feld `_source.content` den indexierten Text. Die Originaldatei ist in der Dateispeicher-Webkonsole anhand ihrer `storageUuid` auffindbar. Für diesen Ablauf das Testdokument bis zum Abschluss der Verarbeitung bestehen lassen.

## API und weitere Dokumentation

Die fachlichen API-Endpunkte erfordern Authentifizierung. `/health` ist öffentlich erreichbar.

| Pfad | Funktion |
| --- | --- |
| `/api/v1/documents` | Dokumente auflisten und hochladen |
| `/api/v1/documents/search` | OCR-Inhalte suchen und Ergebnisse nach Tag filtern |
| `/api/v1/documents/{id}` | Dokument abrufen, Titel ändern oder Dokument löschen |
| `/api/v1/documents/{id}/tag` | Tag-Zuordnung ändern oder entfernen |
| `/api/v1/tags` | Tags auflisten und erstellen |
| `/api/v1/tags/{id}` | Tag löschen |
| `/api/v1/statistics/tags` | Tag-Statistiken abrufen |
| `/api/v1/config/validation` | Validierungsregeln abrufen |

- [OpenAPI-Spezifikation](_docs/openapi.yaml)
- [Datenmodell als PlantUML](_docs/db.puml)
- [Datenbankschema](init.sql)
- [Sprint-Details](_docs/sprint-details.yaml)


## Mobile-App

Eine Smartphone-App (Expo / React Native) liegt in [`mobile/`](mobile/README.md).
Installation, Emulator-Setup und der Keycloak-Client `paperless-mobile` sind dort
beschrieben. Nach Änderungen an `paperless-realm.json` muss das Keycloak-Volume
neu erstellt werden (`docker compose down -v`) oder der Client manuell angelegt
werden.
