"""Sucht den seltenen Hänger beim Start: abspielen, deinstallieren, neu installieren, starten."""
import sys
src = open("test/android.py").read()
exec(src[:src.rindex("\nmain()")])
srv = http.server.ThreadingHTTPServer(("0.0.0.0", 8098), Server)
threading.Thread(target=srv.serve_forever, daemon=True).start()
sh("settings put global stay_on_while_plugged_in 7; svc power stayon true; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard; logcat -G 8M")
ok = bad = 0
end = time.time() + 24 * 60
while time.time() < end and bad < 3:
    try:
        sh(f"pm uninstall {PKG}"); install(REAL); start()
        touch(scroll_to("Letters from the Coast", True)); time.sleep(4)
        if (ok + bad) % 2:
            sh("svc wifi disable; svc data disable"); time.sleep(3); sh("svc wifi enable; svc data enable"); time.sleep(6)
        sh(f"pm uninstall {PKG}"); install(V1); start()
        ok += 1
        print("ok", ok, flush=True)
    except Exception as e:
        print("PROBLEM", str(e)[:300], flush=True)
        bad += "hängt" in str(e)
print("Starts ok", ok, "Hänger", bad)
if os.path.exists(f"{OUT}/{SDK}-haenger.txt"):
    print(open(f"{OUT}/{SDK}-haenger.txt").read()[:150000])
