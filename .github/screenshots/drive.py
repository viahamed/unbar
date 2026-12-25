#!/usr/bin/env python3
"""Scripted UI flow for the F-Droid screenshots (CI only).

Drives the debug app on the emulator with adb + uiautomator dumps and
captures the raw screens (1080x2280) that are later framed like the
store screenshots. Every step is logged; a failed step never stops the
run, so one bad selector costs one shot, not the whole round.
"""
import base64
import json
import os
import re
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ET

PKG = "com.breakthebarriers.unbar.debug"
ACT = "com.breakthebarriers.unbar.MainActivity"
RES = "android/app/src/main/res"
OUT = os.environ.get("SHOTS_OUT", "shots-out")
DEMO = json.load(open(os.environ.get("DEMO_JSON", "demo-servers.json")))
COUNTRY = os.environ.get("RUNNER_COUNTRY", "US")
ONLY = os.environ.get("ONLY_LANGS", "en,fa").split(",")

os.makedirs(OUT, exist_ok=True)
LOG = open(os.path.join(OUT, "drive.log"), "a", buffering=1)


def log(*a):
    s = time.strftime("%H:%M:%S ") + " ".join(str(x) for x in a)
    print(s, flush=True)
    LOG.write(s + "\n")


# ---------------------------------------------------------------- strings
def load_strings(lang):
    path = f"{RES}/values{'-fa' if lang == 'fa' else ''}/strings.xml"
    out = {}
    for el in ET.parse(path).getroot().iter("string"):
        t = "".join(el.itertext())
        t = t.replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n").strip()
        if len(t) >= 2 and t[0] == '"' and t[-1] == '"':
            t = t[1:-1]
        out[el.get("name")] = t
    return out


STR = {"en": load_strings("en"), "fa": load_strings("fa")}
LANG = "en"


def S(key):
    """String in the current language; English when the Persian file has
    no copy (translatable="false" strings such as "UDP + TCP")."""
    v = STR[LANG].get(key)
    if v is None:
        v = STR["en"][key]
        if LANG != "en":
            log("no", LANG, "string for", key, "- using English", repr(v))
    return v


def pat(key):
    """Regex for a formatted string (%1$d, %1$s …)."""
    s = re.escape(S(key))
    s = re.sub(r"%\\?(\d)\\?\$[ds]", ".*?", s)
    s = re.sub(r"%[ds]", ".*?", s)
    return "^" + s + "$"


# ---------------------------------------------------------------- adb
def adb(*args, timeout=90, check=False):
    try:
        r = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        log("adb timeout", args)
        return ""
    out = r.stdout.decode("utf-8", "replace")
    if check and r.returncode:
        log("adb failed", args, r.stderr.decode()[-300:])
    return out


def shell(cmd, timeout=90):
    return adb("shell", cmd, timeout=timeout)


def tap(x, y, wait=1.0):
    shell(f"input tap {int(x)} {int(y)}")
    time.sleep(wait)


def key(code, wait=0.6):
    shell(f"input keyevent {code}")
    time.sleep(wait)


def back():
    key(4, 1.0)


def ime_shown():
    return "mInputShown=true" in shell("dumpsys input_method | grep mInputShown")


def hide_ime():
    if ime_shown():
        back()


def ime_off():
    """Disable every on-screen keyboard once the text fields are filled,
    so no later shot (EN or FA) can show one. Run again after the
    framework restart in to_persian, which may re-enable the default."""
    ids = [l.strip() for l in shell("ime list -s").splitlines() if l.strip()]
    for i in ids:
        shell(f"ime disable {i}")
    shell("settings put secure show_ime_with_hard_keyboard 0")
    log("ime off:", ids, "left enabled:", shell("ime list -s").strip() or "none")


