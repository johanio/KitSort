# KitSort hochladen – Anleitung

Alles, was du brauchst, liegt in diesem Ordner (`KitSort/upload/`):

| Datei | Wofür |
|---|---|
| `kitsort-1.3.1+1.21.11.jar (bzw. +26.2 / +26.3)` (in `/Users/johan/IdeaProjects/`) | Die Mod-Datei zum Hochladen |
| `logo-400.png` | Projekt-Logo / Icon |
| `SUMMARY.txt` | Kurzbeschreibungen (kurz für CurseForge, länger für Modrinth) |
| `DESCRIPTION.md` | Lange Beschreibung (Englisch, Markdown) |
| `CHANGELOG-1.3.0.md` | Text für „Changelog“ beim Datei-Upload |
| `screenshot-1-before.png`, `screenshot-2-after.png`, `screenshot-3-menu.png` | Bilder für die Galerie |

Die Namen der Felder auf den Webseiten können sich leicht ändern. Wenn etwas anders heißt, nimm das, was am besten passt.

**Drei Minecraft-Versionen:** Es gibt drei Jars: `kitsort-1.3.1+1.21.11.jar`, `kitsort-1.3.1+26.2.jar`, `kitsort-1.3.1+26.3.jar` (alle in `/Users/johan/IdeaProjects/`). Lade jede als **eigene Datei/Version** hoch und wähle jeweils nur die passende Minecraft-Version (1.21.11, 26.2 oder 26.3). Version number auf Modrinth z.B. `1.3.1+26.2`.

---

## Schritt 0: GitHub-Repo öffentlich machen

Die Mod und die Beschreibung verlinken auf https://github.com/johanio/KitSort. Das Bild in der Beschreibung kommt auch von dort. Deshalb zuerst:

1. https://github.com/johanio/KitSort öffnen → **Settings**.
2. Ganz unten bei **Danger Zone** → **Change visibility** → **Public**.
3. Bestätigen.

**Achtung:** Danach sieht jeder den ganzen Verlauf, auch die E-Mail-Adresse in den Commits (`65856891+johanio@users.noreply.github.com`). Wenn du das nicht willst, sag es mir vorher, dann finden wir eine Lösung.

Vorher muss ich noch pushen (Version 1.3.0 ist nur lokal committet). Sag einfach „push“.

---

## Schritt 1: CurseForge

1. Auf https://www.curseforge.com anmelden (Konto erstellen, falls nötig).
2. Oben auf **Create Project** (oder über das Konto-Menü → Authors → Create Project). Beim ersten Mal musst du die Autoren-Bedingungen akzeptieren.
3. Ausfüllen:
   - **Game:** Minecraft
   - **Class / Project type:** Mods (Minecraft Java)
   - **Name:** KitSort
   - **Summary:** die kurze Zeile aus `SUMMARY.txt`
   - **Description:** Inhalt von `DESCRIPTION.md`. Den Editor auf **Markdown** stellen, falls er fragt; sonst Text einfügen und die Überschriften von Hand formatieren.
   - **Main category:** Storage. Als weitere Kategorie „Utility & QoL“, falls es sie gibt.
   - **License:** MIT License
   - **Logo / Avatar:** `logo-400.png`
   - **Source / Issues (falls gefragt):** https://github.com/johanio/KitSort und https://github.com/johanio/KitSort/issues
4. Projekt speichern.
5. Im Projekt auf **Upload File**:
   - **File:** `kitsort-1.3.1+1.21.11.jar (bzw. +26.2 / +26.3)`
   - **Display name:** KitSort 1.3.0
   - **Release type:** Release
   - **Game versions:** 1.21.11, Loader **Fabric**, Java 21 (falls gefragt), Environment **Client**
   - **Changelog:** Inhalt von `CHANGELOG-1.3.0.md`
   - **Related projects:** Fabric API → **Required Dependency**
6. Bei **Images / Gallery** die drei Screenshots hochladen.
7. Warten, bis CurseForge das Projekt prüft und freigibt (meist Stunden bis wenige Tage). Du bekommst eine Nachricht.

Optional: Unter den Konto-Einstellungen das **Rewards-Programm** aktivieren, wenn du Punkte für Downloads sammeln willst.

---

## Schritt 2: Modrinth

1. Auf https://modrinth.com anmelden (geht auch mit GitHub).
2. Oben auf **+** → **New project**:
   - **Name:** KitSort
   - **URL:** `kitsort` (falls frei, sonst z.B. `kitsort-mod`)
   - **Visibility:** Public
   - **Summary:** der längere Text aus `SUMMARY.txt`
3. Im Projekt unter **Settings**:
   - **Icon:** `logo-400.png`
   - **Description:** Inhalt von `DESCRIPTION.md` (Modrinth kann Markdown direkt)
   - **Tags:** Storage, Utility (eventuell Management)
   - **Environment:** Client-side **required**, Server-side **unsupported**
   - **License:** MIT
   - **Links:** Source = https://github.com/johanio/KitSort, Issues = https://github.com/johanio/KitSort/issues
4. **Gallery:** die drei Screenshots hochladen (einen als „Featured“ markieren, am besten `screenshot-2-after.png`).
5. **Versions → Create version:**
   - Datei `kitsort-1.3.1+1.21.11.jar (bzw. +26.2 / +26.3)` hochladen
   - **Version number:** 1.3.0, **Name:** KitSort 1.3.0, **Channel:** Release
   - **Loaders:** Fabric, **Game versions:** 1.21.11
   - **Changelog:** Inhalt von `CHANGELOG-1.3.0.md`
   - **Dependencies:** Fabric API → **Required**
6. **Submit for review** klicken. Modrinth prüft das Projekt (meist Stunden bis wenige Tage).

Optional: In den Konto-Einstellungen unter **Monetization / Payouts** die Auszahlung einrichten.

---

## Später: Updates

Für jede neue Version: Ich baue die neue Jar (Version erhöht) und schreibe dir einen Changelog. Du lädst sie bei CurseForge mit **Upload File** und bei Modrinth mit **Create version** hoch, gleiche Einstellungen wie oben.
