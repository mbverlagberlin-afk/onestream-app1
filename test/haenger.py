"""Sucht den seltenen Hänger beim Start auf frischer Installation und hält fest, wie weit Android den Start gebracht hat.
Umgebung APP=neu|alt: neue App oder zum Vergleich OneStream 1.7.2."""
src = open("test/android.py").read()
exec(src[:src.rindex("\nmain()")])
APK = OLD if os.environ["APP"] == "alt" else REAL
sh("settings put global stay_on_while_plugged_in 7; svc power stayon true; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard; logcat -G 16M")
adb("root"); time.sleep(4); adb("wait-for-device")
time.sleep(60)  # der Emulator ist nach dem Hochfahren noch beschäftigt
anr0 = sh("ls /data/anr")
print("ANR vor Beginn:", anr0.replace("\n", " "), flush=True)
ok = bad = 0
end = time.time() + 24 * 60
while time.time() < end and bad < 3:
    sh(f"am force-stop {PKG}; pm uninstall {PKG}")
    install(APK)
    t0 = sh("date +'%m-%d %H:%M:%S.000'")
    if opens():
        ok += 1
        if ok % 10 == 0:
            print("ok", ok, flush=True)
        time.sleep(3)
        continue
    bad += 1
    print("HAENGER", bad, "nach", ok, "guten Starts, Beginn", t0, flush=True)
    pid, ss = sh(f"pidof {PKG}"), sh("pidof system_server")
    print("Prozess App:", pid or "keiner", "| Last:", sh("cat /proc/loadavg"), "|", sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' | head -4"))
    print("--- Ereignisse"); print(sh(f"logcat -b events -d -T '{t0}' | grep -E '{PKG}|am_anr|am_proc_start|am_crash|watchdog' | tail -60"))
    print("--- Meldungen"); print(sh(f"logcat -b main,system,crash -d -T '{t0}' | grep -E '{PKG}|ActivityManager|ActivityTaskManager|ANR in|Slow|lmkd|Klangblick' | grep -v 'sync unfroze' | tail -80"))
    sh("rm -f /data/anr/*")
    sh(f"kill -3 {ss} {pid}"); time.sleep(8)
    for name in sh("ls /data/anr").split():
        t = sh(f"cat /data/anr/{name}")
        i = t.find('"main"')
        print(f"--- Spur {name}:", t[:160].replace("\n", " ")); print(t[i:i + 2200])
        held = {m for m in re.findall(r"waiting to lock <(\w+)>", t)}
        for block in t.split("\n\n"):
            if any(f"locked <{h}>" in block for h in held) or "attachApplication" in block or "startActivity" in block:
                print("*", block[:2500], "\n")
    sys.stdout.flush()
    sh(f"am force-stop {PKG}"); time.sleep(5)
print("Starts ok", ok, "Hänger", bad, "App", os.environ["APP"])