class Node:
    def __init__(self, e):
        self.text = e.get("text", "")
        self.desc = e.get("content-desc", "")
        self.cls = e.get("class", "")
        self.checkable = e.get("checkable") == "true"
        self.checked = e.get("checked") == "true"
        self.selected = e.get("selected") == "true"
        self.clickable = e.get("clickable") == "true"
        self.scrollable = e.get("scrollable") == "true"
        self.rid = e.get("resource-id", "")
        self.pkg = e.get("package", "")
        m = re.findall(r"\d+", e.get("bounds", "[0,0][0,0]"))
        self.x1, self.y1, self.x2, self.y2 = map(int, m)

    @property
    def cx(self):
        return (self.x1 + self.x2) / 2

    @property
    def cy(self):
        return (self.y1 + self.y2) / 2

    def __repr__(self):
        return f"<{self.cls.split('.')[-1]} t={self.text[:40]!r} d={self.desc[:30]!r} [{self.x1},{self.y1}][{self.x2},{self.y2}] chk={self.checkable}/{self.checked} sel={self.selected}>"


LAST_XML = ""


def dump(tries=5):
    global LAST_XML
    for i in range(tries):
        o = shell("uiautomator dump --compressed /sdcard/u.xml 2>&1", timeout=60)
        if "dumped" in o:
            x = adb("exec-out", "cat", "/sdcard/u.xml")
            try:
                root = ET.fromstring(x)
                LAST_XML = x
                return [Node(e) for e in root.iter("node")]
            except ET.ParseError:
                pass
        log("dump retry", i, o.strip()[-120:])
        time.sleep(1.5)
    return []


def find(text=None, desc=None, regex=None, nodes=None, contains=None, cls=None):
    nodes = nodes if nodes is not None else dump()
    res = []
    for n in nodes:
        if cls and cls not in n.cls:
            continue
        if text is not None and n.text != text:
            continue
        if desc is not None and n.desc != desc:
            continue
        if regex is not None and not (re.search(regex, n.text) or re.search(regex, n.desc)):
            continue
        if contains is not None and contains not in n.text and contains not in n.desc:
            continue
        res.append(n)
    return res


def wait_for(timeout=30, interval=2.0, **kw):
    end = time.time() + timeout
    while time.time() < end:
        r = find(**kw)
        if r:
            return r
        time.sleep(interval)
    return []


def tap_text(text=None, wait=1.2, pick=0, **kw):
    r = wait_for(timeout=kw.pop("timeout", 8), text=text, **kw)
    if not r:
        log("NOT FOUND", text, kw)
        return None
    n = r[pick]
    tap(n.cx, n.cy, wait)
    return n


# Scrolling: slow drags (no fling). Compose drops the 8 dp touch slop
# (24 px at 480 dpi) from the drag, so add it back.
SLOP = 24
TOP_SAFE, BOTTOM_SAFE = 560, 1800


def drag(dy, x=540, dur=900):
    """Move content up by dy pixels (dy>0 scrolls down the page)."""
    dy = int(dy)
    while abs(dy) > 0:
        step = max(-1100, min(1100, dy))
        if step > 0:
            y1, y2 = BOTTOM_SAFE, BOTTOM_SAFE - step - SLOP
        else:
            y1, y2 = TOP_SAFE, TOP_SAFE - step + SLOP
        shell(f"input swipe {x} {y1} {x} {y2} {dur}")
        dy -= step
        time.sleep(0.6)


def _sig(nodes):
    return "|".join(f"{n.text}@{n.y1}" for n in nodes if n.text)[:4000]


def scroll_top(n=30):
    """Fling to the top until the screen stops changing."""
    prev = None
    for i in range(n):
        for _ in range(3):
            shell("input swipe 540 650 540 1900 120")
            time.sleep(0.25)
        time.sleep(1.0)
        sig = _sig(dump())
        if sig == prev:
            break
        prev = sig
    time.sleep(0.5)


def scroll_to(target_y, max_swipes=14, **kw):
    hide_ime()
    """Scroll down until a node matches, then align its centre to target_y."""
    for i in range(max_swipes):
        r = find(**kw)
        vis = [n for n in r if 200 < n.cy < 2150]
        if vis:
            n = vis[0]
            for _ in range(4):
                err = n.cy - target_y
                if abs(err) < 10:
                    break
                drag(err)
                time.sleep(0.5)
                r2 = [m for m in find(**kw) if 0 < m.cy < 2280]
                if not r2:
                    break
                n = min(r2, key=lambda m: abs(m.cy - n.cy + err))
            log("aligned", kw, "at", n.cy, "target", target_y)
            return n
        drag(900)
    log("scroll_to NOT FOUND", kw)
    return None


