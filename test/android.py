#!/usr/bin/env python3
"""Bedient die App auf einem Emulator und prüft, ob wirklich etwas spielt.

Musik, Radio und Sender kommen von den echten Servern. Anmeldung und Update laufen gegen einen Testserver in diesem Skript.
Aufruf: android.py <OneStream-1.7.2.apk> <echte APK> <Test-APK 1.9.0> <Test-APK 1.9.1>
"""
import hashlib, http.server, json, os, re, subprocess, sys, threading, time, traceback, urllib.parse, urllib.request
import xml.etree.ElementTree as ET

OLD, REAL, V1, V2 = sys.argv[1:5]
PKG = "de.onemultimedia.onestream"
OUT = "test/out"
os.makedirs(OUT, exist_ok=True)
results = []


def adb(*a):
    r = subprocess.run(["adb", *a], capture_output=True, text=True, timeout=180, errors="ignore")
    return (r.stdout + r.stderr).strip()


def sh(cmd):
    return adb("shell", cmd)


SDK = int(sh("getprop ro.build.version.sdk"))
W, H = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])


def note(*a):
    print("  ", *a, flush=True)
    results.append("     " + " ".join(map(str, a)))


popups = 0


def ad_close(ns):
    """Das X eines Werbefensters: Es liegt innerhalb der Bannerseite, die ihre Höhe als Titel meldet."""
    for w in ns:
        if w["text"].startswith("hoehe:"):
            a, b, c, d = map(int, re.findall(r"-?\d+", w["bounds"]))
            for n in ns:
                if "Schließen" in (n["text"], n["content-desc"]):
                    e, f, g, h = map(int, re.findall(r"-?\d+", n["bounds"]))
                    if a <= e and b <= f and g <= c and h <= d:
                        return n


def live():
    q = urllib.request.Request("https://oneberlinmedia.de/wp-json/holdir-plus/v1/banner", b'{"form":"handy","live":true}', {"Content-Type": "application/json", "User-Agent": "OneBerlinMusic-Test"})
    return json.load(urllib.request.urlopen(q, timeout=30))


def ads(on):
    """Mit Werbung läuft nur die Prüfung der Werbung selbst. Sonst schöbe sie sich je nach Kampagne zwischen die Schritte."""
    sh(f"settings put global holdir_ohne_werbung {0 if on else 1}")


def check_ads():
    """Nach dem Start: Das laufende Werbefenster kommt und geht mit dem X, das Banner steht auf der Startseite."""
    now, end = live(), time.time() + 60
    while now["fenster"] and not popups and time.time() < end:
        nodes()
    assert popups or not now["fenster"], "Werbefenster fehlt"
    if now["banner"]:
        wait(now["banner"]["label"], exact=True); wait(now["banner"]["title"], exact=True)


