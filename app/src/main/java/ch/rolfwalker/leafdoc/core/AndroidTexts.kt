package ch.rolfwalker.leafdoc.core

/**
 * Android wording for texts that name iOS features (Face ID, iOS settings, Siri, Spotlight, Apple Intelligence …).
 * Key = German text of the iOS app, value = (German, English) for Android. Has priority over the generated catalog.
 */
internal object AndroidTexts {
    val map: Map<String, Pair<String, String>> = mapOf(
        "Mit Face ID sperren" to ("Mit Fingerabdruck oder Gerätesperre sperren" to "Lock with fingerprint or screen lock"),
        "Die Sprache stellst du in den iOS-Einstellungen unter Leafdoc ein. Leafdoc gibt es auf Deutsch und Englisch." to (
            "Die Sprache stellst du in den Android-Einstellungen unter Apps › Leafdoc › Sprache ein. Leafdoc gibt es auf Deutsch und Englisch." to
                "Set the language in the Android settings under Apps › Leafdoc › Language. Leafdoc is available in German and English."),
        "Benachrichtigungen sind für Leafdoc ausgeschaltet. Erlaube sie in den iOS-Einstellungen." to (
            "Benachrichtigungen sind für Leafdoc ausgeschaltet. Erlaube sie in den Android-Einstellungen unter Apps › Leafdoc." to
                "Notifications are turned off for Leafdoc. Allow them in the Android settings under Apps › Leafdoc."),
        "Leafdoc meldet neue Dokumente in der Inbox, sobald iOS ihm im Hintergrund Zeit zum Abgleichen gibt. Das geschieht einige Male pro Stunde bis einige Male am Tag und nicht sofort. Es gibt keinen Push-Server, die Meldung entsteht auf deinem Gerät." to (
            "Leafdoc gleicht im Hintergrund etwa alle 30 Minuten ab (Android bestimmt den genauen Zeitpunkt) und meldet dann neue Dokumente in der Inbox. Es gibt keinen Push-Server, die Meldung entsteht auf deinem Gerät." to
                "Leafdoc syncs in the background about every 30 minutes (Android decides the exact time) and then reports new documents in the inbox. There is no push server, the notification is created on your device."),
        "Lesen, ordnen und ergänzen. Leafdoc bringt dein eigenes Dokumentenarchiv auf iPhone und iPad." to (
            "Lesen, ordnen und ergänzen. Leafdoc bringt dein eigenes Dokumentenarchiv auf Android-Smartphone und Tablet." to
                "Read, organize and complete. Leafdoc brings your own document archive to Android phones and tablets."),
        "Scanne Belege mit der Kamera oder sende PDFs und Fotos aus Mail, Fotos und Safari über das Teilen-Menü direkt ins Archiv." to (
            "Scanne Belege mit der Kamera oder sende PDFs und Fotos aus Mail, Galerie und Browser über «Teilen» direkt ins Archiv." to
                "Scan receipts with the camera or send PDFs and photos from mail, gallery and browser straight to the archive via «Share»."),
        "Vorschläge direkt auf dem Gerät" to ("Vorschläge für die Ablage" to "Filing suggestions"),
        "Apple Intelligence liest Titel, Absender, Betrag und Frist aus dem Text. Alles bleibt auf deinem Gerät, nichts wird gesendet." to (
            "Paperless schlägt Korrespondent, Typ und Tags vor. Beim Scannen liest Leafdoc den Text direkt auf dem Gerät und schlägt passende Zuordnungen vor." to
                "Paperless suggests correspondent, type and tags. When scanning, Leafdoc reads the text right on the device and suggests matching assignments."),
        "Siri, Spotlight und Kurzbefehle" to ("Widgets, Shortcuts und Links" to "Widgets, shortcuts and links"),
        "Finde Dokumente in der Spotlight-Suche, öffne die Inbox per Siri oder verkette Aktionen mit anderen Diensten über Kurzbefehle." to (
            "Neueste Dokumente und Statistik als Widget auf dem Startbildschirm, Scannen und Inbox per App-Shortcut, und Links leafdoc://… für andere Apps und Dienste." to
                "Newest documents and statistics as home screen widgets, scan and inbox via app shortcuts, and leafdoc://… links for other apps and services."),
        "Kurzbefehle & Links" to ("App-Shortcuts & Links" to "App shortcuts & links"),
        "Siri & Kurzbefehle" to ("App-Shortcuts" to "App shortcuts"),
        "Leafdoc bietet Aktionen für Siri und die Kurzbefehle-App: Dokumente suchen, die Inbox öffnen, scannen und Dateien hochladen. Das Ergebnis der Suche lässt sich weiterverwenden, zum Beispiel um eine Webadresse oder einen Dienst wie n8n oder Home Assistant anzustoßen." to (
            "Halte das Leafdoc-Symbol gedrückt: Scannen, Inbox, Suche und Dashboard stehen direkt zur Wahl und lassen sich auch einzeln auf den Startbildschirm ziehen. Dateien schickst du über «Teilen» an Leafdoc. Zusätzlich gibt es die Widgets «Zuletzt hinzugefügt» und «Statistik»." to
                "Long-press the Leafdoc icon: scan, inbox, search and dashboard are offered directly and can also be dragged to the home screen individually. Send files to Leafdoc via «Share». There are also the widgets «Recently added» and «Statistics»."),
        "Mit diesen Links öffnest du Leafdoc gezielt, etwa aus einer Benachrichtigung von ntfy oder Pushover, aus einer Notiz oder einem Kurzbefehl. Die Nummer eines Dokuments zeigt Paperless-ngx in seiner Adresse." to (
            "Mit diesen Links öffnest du Leafdoc gezielt, etwa aus einer Benachrichtigung von ntfy oder Pushover, aus einer Notiz oder einer Automatisierung (Tasker, Home Assistant). Tippen kopiert den Link. Die Nummer eines Dokuments zeigt Paperless-ngx in seiner Adresse." to
                "These links open Leafdoc directly, for example from an ntfy or Pushover notification, a note or an automation (Tasker, Home Assistant). Tap to copy the link. Paperless-ngx shows a document's number in its address."),
    )
}