def switch_near(label_node, nodes=None):
    nodes = nodes if nodes is not None else dump()
    c = [n for n in nodes if n.checkable and abs(n.cy - label_node.cy) < 90 and "CheckBox" not in n.cls]
    c += [n for n in nodes if n.checkable and n.y1 - 20 <= label_node.cy <= n.y2 + 20 and n not in c]
    return c[0] if c else None


def set_switch(label_text=None, on=True, regex=None):
    nodes = dump()
    r = find(text=label_text, regex=regex, nodes=nodes)
    if not r:
        log("switch label not found", label_text, regex)
        return False
    lab = r[0]
    sw = switch_near(lab, nodes)
    if sw is None:
        log("no checkable near", lab)
        return False
    if sw.checked != on:
        tap(sw.x2 - 60 if sw.x2 - sw.x1 > 400 else sw.cx, sw.cy, 1.5)
        sw2 = switch_near(lab)
        log("switch", label_text or regex, "->", sw2.checked if sw2 else "?")
    else:
        log("switch", label_text or regex, "already", on)
    return True


def fill_field(label, value):
    nodes = dump()
    edits = [n for n in nodes if "EditText" in n.cls]
    lab = find(text=label, nodes=nodes) or find(contains=label, nodes=nodes)
    target = None
    if lab:
        l = lab[0]
        cont = [e for e in edits if e.x1 <= l.cx <= e.x2 and e.y1 - 30 <= l.cy <= e.y2 + 10]
        target = cont[0] if cont else min(edits, key=lambda e: abs(e.cy - l.cy), default=None)
    if target is None:
        log("field not found", label)
        return False
    tap(target.cx, target.cy, 0.8)
    shell("input keycombination 113 29")  # ctrl+a
    key(67, 0.3)
    for i, line in enumerate(value.split("\n")):
        if i:
            key(66, 0.3)
        if line:
            shell(f"input text '{line}'")
            time.sleep(0.4)
    hide_ime()
    log("filled", label, "=", value.replace("\n", "|"))
    return True


# ---------------------------------------------------------------- capture
def demo_status_bar():
    cmds = [
        "settings put global sysui_demo_allowed 1",
        "am broadcast -a com.android.systemui.demo -e command enter",
        "am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941",
        "am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false",
        "am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e fully true",
        "am broadcast -a com.android.systemui.demo -e command network -e mobile show -e datatype none -e level 4 -e fully true",
        "am broadcast -a com.android.systemui.demo -e command notifications -e visible false",
    ]
    for c in cmds:
        shell(c)


