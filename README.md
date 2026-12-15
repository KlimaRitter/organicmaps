<h1 align="center">Fernweh</h1>

<p align="center"><em>Offline-Karten für Wege, die man selbst gehen will.</em></p>

<p align="center">
  <img src="android/next/docs/unterwegs.jpg" width="320" alt="Fernweh navigiert zu Fuß durch Graz: grüne Abbiegekarte oben, darunter die Karte mit der Route, unten Ankunftszeit und das Höhenprofil des restlichen Wegs">
  <br>
  <sub>Unterwegs in Graz. Ein echter Screenshot von einem Handy.</sub>
</p>

---

Fernweh ist eine Karten-App für Android. Sie ist für die Momente gemacht,
in denen man losgeht, ohne genau zu wissen, wo man ankommt: am Samstagmorgen
auf einen Berg, nach Feierabend eine Runde durch die Stadt, im Urlaub durch ein
Tal ohne Netz.

Sie funktioniert ohne Internet, braucht kein Konto und schaut dir nicht zu.
Darunter liegt die Karten-Engine von [Organic Maps](https://organicmaps.app)
mit den Daten von [OpenStreetMap](https://www.openstreetmap.org). Darauf liegt
eine neue Oberfläche, Bildschirm für Bildschirm in Jetpack Compose gebaut. Sie
will so ruhig sein wie eine gute Wanderkarte, nicht so laut wie ein Navi.

## Wie es sich anfühlt

**Wie Papier, nicht wie ein Armaturenbrett.** Der Hintergrund ist warmes
Papierweiß, die Akzentfarbe ein gedecktes Moosgrün. Dazu kommen Terrakotta für
Höhenmeter und Schiefer für alles Zweitrangige. Überschriften setzt Fraunces,
eine Serifenschrift mit etwas Tinte in den Kurven. Den Rest liest man in Source
Sans 3.

**Weich.** Karten, Blätter und Knöpfe haben runde Ecken und leise, weiche
Schatten. Wenn man etwas drückt, gibt es kurz nach. Was auftaucht, gleitet
herein, statt zu springen.

**Ehrlich.** Statt „Fehler 4“ steht da, was los ist und was hilft: „Karten
entlang der Strecke fehlen oder sind veraltet.“ Direkt daneben ist der Knopf,
der sie lädt.

## Was Fernweh kann

### Die Karte
- Eine Suchleiste, die oben schwebt, und Kategorien als Chips: Essen, Unterkunft,
  Sehenswertes, Lebensmittel, Apotheke und mehr.
- Kartenstil *Standard* für den Alltag oder *Outdoor* mit Schummerung und
  Höhenlinien.
- Ein Tipp auf einen Ort zeigt Öffnungszeiten („Schließt in 20 Min.“), Telefon,
  Website und WLAN. Von dort geht es zur Route, zum Speichern oder zum Teilen.
- Fernweh nimmt Links und Dateien aus anderen Apps an: `geo:`-Links,
  Koordinaten und GPX-, KML- oder KMZ-Dateien.

### Route planen
- Zu Fuß, mit dem Rad, mit dem Auto oder mit Bus und Bahn.
- Varianten nebeneinander, jede mit Dauer, Länge und Ankunftszeit.
- Ein Höhenprofil mit Anstieg und Abstieg.
- Eine Aufschlüsselung, wie viel der Strecke Asphalt, Schotter oder Waldweg ist
  und wie viel davon Radweg, Fußweg oder Landstraße.
- Eine handgezeichnete Skizze der Strecke, als hätte jemand sie mit dem Füller
  auf eine Serviette gemalt.
- Wetter entlang des Wegs, auf Wunsch: Regen, Böen und Gewitter dort, wo du
  zur jeweiligen Zeit gerade sein wirst. Das ist standardmäßig aus. Schaltest
  du es ein, gehen nur ein paar gerundete Punkte an Open-Meteo.
- Fehlende Karten entlang der Strecke erkennt Fernweh von selbst. Ein Tipp lädt
  sie, und danach wird die Route neu berechnet.

### Rundtour
Wie weit willst du, und in welche Richtung? Fernweh plant eine Runde, die auf
anderen Wegen zurückführt, als du hingegangen bist. Gefällt sie dir nicht, wirf
mit *Andere Runde* eine neue. Oder tippe auf *Überrasch mich*.

### Wege in der Nähe
Markierte Wander-, Rad- und MTB-Routen aus OpenStreetMap im Umkreis von etwa
10 km, mit Nummer, Reichweite und Verlauf. Ein Tipp speichert die Route als
Strecke, der du dann nachgehen kannst. Die Liste kommt online von
[Waymarked Trails](https://waymarkedtrails.org).

### Unterwegs
- Eine große, grüne Abbiegekarte, die man auch im Gehen lesen kann.
- Unten Ankunftszeit und Restweg, dazu ein Mini-Höhenprofil mit dem, was noch
  „hinauf“ geht.
- Die Linie auf der Karte ist ein sattes Moosgrün mit dunklem Rand. Kleine
  Pfeile zeigen die Richtung, sobald man nah genug ist.
- Sprachansagen, wenn du willst.

### Strecken aufzeichnen
Ein Knopf, und Fernweh schreibt mit. Das läuft weiter, auch wenn der Bildschirm
aus ist. Die laufende Aufzeichnung sitzt als kleine Pille auf der Karte, mit
Zeit und Strecke. Am Ende siehst du Strecke, Zeit, Aufstieg und Abstieg und das
Höhenprofil. Dann gibst du ihr einen Namen und hebst sie auf.

### Gespeichert
- Orte und Strecken in eigenen Listen. Beim Speichern wählst du gleich die
  Liste.
- Name, Notiz, Farbe und Liste sind jederzeit änderbar.
- GPX- und KML-Dateien kannst du importieren und jeder Strecke *nachfahren*,
  auch in Gegenrichtung.
- Listen lassen sich als KMZ oder GPX teilen.

### Offline-Karten
Karten gibt es nach Ländern und Regionen, mit Fortschritt und Updates. Auf
Wunsch lädt Fernweh im WLAN von selbst die Gegend, in die du hineinzoomst. Über
mobile Daten fragt die App vorher nach.

### Der erste Start
Drei ruhige Seiten: was Fernweh ist, warum es deinen Standort braucht und dass
Karten offline liegen. Danach geht es direkt auf die Karte.

## Was Fernweh nicht tut

Fernweh hat keine Werbung, kein Konto und keine Analyse. Dein Standort bleibt
auf dem Handy. Das Internet braucht die App nur für vier Dinge: zum Laden von
Karten, für das Wetter (nur wenn du es einschaltest), für *Wege in der Nähe*
(nur wenn du sie öffnest, mit einer auf etwa fünf Kilometer gerundeten Gegend)
und für Links, die du selbst öffnest.

## Selbst bauen

Du brauchst das Android-SDK, das NDK und die übrigen Voraussetzungen aus
[docs/INSTALL.md](docs/INSTALL.md). Dann:

```bash
cd android
./gradlew :next:assembleFast -Parm64
# APK: next/build/outputs/apk/fast/next-fast.apk
```

Die App-ID ist `app.organicmaps.next`. Sie lässt sich also neben Organic Maps
installieren. Der Code liegt im Modul [`android/next`](android/next) und spricht über
das gemeinsame SDK (`android/sdk`) mit dem C++-Kern.

| Ordner in `android/next/src/main/java/app/organicmaps/next` | Inhalt |
|---|---|
| `home/` | Karte, Suchleiste, Willkommen, eingehende Links und Dateien |
| `place/` | Ortsdetails und Öffnungszeiten |
| `search/` | Suche und Kategorien |
| `route/` | Planung, Varianten, Rundtour, Wetter, Skizze, Navigation |
| `record/` | Aufzeichnung und Vordergrund-Dienst |
| `saved/` | Listen, Bearbeiten, Teilen |
| `downloads/` | Offline-Karten |
| `settings/` | Einstellungen |

## Dank

Fernweh steht auf den Schultern von [Organic Maps](https://github.com/organicmaps/organicmaps)
und seiner Community, die eine schnelle, private Karten-Engine gebaut haben. Es
steht auch auf den Schultern der Millionen Menschen, die
[OpenStreetMap](https://www.openstreetmap.org) Weg für Weg zeichnen.
Das ursprüngliche README von Organic Maps findest du in
[README.organicmaps.md](README.organicmaps.md).

Kartendaten © OpenStreetMap-Mitwirkende ([ODbL](https://www.openstreetmap.org/copyright)).
Karten-Engine von Organic Maps, [Apache-Lizenz 2.0](LICENSE).
Wetterdaten von [Open-Meteo.com](https://open-meteo.com) (CC BY 4.0).
Schriften: Fraunces und Source Sans 3 (SIL Open Font License).
