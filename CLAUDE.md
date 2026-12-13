# CLAUDE.md

Diese Datei gibt Claude Code (claude.ai/code) Hinweise für die Arbeit mit dem Code in diesem Repository.

**Leafdoc für Android** ist der Nachbau der iOS-App `../../iOS/iospaperless` (Leafdoc für Paperless-ngx). Die App ist nativ in Kotlin und Jetpack Compose geschrieben (minSdk 28, compileSdk 37.1, targetSdk 36) und übernimmt dieselben Bildschirme, Texte und Regeln: Offline-Bestand, Änderungs-Warteschlange mit Konfliktabgleich, Scan, Teilen-Empfänger, Dashboard, Seiteneditor und Demo-Konto.

Zusätzlich zur iOS-Version gibt es:
- Startbildschirm-Widgets «Zuletzt hinzugefügt» und «Statistik»
- eine PDF-Vollbildansicht
- ein In-App-Update aus den GitHub-Releases

Das Repo ist `rolfwalker71-commits/androidLeafdoc` (öffentlich). Kein README.

## Befehle

Das ist ein Gradle-Projekt ohne Android Studio. Es braucht Java 21 (Temurin) und das Android-SDK unter `~/Library/Android/sdk` (siehe `local.properties`).

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./gradlew assembleDebug                            # Debug-APK
sh scripts/build-apk.sh 2026120102                 # signierte Release-APK nach ../androidLeafdoc-<Version>-<Build>.apk
sh scripts/release.sh 2026120102 "Was ist neu"     # bauen, APK nach apk/, committen, taggen, pushen, GitHub-Release mit APK + icon.png
python3 scripts/gen-strings.py                     # core/Strings.kt aus dem iOS-String-Catalog neu erzeugen
python3 scripts/make-icon.py                       # icon.png und Launcher-Vordergrund aus den iOS-Icon-Ebenen (Pillow)
```

- **Emulator:** AVD `hockey_pixel` (Android 16). Sprache der App setzen mit `adb shell cmd locale set-app-locales ch.rolfwalker.leafdoc --locales de-CH`.
- **Tests und Lint:** keine.

## Architektur

Paket `ch.rolfwalker.leafdoc`, ein Modul. Die Dateien entsprechen den iOS-Ordnern.

- **`api/`**
  - `PaperlessApi` (Schnittstelle)
  - `LiveApi`: REST v9 mit OkHttp. Fehler kommen als `ApiError`.
  - `DemoApi` und `DemoData`: Demo-Server im Speicher, erzeugt PDFs mit `PdfDocument`.
  - `Models.kt`: kotlinx.serialization, `JsonElement` an Stelle von `JSONValue`, Datumswerte als ISO-Strings, `ApiDates` rechnet um.
- **`store/`**
  - `LocalDatabase`: SQLite, Dokumente und Stammdaten als JSON-Zeilen, Volltext in eigener Tabelle.
  - `LibraryStore`: Compose-State, Filter, lokale Auswertung gespeicherter Ansichten, Dashboard-Statistik.
  - `FileStore` und `ThumbnailLoader`.
  - `Pdf`: PdfRenderer.
  - `PdfTools`: pdfbox-android zum Umordnen und Zusammenführen, Bilder → PDF.
  - `DashboardStore`.
- **`sync/`**
  - `SyncEngine` und `Mutations.kt`: Änderungen immer offline-first, siehe iOS `SyncEngine+Mutations`.
  - `Outbox.kt`: Payloads als sealed class und `FieldMerge` (3-Wege-Abgleich).
  - `NetworkMonitor` und `SyncSettings`.
  - `InboxNotifier`: lokale Meldung für neue Inbox-Dokumente.
  - `BackgroundSync`: WorkManager, alle 30 Minuten.
- **`app/AppModel.kt`:** Konten, `SecureStore` (Token mit AES/GCM im Android Keystore), `Session` pro Konto, `DeepLink` (`leafdoc://document/<id>`, `inbox`, `search?q=`, `scan`, `dashboard`).
- **`ui/`**
  - `Components.kt`: iOS-artige gruppierte Listen, `NavStack` pro Tab, `LocalSession`, Sheets.
  - `Theme.kt`: iOS-Systemfarben, `Hue`.
  - `Navigation.kt`: `Route`/`RouteView`, Telefon mit Tabs, Tablet ab 840 dp mit Seitenleiste, Liste und Detail.
  - `screens/`.
