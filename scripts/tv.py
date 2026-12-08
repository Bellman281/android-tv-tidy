#!/usr/bin/env python3
"""Talk to an Android TV over ADB from Python (no adb binary needed).

Setup once, in a virtual environment:
    python3 -m venv /tmp/adbvenv && /tmp/adbvenv/bin/pip install adb-shell rsa pillow
Use:
    TV=192.168.1.50 /tmp/adbvenv/bin/python tv.py shell "pm list packages"      # one or more shell commands
    TV=... python tv.py ui "DPAD_DOWN DPAD_DOWN sleep 1"   # press keys, then print the screen's text (>> = focused)
    TV=... python tv.py shot out.png ["input keyevent HOME"]  # optional command, then a screenshot pulled to out.png
    TV=... python tv.py put local.jpg /sdcard/path/name.jpg # copy a file in (base64; plain adb push stalls on some TVs)
The first connection makes a private key in ~/.config/android-tv-tidy/; the TV asks "Allow ADB debugging?" once.
    TV=... python tv.py location "Berlin"                     # set the weather location (city name; rounded to ~1 km)
    TV=... python tv.py pics ../pictures                     # copy the whole pictures/ tree to the Cozy app
"""
import base64, json, os, shlex, sys, urllib.parse, urllib.request, xml.etree.ElementTree as ET
from adb_shell.adb_device import AdbDeviceTcp
from adb_shell.auth.keygen import keygen
from adb_shell.auth.sign_pythonrsa import PythonRSASigner

KEY_DIR = os.path.expanduser("~/.config/android-tv-tidy")
KEY = os.path.join(KEY_DIR, "adbkey")  # private: this key is what the TV trusts

def connect():
    host = os.environ.get("TV") or sys.exit("set TV=<tv ip>")
    if not os.path.exists(KEY):
        os.makedirs(KEY_DIR, mode=0o700, exist_ok=True)
        old = os.umask(0o077)
        try:
            keygen(KEY)
        finally:
            os.umask(old)
    signer = PythonRSASigner(open(KEY + ".pub").read(), open(KEY).read())
    d = AdbDeviceTcp(host, 5555, default_transport_timeout_s=60.0)
    d.connect(rsa_keys=[signer], auth_timeout_s=90)
    return d

def put(d, src, dst):
    """Copy a file in through base64 chunks (plain adb push stalls on some TVs)."""
    tmp = "/data/local/tmp/" + os.path.basename(dst) + ".b64"
    q, qt = shlex.quote(dst), shlex.quote(tmp)
    b = base64.b64encode(open(src, "rb").read()).decode()  # base64 has no quote characters
    d.shell("rm -f " + qt)
    for i in range(0, len(b), 60000):
        d.shell("printf '%s' '" + b[i:i + 60000] + "' >> " + qt, timeout_s=60)
    return d.shell("base64 -d " + qt + " > " + q + " && rm " + qt + " && ls -l " + q)

def main():
    cmd, args = sys.argv[1], sys.argv[2:]
    d = connect()
    if cmd == "shell":
        for c in args:
            print("$", c); print(d.shell(c, timeout_s=90))
    elif cmd == "ui":
        for k in (args[0].split() if args else []):
            d.shell(k if k.startswith("sleep") else "input keyevent " + k)
        d.shell("sleep 1.5")
        x = d.shell("uiautomator dump /sdcard/u.xml >/dev/null; cat /sdcard/u.xml", timeout_s=30)
        root = ET.fromstring(x[x.index("<?xml"):])
        for n in root.iter("node"):
            if n.get("focused") == "true":
                print(">> FOCUSED:", [m.get("text") for m in n.iter("node") if m.get("text")][:3])
            t = n.get("text") or n.get("content-desc")
            if t:
                print("  ", t, "[on]" if n.get("checked") == "true" else "")
    elif cmd == "shot":
        pre = (args[1] + "; sleep 2; ") if len(args) > 1 else ""
        d.shell(pre + "screencap -p /sdcard/s.png", timeout_s=60)
        d.pull("/sdcard/s.png", args[0]); d.shell("rm /sdcard/s.png")
        print("saved", args[0])
    elif cmd == "put":
        print(put(d, *args))
    elif cmd == "location":
        q = urllib.parse.urlencode({"name": " ".join(args), "count": 1})
        with urllib.request.urlopen("https://geocoding-api.open-meteo.com/v1/search?" + q, timeout=15) as r:
            hit = (json.load(r).get("results") or [None])[0]
        if not hit:
            sys.exit("city not found: " + " ".join(args))
        ll = "%.2f,%.2f" % (hit["latitude"], hit["longitude"])
        path = "/sdcard/Android/data/com.omid.cozysaver/files/location.txt"
        d.shell("echo %s > %s" % (shlex.quote(ll), path))
        print("weather location:", hit.get("name"), hit.get("country", ""), ll)
    elif cmd == "pics":
        base = "/sdcard/Android/data/com.omid.cozysaver/files"
        for top, _, files in os.walk(args[0]):
            rel = os.path.relpath(top, args[0])
            dst_dir = base if rel == "." else base + "/" + rel.replace(os.sep, "/")
            d.shell("mkdir -p " + shlex.quote(dst_dir))
            for f in sorted(files):
                if f.lower().endswith((".jpg", ".jpeg", ".png", ".webp")):
                    print(put(d, os.path.join(top, f), dst_dir + "/" + f).strip())
    d.close()

if __name__ == "__main__":
    main()