def shot(name, settle=1.5):
    hide_ime()
    time.sleep(settle)
    hide_ime()
    path = os.path.join(OUT, LANG, f"{name}.png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
    nodes = dump(2)
    os.makedirs(os.path.join(OUT, LANG, "xml"), exist_ok=True)
    with open(os.path.join(OUT, LANG, "xml", f"{name}.xml"), "w") as f:
        f.write(LAST_XML)
    log("SHOT", LANG, name)


def debug(name):
    """Extra screenshot + dump for diagnosing the flow (not a store shot)."""
    path = os.path.join(OUT, "debug", f"{LANG}-{name}.png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
    dump(2)
    with open(path[:-4] + ".xml", "w") as f:
        f.write(LAST_XML)


def step(fn, *a, **kw):
    try:
        return fn(*a, **kw)
    except Exception:
        log("STEP FAILED", getattr(fn, "__name__", fn))
        log(traceback.format_exc())
        try:
            debug("fail-" + getattr(fn, "__name__", "x"))
        except Exception:
            pass


# ---------------------------------------------------------------- app helpers
COUNTRY_NAMES = {
    "US": ("United States", "آمریکا"), "NL": ("Netherlands", "هلند"), "DE": ("Germany", "آلمان"),
    "IE": ("Ireland", "ایرلند"), "GB": ("United Kingdom", "بریتانیا"), "CA": ("Canada", "کانادا"),
    "SG": ("Singapore", "سنگاپور"), "FR": ("France", "فرانسه"), "SE": ("Sweden", "سوئد"),
}


def server_names(lang):
    c = COUNTRY_NAMES.get(COUNTRY, (COUNTRY, COUNTRY))
    if lang == "fa":
        return [f"نمونه — {c[1]}", "نمونه — پشتیبان"]
    return [f"Sample — {c[0]}", "Sample — Backup"]


def link(name, zone, pubkey):
    j = json.dumps({"v": 1, "name": name, "zone": zone, "pubkey": pubkey,
                    "resolverMode": "DISCOVERY", "resolvers": [], "country": "IR"},
                   ensure_ascii=False, separators=(",", ":"))
    return "unbar://" + base64.urlsafe_b64encode(j.encode()).decode().rstrip("=")


def open_link(url):
    shell(f"am start -a android.intent.action.VIEW -d '{url}' {PKG}")
    time.sleep(2.5)


def nav(tab):
    hide_ime()
    # Tab bar labels sit in the bottom pill.
    r = [n for n in find(text=S(tab)) if n.cy > 1800]
    if not r:
        r = find(text=S(tab))
    if r:
        tap(r[-1].cx, r[-1].cy, 1.8)
        return True
    log("tab not found", tab)
    return False


def launch():
    shell(f"am start -n {PKG}/{ACT}")
    time.sleep(6)


def status_text():
    for k in ("status_pill_protected", "status_pill_proxy_ready", "status_pill_connecting",
              "status_pill_authenticating", "status_pill_disconnected", "status_pill_reconnecting"):
        if find(text=S(k)):
            return k
    return None


def vpn_dialog():
    """Accept the system VPN consent dialog if it is up."""
    nodes = dump()
    if any("vpndialogs" in n.pkg for n in nodes):
        b = [n for n in nodes if n.rid == "android:id/button1"]
        if b:
            tap(b[0].cx, b[0].cy, 2)
            log("accepted VPN consent dialog")
            return True
    return False


def wait_connected(target="status_pill_protected", timeout=420):
    end = time.time() + timeout
    while time.time() < end:
        vpn_dialog()
        st = status_text()
        log("status", st)
        if st == target:
            return True
        time.sleep(5)
    debug("connect-timeout")
    return False


CONNECT_XY = None


def connect(target="status_pill_protected"):
    global CONNECT_XY
    nav("nav_home")
    scroll_top()
    n = tap_text(S("connect"), wait=2)
    if n:
        CONNECT_XY = (n.cx, n.cy)
    return wait_connected(target)


def disconnect():
    nav("nav_home")
    scroll_top()
    r = find(text=S("disconnect"))
    if r:
        tap(r[0].cx, r[0].cy, 4)
    elif CONNECT_XY:
        tap(*CONNECT_XY, wait=4)
    time.sleep(3)


TRAFFIC = r"""#!/system/bin/sh
dl() { while true; do (printf 'GET %s HTTP/1.0\r\nHost: %s\r\n\r\n' "$2" "$1"; sleep 240) | nc -w 90 "$1" 80 > /dev/null 2>&1; sleep 1; done; }
up() { while true; do (printf 'POST /post HTTP/1.0\r\nHost: httpbin.org\r\nContent-Type: application/octet-stream\r\nContent-Length: 400000\r\n\r\n'; head -c 400000 /dev/zero) | nc -w 60 httpbin.org 80 > /dev/null 2>&1; sleep 1; done; }
dl ash-speed.hetzner.com /1GB.bin &
dl ipv4.download.thinkbroadband.com /1GB.zip &
dl cachefly.cachefly.net /100mb.test &
up &
up &
wait
"""
_dev_traffic = []


def traffic_on():
    with open("/tmp/traffic.sh", "w") as f:
        f.write(TRAFFIC)
    adb("push", "/tmp/traffic.sh", "/data/local/tmp/traffic.sh")
    shell("chmod 755 /data/local/tmp/traffic.sh")
    log("nc check:", shell("which nc toybox; (printf 'GET / HTTP/1.0\\r\\nHost: example.com\\r\\n\\r\\n'; sleep 5) | nc -w 10 example.com 80 | head -1").strip())
    _dev_traffic.append(subprocess.Popen(["adb", "shell", "/data/local/tmp/traffic.sh"],
                                         stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL))
    time.sleep(2)


def traffic_off():
    for p in _dev_traffic:
        p.kill()
    _dev_traffic.clear()
    shell("pkill -f traffic.sh; pkill nc; pkill sleep")


PROXY_PASS = "Demo2026pass"
_host_traffic = []


def host_proxy_traffic_on():
    adb("forward", "tcp:11080", "tcp:1080")
    for url in ("http://ash-speed.hetzner.com/1GB.bin", "http://ipv4.download.thinkbroadband.com/1GB.zip",
                "http://cachefly.cachefly.net/100mb.test"):
        _host_traffic.append(subprocess.Popen(
            ["bash", "-c", f"while true; do curl -s -o /dev/null --max-time 120 --socks5-hostname 127.0.0.1:11080 --proxy-user unbar:{PROXY_PASS} {url}; sleep 1; done"]))


def host_proxy_traffic_off():
    for p in _host_traffic:
        p.kill()
    _host_traffic.clear()
    subprocess.run(["pkill", "-f", "socks5-hostname"])


# ---------------------------------------------------------------- one-time setup (EN)
def setup_servers():
    nav("nav_servers")
    debug("servers-empty")
    names = server_names("en")
    for be, nm in zip(DEMO, names):
        open_link(link(nm, be["zone"], be["pubkey"]))
        debug("import-" + be["zone"].split(".")[0])
        n = [x for x in find(text=S("import_confirm_add")) if x.text]
        if n:
            tap(n[-1].cx, n[-1].cy, 2)
        else:
            log("import confirm button not found")
    nav("nav_servers")
    # 1.0.8 selects every server it adds, so the last one (Backup) would
    # be active; select the main sample again.
    tap_text(names[0], wait=2)
    debug("servers-added")


def test_latencies():
    nav("nav_servers")
    scroll_top()
    for n in find(desc=S("test")):
        tap(n.cx, n.cy, 1)
    time.sleep(20)
    debug("servers-tested")


def setup_settings():
    # 1.0.8 order: Resolvers, Protection, Routing, Proxy; each from the top.
    nav("nav_settings")
    scroll_top()
    # Resolvers: Built-in, scan over UDP + TCP.
    scroll_to(900, text=S("section_resolvers"))
    tap_text(S("discovery_builtin"))
    tap_text(S("scan_over_udp_tcp"))
    debug("resolvers-set")
    # Routing: geo bypass on, custom list, per-app (Telegram).
    scroll_top()
    scroll_to(700, text=S("section_routing"))
    set_switch(regex="^" + re.escape(S("iran_geo_bypass")) + "$", on=True)
    time.sleep(1)
    fill_field(S("custom_bypass_list"), "example.ir\n185.0.0.0/24")
    hide_ime()
    debug("routing-set")
    n = scroll_to(1200, regex="^" + re.escape(S("per_app_routing")) + r" \(")
    if n:
        tap(n.cx, n.cy, 2.5)
        t = tap_text("Telegram", wait=1)
        debug("perapp-set")
        back()
    hide_ime()
    # Local SOCKS proxy: password on.
    nav("nav_settings")
    scroll_top()
    scroll_to(700, text=S("section_proxy"))
    set_switch(S("socks_auth_label"), True)
    time.sleep(1)
    fill_field(S("socks_username_label"), "unbar")
    fill_field(S("socks_password_label"), PROXY_PASS)
    debug("proxy-set")
    hide_ime()


def scan_resolvers():
    nav("nav_settings")
    scroll_top()
    n = scroll_to(1300, text=S("test_resolvers"))
    if not n:
        return
    tap(n.cx, n.cy, 3)
    debug("scan-started")
    end = time.time() + 900
    while time.time() < end:
        time.sleep(15)
        nodes = dump()
        txt = " | ".join(x.text for x in nodes if x.text)
        busy = any(x.text in (S("stop_scan"), S("pause_scan"), S("resume_scan")) for x in nodes)
        log("scan", "busy" if busy else "idle", re.findall(r"\d+ / \d+|\d+ resolvers[^|]*", txt)[:3])
        if not busy:
            break
    debug("scan-done")


def wait_scan_idle(timeout=900):
    """Wait until no resolver scan runs (Home card shows Scan, not Stop)."""
    nav("nav_home")
    scroll_top()
    end = time.time() + timeout
    while time.time() < end:
        nodes = dump()
        stop = find(text=S("stop_scan"), nodes=nodes)
        scan = find(text=S("test_resolvers_button"), nodes=nodes)
        log("scan wait", "stop" if stop else "", "scan" if scan else "")
        if scan and not stop:
            return True
        time.sleep(10)
    return False


def update_geo():
    nav("nav_settings")
    scroll_top()
    n = scroll_to(1300, text=S("geo_files_update"))
    if n:
        tap(n.cx, n.cy, 2)
        time.sleep(40)
        debug("geo-updated")


# ---------------------------------------------------------------- captures
Y_SECTION = 420  # raw y of a section title: card top just under the top bar


def settings_at(text, y=Y_SECTION):
    """Fresh from the top every time (no drift from the previous shot)."""
    nav("nav_settings")
    scroll_top()
    return scroll_to(y, text=text)


def cap_settings():
    # 1.0.8 order: Connection, Resolvers, Protection, Routing, Proxy,
    # Share, Bandwidth (speed limit), Appearance, Backup, Diagnostics.
    nav("nav_settings")
    scroll_top()
    shot("06")  # Connection section at top
    settings_at(S("section_resolvers"))
    shot("10")
    settings_at(S("section_protection"))
    shot("09")
    settings_at(S("section_routing"))
    shot("13")
    settings_at(S("section_proxy"))
    shot("07")
    settings_at(S("share_section"), Y_SECTION + 300)
    set_switch(S("share_enable"), True)
    time.sleep(5)
    set_switch(S("share_require_auth"), True)
    time.sleep(2)
    settings_at(S("share_section"))
    shot("11")
    n = tap_text(S("share_show_qr"), wait=2.5)
    if n:
        shot("12")
        tap_text(S("close"), wait=1.5) or back()


def cap_perapp():
    nav("nav_settings")
    scroll_top()
    n = scroll_to(1200, regex="^" + re.escape(S("per_app_routing")) + r" \(")
    if n:
        tap(n.cx, n.cy, 3)
        shot("14")
        back()


def cap_nettest():
    nav("nav_settings")
    scroll_top()
    n = scroll_to(1300, text=S("network_test"))
    if not n:
        return
    tap(n.cx, n.cy, 2.5)
    tap_text(S("network_test_start"), wait=3)
    verdicts = [S(k) for k in ("network_test_verdict_ok", "network_test_verdict_tcp_only",
                               "network_test_verdict_zone_blocked", "network_test_verdict_dns_blocked",
                               "network_test_verdict_no_server")]
    end = time.time() + 240
    while time.time() < end:
        nodes = dump()
        if any(x.text in verdicts for x in nodes) and not find(text=S("network_test_stop"), nodes=nodes):
            break
        time.sleep(5)
    scroll_top(3)
    shot("08")
    back()


def cap_servers():
    nav("nav_servers")
    scroll_top()
    shot("05")
    r = find(desc=S("add_server"))
    if r:
        tap(r[-1].cx, r[-1].cy, 2)
        shot("03")
        back()
    open_link(link("Sample — Istanbul" if LANG == "en" else "نمونه — استانبول",
                   "i.demo.example.com", base64.b64encode(os.urandom(32)).decode()))
    shot("04")
    tap_text(S("cancel"), wait=1.5)


def cap_about():
    nav("nav_about")
    scroll_top(3)
    shot("15")


def cap_home(name):
    nav("nav_home")
    scroll_top()
    shot(name)


def cap_dark_home():
    nav("nav_home")
    scroll_top()
    r = find(desc=S("cd_theme_to_dark"))
    if r:
        tap(r[0].cx, r[0].cy, 3)
        shot("16")
        r = find(desc=S("cd_theme_to_light"))
        if r:
            tap(r[0].cx, r[0].cy, 2)
    else:
        log("theme toggle not found")


def argb(hexrgb):
    v = 0xFF000000 | int(hexrgb.lstrip("#"), 16)
    return v - (1 << 32) if v >= 1 << 31 else v


THEME_XML = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="colors_custom" value="false" />
    <int name="colors_main" value="%d" />
    <int name="colors_accent" value="%d" />
</map>
""" % (argb("#7C3AED"), argb("#06B6D4"))


def write_theme_pair():
    """App closed: store the picked pair (#7C3AED / #06B6D4) with Custom
    off, the way the app keeps it (UnbarPalette, prefs unbar_theme), so
    tapping Custom brings it in. Read once at app start."""
    shell(f"am force-stop {PKG}")
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    with open("/tmp/unbar_theme.xml", "w") as f:
        f.write(THEME_XML)
    adb("push", "/tmp/unbar_theme.xml", "/data/local/tmp/unbar_theme.xml")
    d = f"/data/data/{PKG}/shared_prefs"
    o = shell(f"uid=$(stat -c %u /data/data/{PKG}); mkdir -p {d}; chown $uid:$uid {d}; "
              f"cp /data/local/tmp/unbar_theme.xml {d}/unbar_theme.xml && chown $uid:$uid {d}/unbar_theme.xml "
              f"&& chmod 660 {d}/unbar_theme.xml && restorecon -R {d}; ls -lZ {d}; cat {d}/unbar_theme.xml")
    log("theme prefs:", o.strip().replace("\n", " | ")[:600])


def color_swatch(label):
    nodes = dump()
    r = find(text=label, nodes=nodes)
    if not r:
        log("colour row not found", label)
        return None
    l = r[0]
    c = [n for n in nodes if n.clickable and not n.text and abs(n.cy - l.cy) < 60
         and (n.x2 - n.x1) < 200 and n is not l]
    if c:
        return (c[0].cx, c[0].cy)
    return (l.x2 + 48, l.cy) if LANG == "en" else (l.x1 - 48, l.cy)


def cap_colors():
    step(disconnect)
    write_theme_pair()
    demo_status_bar()
    launch()
    nav("nav_settings")
    scroll_top()
    n = scroll_to(Y_SECTION, text=S("section_appearance"))
    if not n:
        return
    # "Custom" is also a Resolvers chip; take the one in Appearance.
    c = [m for m in wait_for(timeout=8, text=S("colors_custom")) if m.cy > n.cy]
    if not c:
        log("Custom colour chip not found")
        debug("colors-missing")
        return
    tap(c[-1].cx, c[-1].cy, 2.5)
    # the Custom rows (main, accent, reset) are now in the card
    scroll_to(Y_SECTION, text=S("section_appearance"))
    shot("17")
    xy = color_swatch(S("colors_main"))
    if xy:
        tap(*xy, wait=2.5)
        if find(text=S("color_hue")):
            shot("18")
        else:
            log("colour picker did not open")
            debug("picker-missing")
        tap_text(S("cancel"), wait=1.5) or back()
    # Show the picked pair on Home itself, connected.
    step(connect)
    nav("nav_home")
    scroll_top()
    shot("19")
    step(disconnect)
    nav("nav_settings")
    scroll_top()
    scroll_to(Y_SECTION, text=S("section_appearance"))
    # back to Unbar blue and orange
    nodes = dump()
    u = find(text=S("colors_unbar"), nodes=nodes)
    c = find(text=S("colors_custom"), nodes=nodes)
    if u:
        u = min(u, key=lambda m: abs(m.cy - c[-1].cy)) if c else u[-1]
        tap(u.cx, u.cy, 2)
        log("colours back to Unbar")
    else:
        log("Unbar colour chip not found")


def cap_extra():
    # Guide popover from Home.
    nav("nav_home")
    scroll_top()
    r = find(desc=S("guide_title"))
    if r:
        tap(r[0].cx, r[0].cy, 2.5)
        shot("20")
        back()
    # Backup section.
    settings_at(S("section_backup"))
    shot("21")
    # System & diagnostics (logs, history, path diagnostics, update).
    settings_at(S("section_diagnostics"))
    shot("22")
    # Subscription add form.
    nav("nav_servers")
    scroll_top()
    r = find(desc=S("add_server"))
    if r:
        tap(r[-1].cx, r[-1].cy, 2)
        n = tap_text(S("subscription_title"), wait=2.5)
        if n:
            shot("23")
        back()
        back()
    # Support Unbar card from About.
    nav("nav_about")
    scroll_top(3)
    n = tap_text(S("donate_title"), wait=2.5)
    if n:
        shot("24")
        back()
    # Update check at the bottom of Settings.
    nav("nav_settings")
    scroll_top()
    n = scroll_to(1200, text=S("update_check"))
    if n:
        shot("25")


def kill_switch_on():
    nav("nav_settings")
    scroll_top()
    scroll_to(900, text=S("section_protection"))
    set_switch(S("kill_switch_label"), True)


def run_captures():
    step(connect)
    step(wait_scan_idle)
    step(traffic_on)
    time.sleep(60)
    step(cap_home, "01")
    step(cap_dark_home)
    step(cap_settings)
    step(cap_perapp)
    step(cap_nettest)
    step(cap_servers)
    step(cap_about)
    # Proxy mode: tap Proxy on the status card (reconnects in SOCKS mode).
    step(traffic_off)
    def to_proxy():
        nav("nav_home")
        scroll_top()
        tap_text(S("mode_short_proxy"), wait=3)
        wait_connected("status_pill_proxy_ready", 240)
        host_proxy_traffic_on()
        time.sleep(40)
        shot("02")
        host_proxy_traffic_off()
        tap_text(S("mode_short_vpn"), wait=3)
        wait_connected("status_pill_protected", 240)
    step(to_proxy)
    step(cap_extra)
    step(cap_colors)


def to_persian():
    global LANG
    step(disconnect)
    shell(f"am force-stop {PKG}")
    adb("root")
    time.sleep(4)
    adb("wait-for-device")
    names = server_names("fa")
    db = f"/data/data/{PKG}/databases/unbar_database"
    for be, nm in zip(DEMO, names):
        o = shell(f"sqlite3 {db} \"UPDATE servers SET name='{nm}' WHERE zone='{be['zone']}';\" 2>&1; echo rc=$?")
        log("rename", be["zone"], o.strip())
    shell("setprop persist.sys.locale fa-IR; stop; sleep 2; start")
    time.sleep(10)
    adb("wait-for-device")
    for _ in range(60):
        if shell("getprop sys.boot_completed").strip() == "1":
            break
        time.sleep(3)
    time.sleep(15)
    shell("input keyevent 82")
    shell(f"appops set {PKG} ACTIVATE_VPN allow")
    shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    demo_status_bar()
    launch()
    LANG = "fa"  # system locale is fa now; the app follows it until set
    ime_off()
    debug("after-restart")
    # in-app language: فارسی (same label in both languages)
    nav("nav_settings")
    scroll_top()
    n = scroll_to(1200, text="فارسی")
    if n:
        tap(n.cx, n.cy, 5)
    LANG = "fa"
    debug("fa-settings")


def main():
    global LANG
    LANG = "en"
    demo_status_bar()
    launch()
    debug("launch")
    if "en" in ONLY:
        step(setup_servers)
        step(test_latencies)
        step(setup_settings)
        step(ime_off)
        # Restart the app so no text field keeps focus (a cursor showed
        # behind the top bar in round 1).
        shell(f"am force-stop {PKG}")
        launch()
        step(connect)
        step(wait_scan_idle)
        step(update_geo)
        step(kill_switch_on)
        step(test_latencies)
        step(disconnect)
        run_captures()
    if "fa" in ONLY:
        step(to_persian)
        LANG = "fa"
        run_captures()
    log("DONE")


if __name__ == "__main__":
    main()