- **`share/ShareActivity`:** «Teilen» → Leafdoc, Port der Share-Extension. Online wird direkt hochgeladen, sonst über die Outbox.
- **`widget/Widgets.kt`:** Glance-Widgets. `Widgets.refresh()` wird nach jedem `SyncEngine.reload()` aufgerufen.
- **`update/`:** In-App-Update, wie beim Schichtplaner.
- **Texte:** Die Schlüssel sind die deutschen iOS-Texte (`L("…")`). Englisch kommt aus `core/Strings.kt`, die Datei ist generiert und wird nicht von Hand geändert. Android-Formulierungen für iOS-Begriffe (Face ID, Siri, Spotlight, Apple Intelligence …) stehen in `core/AndroidTexts.kt` und haben Vorrang. Texte, die es nur auf Android gibt, entstehen mit `tr(de, en)`.

## Unterschiede zu iOS (bewusst)

- **Keine Apple Intelligence:** Es gibt nur die Server-Vorschläge (`/suggestions`) und die Texterkennung mit ML Kit beim Scannen (Entscheid des Nutzers).
- **Scanner:** ML Kit Document Scanner, braucht Google Play-Dienste. Ohne sie bleiben «Fotos wählen» und «Datei importieren».
- **Kein Spotlight und keine Siri-Intents:** Dafür gibt es App-Shortcuts (`res/xml/shortcuts.xml`) und Widgets.
- **Wischaktionen:** Sie sind durch langes Drücken mit Kontextmenü ersetzt. Drag & Drop im Seiteneditor ist durch die Schaltfläche «Hierher» ersetzt.
- **Netzwerk:** http und Zertifikate einer vom Nutzer installierten CA sind erlaubt (`network_security_config.xml`).

## Gestaltung (Material You)

Die Oberfläche folgt seit Dezember 2026 Material 3 und nicht mehr der iOS-Optik.

- **Farben:** `ui/Theme.kt` nimmt ab Android 12 die Farben vom Hintergrundbild, sonst die grüne Leafdoc-Palette (abschaltbar unter Sprache & Formate). `Tok` leitet sich aus dem Farbschema ab.
- **Navigation:** Telefon mit Dokumente, Inbox, Dashboard, Mehr und Scan-Knopf; Tablet mit Navigation Rail. Gespeicherte Ansichten, Tags und Korrespondenten liegen in den Filterchips der Dokumentliste.
- **Bilder:** `res/drawable-nodpi/ill_*.webp`, mit Higgsfield erzeugt (flache Icons mit kräftiger Kontur, eine Farbe je Motiv).
- **Bauen unter Windows:** JDK `~/.jdks/jbr-21.0.11`, SDK `~/Android/Sdk`. Die Skripte in `scripts/` sind für macOS geschrieben.

## Konventionen

- **Version:** `versionName` 1.1, gleich wie iOS. `versionCode` hat das Format `yyyymmddNN` und steht in `app/build.gradle.kts`.
- **Signierung:** `leafdoc-release.jks` und `keystore.properties` liegen lokal und stehen in `.gitignore`. **Schlüssel sichern**, sonst lassen sich installierte Apps nicht mehr aktualisieren.
- **Sprache:** UI auf Deutsch (Schweizer Schreibweise, kein «ß»), Englisch ist wählbar. Code-Kommentare und Commit-Messages auf Englisch.