def nodes():
    global popups
    for _ in range(6):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        x = subprocess.run(["adb", "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True).stdout.decode("utf-8", "ignore")
        if x.startswith("<?xml"):
            ns = [n.attrib for n in ET.fromstring(x).iter("node")]
            stuck = next((n["text"] for n in ns if "responding" in n["text"]), None)
            if stuck and "OneBerlinMusic" not in stuck:
                touch(next(n for n in ns if n["text"] == "Wait"))
                continue
            x = ad_close(ns)
            if x:
                popups += 1
                if popups == 1:
                    shot("popup")
                touch(x)
                continue
            return ns
        time.sleep(1)
    return []


def find(text, ns, exact=False):
    for n in ns:
        for v in (n["text"], n["content-desc"]):
            if v and ((v.lower() == text.lower()) if exact else (text.lower() in v.lower())):
                return n


def wait(text, secs=30, exact=False):
    end = time.time() + secs
    ns = []
    while time.time() < end:
        ns = nodes()
        n = find(text, ns, exact)
        if n:
            return n
        time.sleep(0.7)
    raise AssertionError(f"„{text}“ nicht gefunden. Sichtbar: {[x['text'] or x['content-desc'] for x in ns if x['text'] or x['content-desc']][:50]}")


def box(n):
    return list(map(int, re.findall(r"\d+", n["bounds"])))


def touch(n):
    a, b, c, d = box(n)
    sh(f"input tap {(a + c) // 2} {(b + d) // 2}")
    time.sleep(0.8)


def tap(text, secs=30, exact=False):
    touch(wait(text, secs, exact))


def tab(name):
    ns = [n for n in nodes() if n["text"] == name]
    touch(max(ns, key=lambda n: box(n)[1]))


def scroll_to(text, exact=False):
    last = None
    for _ in range(16):
        n = find(text, nodes(), exact)
        if n and n["bounds"] == last and box(n)[3] < H * 0.88:  # ganz unten angekommen, weiter hoch geht es nicht
            return n
        last = n and n["bounds"]
        if n and box(n)[1] < H * 0.74 and box(n)[3] - box(n)[1] > 20:
            return n
        sh(f"input swipe {W // 2} {int(H * .65)} {W // 2} {int(H * .35)} 400")
        time.sleep(0.6)
    raise AssertionError(f"„{text}“ beim Scrollen nicht gefunden")


def shot(name):
    with open(f"{OUT}/{SDK}-{name}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)


def opens():
    """Startet die App, True sobald ihr erstes Bild zu sehen ist. Der Aufruf selbst darf den Test nicht aufhalten."""
    p = subprocess.Popen(["adb", "shell", f"am start -W -n {PKG}/.MainActivity"], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    try:
        return "Complete" in p.communicate(timeout=40)[0]
    except subprocess.TimeoutExpired:
        p.kill()
        return False


def start(fresh=True):
    if fresh:
        sh(f"am force-stop {PKG}")
    a = time.time()
    if not opens():
        # Hänger beim Start: festhalten, wo die App steht
        shot("start-haenger")
        log = sh("logcat -d -t 400 | grep -vE 'uiautomator|AccessibilityNode|AndroidRuntime'")
        adb("root"); time.sleep(3); adb("wait-for-device")
        pid = sh(f"pidof {PKG}")
        sh(f"kill -3 {pid}"); time.sleep(4)
        trace = sh("cat $(ls -t /data/anr/* | head -1)")
        i = trace.find('"main"')
        stack = trace[i:i + 2500] if i >= 0 else "kein Stapel lesbar: " + trace[:300]
        with open(f"{OUT}/{SDK}-haenger.txt", "a") as f:
            f.write(f"{log}\n\n{trace}\n")
        note(f"Start nach {time.time() - a:.0f} s nicht fertig, Prozess {pid}:", sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' | head -4"), stack)
        raise AssertionError("App hängt beim Start")
    time.sleep(2)


def back():
    sh("input keyevent KEYCODE_BACK")
    time.sleep(1.2)


def front():
    return PKG in sh("dumpsys activity activities | grep -E 'ResumedActivity|mResumed' | head -3")


def media():
    """Zustand (3 = spielt) und Stelle in ms aus der Mediensitzung der App."""
    d = sh("dumpsys media_session")
    i = d.find(f"package={PKG}")
    m = re.search(r"state=PlaybackState \{state=(?:\w+\()?(\d+)\)?, position=(-?\d+).*?updated=(\d+)", d[i:i + 3000], re.S) if i >= 0 else None
    if not m:
        return 0, 0
    state, pos, at = map(int, m.groups())
    if state == 3:
        pos += int(float(sh("cat /proc/uptime").split()[0]) * 1000) - at
    return state, pos


def sounding():
    """Gibt die App laut Android wirklich Ton aus?"""
    uid = re.search(r"(?:userId|appId)=(\d+)", sh(f"dumpsys package {PKG}")).group(1)
    return any(f"/{uid}" .replace("/", ":") in l.replace("/", ":") and "state:started" in l for l in sh("dumpsys audio").splitlines())


def plays(secs=40):
    end = time.time() + secs
    while time.time() < end:
        if media()[0] == 3 and sounding():
            a = media()[1]
            time.sleep(3)
            s, b = media()
            if s == 3 and b > a:
                return True
        time.sleep(1)
    return False


def install(apk):
    r = adb("install", "-r", "-g", apk)
    assert "Success" in r, r
    # Android räumt die Aufgabe einer eben gelöschten Fassung verzögert auf und beendet dabei auch einen sofortigen Neustart (OneStream 1.7.2 genauso)
    time.sleep(4)


def version():
    return re.search(r"versionName=(\S+)", sh(f"dumpsys package {PKG}")).group(1)


def t_umstieg():
    sh(f"pm uninstall {PKG}")
    install(OLD)
    sh("logcat -c")
    start()
    time.sleep(6)
    shot("alt-start")
    # Nur zum Vergleich: spielt die alte Version das Radio?
    try:
        tab("Radio")
        time.sleep(4)
        ns = [n for n in nodes() if n["clickable"] == "true" and n["class"].endswith("ImageView")]
        touch(ns[0])
        time.sleep(15)
        shot("alt-radio")
        note("OneStream 1.7.2 Radio, Ton nach 15 s:", sounding(), [n["text"] for n in nodes() if n["text"]][:8])
        note([l[-160:] for l in sh("logcat -d | grep -E 'MediaPlayer|NuCached|AndroidRuntime' | grep -E ' [EW] ' | tail -6").splitlines()])
    except Exception as e:
        note("alte Version:", e)
    install(REAL)
    sh("logcat -c")
    start()
    wait("OneBerlinMusic")
    note("Update von 1.7.2 auf", version())


def t_kaltstart():
    """Mehrfach frisch installiert starten, damit ein seltener Hänger auffällt."""
    ms = []
    for _ in range(8):
        sh(f"pm uninstall {PKG}")
        install(REAL)
        start()
        wait("OneBerlinMusic")
        sh(f"am force-stop {PKG}")
        m = re.search(r"TotalTime: (\d+)", sh(f"am start -W -n {PKG}/.MainActivity"))
        ms.append(int(m.group(1)) if m else -1)
    note("Startzeiten in ms:", ms)
    assert -1 not in ms, "ein Start wurde nicht fertig"


def t_startseite():
    ads(True)
    try:
        start()
        check_ads()
        shot("start")
    finally:
        ads(False)
    start()
    wait("Alben", 40, True)
    time.sleep(5)
    scroll_to("Einzelne Titel")
    scroll_to("Alle 17 Titel" if find("Alle 17 Titel", nodes()) else "Titel zeigen")
    shot("start-2")
    scroll_to("Hörbücher")
    shot("start-3")


def t_album():
    start()
    wait("Alben", exact=True)
    time.sleep(5)  # die Startseite ordnet sich nach dem Laden einmal neu
    touch(scroll_to("Bailando Bajo Estrellas", True))
    wait("Abspielen")
    time.sleep(3)
    shot("album")
    tap("Abspielen", exact=True)
    assert plays(), f"Album spielt nicht: {media()}"
    tap("Pause", exact=True)
    time.sleep(1)
    assert media()[0] == 2, "Pause geht nicht"
    tap("Weiterspielen", exact=True)
    assert plays(), "Weiterspielen geht nicht"
    tap("Pause", exact=True)
    first = wait("Weiterspielen", exact=True)
    sh(f"input tap {W // 3} {(box(first)[1] + box(first)[3]) // 2}")
    # Im laufenden Player ändert sich die Zeit jede Sekunde, das Testwerkzeug liest den Bildschirm dann nicht. Deshalb Positionen vorher merken.
    nxt, bar = wait("Nächster Titel"), wait("Stelle im Titel")
    # Unter dem Player liegt noch der kleine Player mit gleichnamigem Knopf: den großen nehmen
    go = max((n for n in nodes() if n["content-desc"] == "Weiterspielen"), key=lambda n: box(n)[2] - box(n)[0])
    touch(go)
    assert plays(), "Weiterspielen im Player geht nicht"
    shot("player")
    touch(nxt)
    assert plays(), "Nächster Titel spielt nicht"
    touch(go)
    assert find("Bailando Bajo Estrellas", nodes(), True), "Nächster Titel wird nicht angezeigt"
    touch(go)
    b = box(bar)
    sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")
    time.sleep(1)
    assert plays() and media()[1] > 80000, f"Springen im Titel geht nicht: {media()}"
    back()
    assert front(), "Zurück aus dem Player hat die App beendet"
    wait("Abspielen")
    back()
    assert front(), "Zurück aus dem Album hat die App beendet"
    wait("Alben", exact=True)
    sh("input keyevent KEYCODE_HOME")
    time.sleep(20)
    assert plays(), "Musik läuft im Hintergrund nicht weiter"
    sh("cmd statusbar expand-notifications")
    time.sleep(3)
    shot("benachrichtigung")
    sh("cmd statusbar collapse")


def t_titel_ohne_album():
    start()
    touch(scroll_to("Letters from the Coast", True))
    assert plays(), "Einzelner Titel spielt nicht"


def t_hoerbuch():
    start()
    scroll_to("Hörbücher", True)
    touch(scroll_to("Systemfehler"))
    tap("Abspielen", exact=True)
    assert plays(), "Hörbuch spielt nicht"


def t_radio():
    start()
    tab("Radio")
    tap("Live hören")
    assert plays(60), f"Radio spielt nicht: {media()}"
    s, pos = media()
    j = json.load(urllib.request.urlopen(f"https://oneberlinmedia.de/wp-json/oneberlin-app/v1/now?t={time.time_ns()}", timeout=30))
    now = j["current"]["offset"]
    diff = abs(media()[1] / 1000 - now)
    note(f"Sender bei Sekunde {now:.0f}, App {diff:.1f} s daneben")
    shot("radio")
    rest = j["current"]["duration"] - now
    assert diff < 15 or rest < 10, f"nicht live: {diff}"
    # Über das Ende des laufenden Stücks hinaus hören
    time.sleep(min(rest, 330) + 25)
    assert plays(60), f"Radio bleibt nach dem Titelwechsel stehen: {media()}"
    for _ in range(3):  # genau beim Wechsel darf es kurz auseinanderliegen
        j = json.load(urllib.request.urlopen(f"https://oneberlinmedia.de/wp-json/oneberlin-app/v1/now?t={time.time_ns()}", timeout=30))
        diff = abs(media()[1] / 1000 - j["current"]["offset"])
        if diff < 15:
            break
        time.sleep(15)
    note(f"nach dem Titelwechsel {diff:.1f} s daneben, es läuft {j['current']['meta'].get('title')}")
    assert diff < 15, "nach dem Titelwechsel nicht mehr live"
    m = wait("Wiedergabe beenden")
    sh(f"input tap {W // 3} {(box(m)[1] + box(m)[3]) // 2}")
    time.sleep(3)
    shot("radio-player")
    back()
    sh("input keyevent 85")
    time.sleep(2)
    assert media()[0] == 2, "Pause per Taste geht nicht"
    time.sleep(6)
    sh("input keyevent 85")
    assert plays(60), "Weiterhören per Taste geht nicht"


def t_sender():
    names = [s["name"] for s in json.load(urllib.request.urlopen("https://oneberlinmedia.de/wp-json/oneberlin-app/v1/stations", timeout=30))]
    start()
    tab("Radio")
    scroll_to("Weitere Sender aus Berlin")
    bad = []
    for i, n in enumerate(names):
        if i == 4:
            shot("sender")
        try:
            touch(scroll_to(n, True))
            if not plays(25):
                bad.append(n)
        except AssertionError as e:
            bad.append(f"{n} ({str(e)[:80]})")
    shot("sender-2")
    m = wait("Wiedergabe beenden")
    sh(f"input tap {W // 3} {(box(m)[1] + box(m)[3]) // 2}")
    time.sleep(2)
    shot("sender-player")
    back()
    note("Sender spielen:", len(names) - len(bad), "von", len(names), "| nicht:", bad)
    assert len(bad) <= len(names) // 2, bad


def t_suche():
    start()
    tab("Suche")
    time.sleep(2)
    shot("suche")
    touch(next(n for n in nodes() if n["class"].endswith("EditText")))
    sh("input text Sommer")
    wait("Sommernächte voller Liebe")
    shot("suche-2")


def t_offline():
    start()
    wait("Alben", exact=True)
    sh("svc wifi disable; svc data disable")
    time.sleep(4)
    try:
        start()
        wait("Alben", exact=True)
        touch(scroll_to("Letters from the Coast", True))
        wait("Keine Internetverbindung", 60)
        shot("offline")
    finally:
        sh("svc wifi enable; svc data enable")
        time.sleep(12)
    touch(wait("Letters from the Coast", exact=True))
    assert plays(60), "Nach der Rückkehr des Netzes spielt nichts"


def home():
    sh("input keyevent KEYCODE_HOME")
    time.sleep(2)


def t_download():
    start()
    wait("Alben", exact=True)
    time.sleep(5)
    touch(scroll_to("Bailando Bajo Estrellas", True))
    tap("Album herunterladen", exact=True)
    time.sleep(1)
    shot("download-laeuft")
    wait("Auf dem Handy gespeichert", 180, True)
    shot("download-fertig")
    sh("svc wifi disable; svc data disable")
    time.sleep(4)
    try:
        start()
        ns = nodes()
        y = (box(find("Musik", ns, True))[1] + box(find("Musik", ns, True))[3]) // 2
        sh(f"input swipe {int(W * .9)} {y} {int(W * .1)} {y} 300")
        tap("Downloads", exact=True)
        wait("8 Titel")
        shot("downloads-offline")
        tap("Alle abspielen", exact=True)
        assert plays(), "Heruntergeladenes spielt ohne Internet nicht"
        m = wait("Wiedergabe beenden")
        sh(f"input tap {W // 3} {(box(m)[1] + box(m)[3]) // 2}")
        sh("input keyevent 87")  # Taste „nächster Titel“, der laufende Fortschritt lässt sich nicht auslesen
        time.sleep(4)
        assert media()[1] < 15000, "Es kommt kein nächster Titel"
        assert plays(), "Der nächste heruntergeladene Titel spielt ohne Internet nicht"
        shot("downloads-player")
        back()
    finally:
        sh("svc wifi enable; svc data enable")
        time.sleep(12)
    # Der laufende Titel wird gelöscht und muss aus dem Netz weiterspielen
    touch(scroll_to("Alle Downloads löschen", True))
    tap("Löschen", exact=True)
    wait("Hören ohne Internet")
    time.sleep(3)
    assert plays(60), "Nach dem Löschen spielt der Titel nicht weiter"
    tap("Wiedergabe beenden")


def widget(entry):
    start()
    tab("Konto")
    touch(scroll_to("Widget hinzufügen", True))
    tap(entry)
    wait("Add")
    ns = nodes()
    # Auf Android 10 heißt schon die Überschrift „Add to Home screen“, deshalb zuerst der andere Knopf
    n = next((x for t in ("Add automatically", "Add to home screen", "Add") for x in [find(t, ns, True)] if x), None)
    assert n, [x["text"] for x in nodes() if x["text"]]
    shot("widget-frage")
    touch(n)
    time.sleep(3)
    home()
    time.sleep(4)
    d = sh("dumpsys appwidget")
    i = d.find("\nWidgets:")
    note("Widgets auf dem Startbildschirm:", len(re.findall(r"provider=.*" + re.escape(PKG), d[i:d.find("\nHosts:")])))


def t_widgets():
    """Echte Widgets auf dem Startbildschirm, bedient bei beendeter App."""
    widget("Player:")
    widget("Radio:")
    home()
    sh(f"am kill {PKG}")
    time.sleep(2)
    note("Prozess vor dem Antippen:", sh(f"pidof {PKG}").strip() or "keiner")

    def on_home(text):
        for _ in range(4):
            n = find(text, nodes(), True)
            if n:
                return n
            sh(f"input swipe {int(W * .9)} {H // 2} {int(W * .1)} {H // 2} 200")
            time.sleep(1.5)
        shot("widget-fehlt")
        raise AssertionError(f"„{text}“ nicht auf dem Startbildschirm: {[x['text'] or x['content-desc'] for x in nodes()]}")

    on_home("Radio abspielen")
    shot("widget-home")
    touch(on_home("Radio abspielen"))
    assert plays(60), f"Radio-Widget startet nicht: {media()}"
    time.sleep(20)
    assert sounding(), "Radio aus dem Widget bricht im Hintergrund ab"
    assert "isForeground=true" in sh(f"dumpsys activity services {PKG}"), "Dienst läuft nicht im Vordergrund"
    shot("widget-radio")
    touch(on_home("Radio anhalten"))
    time.sleep(3)
    assert not sounding(), "Radio-Widget hält nicht an"
    # Musik in der App anhören, beenden lassen, im Widget weiterhören
    start(False)
    tab("Start")
    wait("Alben", exact=True)
    time.sleep(3)
    touch(scroll_to("Bailando Bajo Estrellas", True))
    tap("Abspielen", exact=True)
    assert plays(), "Album spielt nicht"
    time.sleep(10)
    home()
    shot("widget-musik")
    touch(on_home("Nächster Titel"))
    time.sleep(4)
    assert media()[1] < 15000 and sounding(), f"Nächster Titel im Widget geht nicht: {media()}"
    time.sleep(8)
    touch(on_home("Pause"))
    time.sleep(2)
    assert not sounding(), "Pause im Widget geht nicht"
    pos = media()[1]
    sh(f"am stopservice -n {PKG}/.PlayerService")
    sh(f"am kill {PKG}")
    time.sleep(3)
    note("Prozess vor dem Weiterhören:", sh(f"pidof {PKG}").strip() or "keiner")
    touch(on_home("Abspielen"))
    assert plays(60), "Weiterhören im Widget geht nicht"
    note(f"Pause bei {pos / 1000:.0f} s, danach bei {media()[1] / 1000:.0f} s")
    assert media()[1] >= pos, "Widget macht nicht an der Stelle weiter"
    shot("widget-weiter")
    touch(on_home("Pause"))


class Server(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a): pass

    def send(self, code, body, kind="application/json"):
        body = body if isinstance(body, bytes) else json.dumps(body).encode()
        self.send_response(code); self.send_header("Content-Type", kind); self.send_header("Content-Length", str(len(body))); self.end_headers()
        self.wfile.write(body)

    def do_POST(self):
        q = urllib.parse.parse_qs(self.rfile.read(int(self.headers["Content-Length"])).decode())
        u, p = q.get("user", [""])[0], q.get("pass", [""])[0]
        if p == "richtig" and u == "frei":
            self.send(200, {"token": u, "name": u.capitalize(), "plan": "free"})
        else:
            self.send(401, {"error": "x"})

    def do_GET(self):
        t = (self.headers.get("Authorization") or "").replace("Bearer ", "")
        if self.path == "/me":
            if t == "frei": self.send(200, {"name": "Frei"})
            else: self.send(401, {})
        elif self.path == "/latest.json":
            self.send(200, {"tag_name": "v1.9.1", "assets": [{"name": "OneBerlinMusic.apk", "browser_download_url": "http://10.0.2.2:8098/neu.apk", "digest": "sha256:" + hashlib.sha256(open(V2, "rb").read()).hexdigest()}]})
        elif self.path == "/neu.apk":
            self.send(200, open(V2, "rb").read(), "application/vnd.android.package-archive")
        else: self.send(404, {})


def login(u, p):
    f = [n for n in nodes() if n["class"].endswith("EditText")]
    for n, v in zip(f, (u, p)):
        touch(n)
        sh("input keyevent KEYCODE_MOVE_END " + "KEYCODE_DEL " * 12)
        sh(f"input text {v}")
    sh("input keyevent 66")


def t_konto():
    sh(f"pm uninstall {PKG}")
    install(V1)
    start()
    tab("Konto")
    shot("konto")
    login("frei", "falsch")
    wait("Das hat nicht geklappt")
    login("frei", "richtig")
    wait("Alles kostenlos")
    shot("konto-frei")
    start()
    tab("Konto")
    wait("Alles kostenlos")
    touch(scroll_to("Abmelden"))
    wait("E-Mail oder Benutzername")
    assert not find("Premium", nodes()), "Premium ist noch zu sehen"


def t_update():
    start()
    tap("Jetzt aktualisieren")
    wait("Einmal erlauben")
    tap("Weiter", exact=True)
    time.sleep(3)
    n = next((n for n in nodes() if n["checkable"] == "true"), None) or wait("Allow from this source")
    touch(n)
    time.sleep(1)
    back()
    end = time.time() + 90
    while time.time() < end and version() != "1.9.1":
        n = find("Update", [x for x in nodes() if x["class"].endswith("Button") and "installer" in x["package"]]) or find("Install", [x for x in nodes() if x["class"].endswith("Button") and "installer" in x["package"]])
        if n:
            shot("update-frage")
            touch(n)
        time.sleep(1.5)
    assert version() == "1.9.1", f"Update nicht installiert, Version {version()}, sichtbar: {[x['text'] for x in nodes() if x['text']][:20]}"
    time.sleep(8)  # Android beendet die App beim Austausch, das muss vorbei sein
    start()
    tab("Konto")
    scroll_to("OneBerlinMusic 1.9.1")


def t_kein_absturz():
    log = adb("logcat", "-d")
    bad = [l for l in log.splitlines() if ("FATAL EXCEPTION" in l) or (f"ANR in {PKG}" in l)]
    i = log.find("FATAL EXCEPTION")
    mine = f"Process: {PKG}" in log
    assert not mine and not any("ANR" in b for b in bad), log[i:i + 2500] if mine else bad


def main():
    srv = http.server.ThreadingHTTPServer(("0.0.0.0", 8098), Server)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {s} 0")
    sh("settings put global stay_on_while_plugged_in 7; svc power stayon true; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard; logcat -G 8M")
    ads(False)
    fails = 0
    for t in (t_umstieg, t_kaltstart, t_startseite, t_album, t_titel_ohne_album, t_hoerbuch, t_radio, t_sender, t_suche, t_offline, t_download, t_widgets, t_konto, t_update, t_kein_absturz):
        if os.environ.get("NUR") and t.__name__[2:] not in os.environ["NUR"].split(","):
            continue
        a = time.time()
        try:
            t()
            r = f"OK     {t.__name__[2:]} ({time.time() - a:.0f} s)"
        except Exception as e:
            fails += 1
            shot("fehler-" + t.__name__[2:])
            r = f"FEHLER {t.__name__[2:]}: {e if isinstance(e, AssertionError) else traceback.format_exc()[-600:]}"
        print(r, flush=True)
        results.append(r)
    with open(f"{OUT}/{SDK}-ergebnis.txt", "w") as f:
        f.write("\n".join(results) + "\n")
    with open(f"{OUT}/{SDK}-logcat.txt", "w") as f:
        f.write("\n".join(l for l in adb("logcat", "-d").splitlines() if re.search(r"OneBerlinMusic|AndroidRuntime|ExoPlayer|ForegroundService|ANR in", l))[-60000:])
    sys.exit(1 if fails else 0)


main()
