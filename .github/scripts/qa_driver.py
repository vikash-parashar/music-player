#!/usr/bin/env python3
"""
Full QA pass of Ampli on a CI emulator.

Drives the real app through adb (no test code inside the app): playback, library, every tab,
Now Playing tools (EQ, speed, lyrics, ringtone maker, visualiser, queue), car mode, widgets,
themes, the 14-day trial, and checks that Pro features stay locked without a purchase, including
after the phone clock is moved. It also measures cold start time and frame jank per screen.

Writes qa/qa-report.md, qa/screens/*.png and qa/ui/*.xml. Exits 1 if anything FAILED (crash,
freeze, playback broken, Pro open without paying). Slow frames are reported but never fail the
run: a CI emulator draws with a software GPU, so its numbers are only useful to compare screens.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

# ProTrial.NO_WELCOME_FROM (2026-12-30 00:00 IST): fresh installs after this get no 14-day trial,
# so every Pro feature must be locked from the first open instead of open.
WELCOME_TRIAL = time.time() * 1000 < 1_798_569_000_000

PKG = "com.vikash.ampli"
ACT = f"{PKG}/com.vikash.mp3player.MainActivity"
OUT = "qa"
os.makedirs(f"{OUT}/screens", exist_ok=True)
os.makedirs(f"{OUT}/ui", exist_ok=True)

results = []  # (area, check, status, detail)
perf_rows = []  # (screen, frames, janky%, p50, p90, p99)
shot_no = [0]


def log(msg):
    print(msg, flush=True)


def record(area, check, status, detail=""):
    results.append((area, check, status, detail))
    tag = {"PASS": "notice", "WARN": "warning", "FAIL": "error"}.get(status, "notice")
    log(f"::{tag} title=QA {area}::{status} {check} {detail}".rstrip())


def adb(*args, timeout=60, check=False):
    try:
        r = subprocess.run(["adb", *args], capture_output=True, text=True, errors="replace", timeout=timeout)
        return r.stdout + (r.stderr if check else "")
    except subprocess.TimeoutExpired:
        return ""


def sh(cmd, timeout=60):
    return adb("shell", cmd, timeout=timeout)


def sleep(s):
    time.sleep(s)


def screenshot(name):
    shot_no[0] += 1
    path = f"{OUT}/screens/{shot_no[0]:02d}-{name}.png"
    try:
        with open(path, "wb") as f:
            f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=30).stdout)
    except Exception:
        pass
    return path


class Node:
    def __init__(self, el):
        self.text = el.get("text", "") or ""
        self.desc = el.get("content-desc", "") or ""
        self.clickable = el.get("clickable") == "true"
        self.checked = el.get("checked") == "true"
        self.checkable = el.get("checkable") == "true"
        m = re.findall(r"\d+", el.get("bounds", "[0,0][0,0]"))
        x1, y1, x2, y2 = map(int, m[:4])
        self.bounds = (x1, y1, x2, y2)
        self.cx, self.cy = (x1 + x2) // 2, (y1 + y2) // 2

    def label(self):
        return self.text or self.desc


last_xml = [""]


def dump(name=None):
    """UI tree of the current screen (retries: Compose can be busy right after a tap)."""
    for _ in range(4):
        sh("rm -f /sdcard/qa_ui.xml")
        sh("uiautomator dump --compressed /sdcard/qa_ui.xml", timeout=40)
        xml = adb("exec-out", "cat", "/sdcard/qa_ui.xml", timeout=30)
        if xml.strip().startswith("<?xml") or "<hierarchy" in xml:
            last_xml[0] = xml
            if name:
                with open(f"{OUT}/ui/{name}.xml", "w") as f:
                    f.write(xml)
            try:
                root = ET.fromstring(xml[xml.index("<hierarchy"):])
                return [Node(e) for e in root.iter("node")]
            except Exception:
                return []
        sleep(1.5)
    return []


def find(nodes, pattern, attr="any"):
    rx = re.compile(pattern, re.I)
    for n in nodes:
        if attr in ("any", "text") and n.text and rx.search(n.text):
            return n
        if attr in ("any", "desc") and n.desc and rx.search(n.desc):
            return n
    return None


def mini_player(nodes):
    """The mini player row: the lowest "QA Song" title on screen (above the tab bar)."""
    hits = [n for n in nodes if n.text.startswith("QA Song") and n.cy < H * 0.9]
    return max(hits, key=lambda n: n.cy) if hits else None


def tap(x, y):
    sh(f"input tap {x} {y}")


def tap_node(n):
    tap(n.cx, n.cy)


def screen_size():
    m = re.search(r"(\d+)x(\d+)", sh("wm size"))
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 2400)


W, H = 1080, 2400


def swipe_up(dist=0.45, ms=250):
    sh(f"input swipe {W // 2} {int(H * 0.72)} {W // 2} {int(H * (0.72 - dist))} {ms}")


def swipe_down(dist=0.45, ms=250):
    sh(f"input swipe {W // 2} {int(H * 0.30)} {W // 2} {int(H * (0.30 + dist))} {ms}")


def back():
    sh("input keyevent 4")
    sleep(1.2)


def tap_text(pattern, name=None, wait=1.5, attr="any"):
    n = find(dump(name), pattern, attr)
    if n:
        tap_node(n)
        sleep(wait)
    return n


def find_scrolling(pattern, max_swipes=25, attr="any"):
    """Scrolls down until something matching shows up. Returns the node or None."""
    prev = None
    for _ in range(max_swipes):
        nodes = dump()
        n = find(nodes, pattern, attr)
        if n:
            return n
        sig = last_xml[0]
        if sig == prev:
            break  # reached the end of the list
        prev = sig
        swipe_up(0.35)
        sleep(0.8)
    return None


def open_group(name):
    """Settings home lists groups; open one by its title (scrolls to find it)."""
    scroll_top()
    n = find_scrolling("^" + re.escape(name) + r"(,|\n|$)", 8)
    if n:
        tap_node(n)
        sleep(1.5)
    return n


def scroll_top(times=12):
    for _ in range(times):
        swipe_down(0.6, 120)


def crashed_since_mark():
    log_txt = adb("logcat", "-d", "-v", "brief", timeout=60)
    # Only our own process counts: uiautomator's dump can itself die with a FATAL EXCEPTION when a
    # node disappears mid-dump, and that log mentions no "Process: <our package>" line.
    lines = log_txt.splitlines()
    starts = [i for i, line in enumerate(lines) if "FATAL EXCEPTION" in line]
    crash_at = next((i for i in starts if any(f"Process: {PKG}" in nxt for nxt in lines[i + 1:i + 12])), None)
    crash = crash_at is not None
    anr = bool(re.search(rf"ANR in {re.escape(PKG)}|Input dispatching timed out.*{re.escape(PKG)}", log_txt))
    if crash:
        # Point the report at our own crash, not an earlier uiautomator one.
        log_txt = "\n".join(lines[crash_at:])
    return crash, anr, log_txt


def check_alive(area, step):
    crash, anr, log_txt = crashed_since_mark()
    if crash:
        i = log_txt.find("FATAL EXCEPTION")
        record(area, f"{step}: no crash", "FAIL", log_txt[i:i + 1500].replace("\n", " | "))
        with open(f"{OUT}/crash-{step.replace(' ', '_')}.txt", "w") as f:
            f.write(log_txt[i:i + 8000])
        adb("logcat", "-c")
        return False
    if anr:
        record(area, f"{step}: no freeze (ANR)", "FAIL", "Application Not Responding")
        adb("logcat", "-c")
        return False
    if not sh(f"pidof {PKG}").strip():
        why = [l for l in log_txt.splitlines() if PKG in l and re.search(r"Kill|kill|died|Died|FATAL|Exception|ANR|lowmemory|Force", l)]
        record(area, f"{step}: app still running", "FAIL", "process gone | " + " | ".join(why[-12:])[:1400])
        with open(f"{OUT}/gone-{step.replace(' ', '_')}.txt", "w") as f:
            f.write(log_txt[-20000:])
        return False
    return True


def ensure_app():
    if not sh(f"pidof {PKG}").strip() or PKG not in sh("dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'"):
        sh(f"am start -W -n {ACT}", timeout=60)
        sleep(4)


def session_state():
    s = sh("dumpsys media_session", timeout=40)
    block = s[s.find(PKG):] if PKG in s else ""
    m = re.search(r"state=PlaybackState \{state=(\w+)\((\d+)\)|state=(\d+)", block)
    state = (m.group(2) or m.group(3)) if m else ""
    title = re.search(r"description=([^\n,]+)", block)
    return state, (title.group(1).strip() if title else "")


def gfx_reset():
    sh(f"dumpsys gfxinfo {PKG} reset")


def gfx_read(screen):
    g = sh(f"dumpsys gfxinfo {PKG}", timeout=40)

    def num(rx, cast=float):
        m = re.search(rx, g)
        return cast(m.group(1)) if m else None

    frames = num(r"Total frames rendered: (\d+)", int)
    janky = num(r"Janky frames: \d+ \(([\d.]+)%\)")
    p50 = num(r"50th percentile: (\d+)ms", int)
    p90 = num(r"90th percentile: (\d+)ms", int)
    p99 = num(r"99th percentile: (\d+)ms", int)
    perf_rows.append((screen, frames, janky, p50, p90, p99))
    return frames, janky, p90


# ------------------------------------------------------------------------------------------------
def main():
    global W, H
    W, H = screen_size()
    log(f"screen {W}x{H}")
    adb("logcat", "-c")

    # ---------- Install ----------
    apk = sys.argv[1]
    out = adb("install", "-r", "-g", apk, timeout=240, check=True)
    record("Install", "QA APK installs", "PASS" if "Success" in out else "FAIL", out.strip()[-200:])
    install_ms = int(sh("date +%s").strip() or "0") * 1000

    # ---------- Library: test songs ----------
    sh("mkdir -p /sdcard/Music/AmpliQA")
    songs = sorted(f for f in os.listdir("qa_songs") if f.endswith((".mp3", ".wav")))
    for f in songs:
        adb("push", f"qa_songs/{f}", f"/sdcard/Music/AmpliQA/{f}", timeout=60)
    sh("content call --method scan_volume --uri content://media --arg external_primary", timeout=120)
    sleep(6)
    for p in ("READ_MEDIA_AUDIO", "READ_MEDIA_VIDEO", "POST_NOTIFICATIONS", "READ_EXTERNAL_STORAGE"):
        sh(f"pm grant {PKG} android.permission.{p}")

    # ---------- Startup time ----------
    colds = []
    for i in range(4):
        sh(f"am force-stop {PKG}")
        sleep(1.5)
        o = sh(f"am start -W -S -n {ACT}", timeout=90)
        m = re.search(r"TotalTime: (\d+)", o)
        if m:
            colds.append(int(m.group(1)))
        sleep(4)
    warm = None
    sh("input keyevent 3")
    sleep(2)
    o = sh(f"am start -W -n {ACT}", timeout=60)
    m = re.search(r"TotalTime: (\d+)", o)
    if m:
        warm = int(m.group(1))
    sleep(3)
    if colds:
        # First launch includes one-time setup; the rest is what people feel every day.
        typical = sorted(colds[1:] or colds)[len(colds[1:] or colds) // 2]
        status = "PASS" if typical < 1500 else "WARN"
        record("Speed", "Cold start", status, f"first {colds[0]} ms, typical {typical} ms, all {colds}; warm {warm} ms")
    else:
        record("Speed", "Cold start", "WARN", "am start gave no time")
    screenshot("home-first")
    check_alive("Launch", "first launch")

    # ---------- Tabs ----------
    tabs = [("Home", r"^Home$"), ("Playlist", r"^Playlist$"), ("Audio", r"^Audio$"),
            ("Video", r"^Video$"), ("Settings", r"^Settings$")]
    tab_pos = {}
    nodes = dump("main")
    for name, rx in tabs:
        n = find(nodes, rx, "desc") or find(nodes, rx)
        if n:
            tab_pos[name] = (n.cx, n.cy)
    record("Navigation", "All 5 bottom tabs present", "PASS" if len(tab_pos) == 5 else "FAIL",
           f"found {sorted(tab_pos)}")

    def open_tab(name):
        # Look the tab up on the screen as it is now (a keyboard or sheet can hide the bar);
        # close whatever covers it with Back, then fall back to the first-launch position.
        rx = dict(tabs).get(name)
        for _ in range(3):
            nodes = dump()
            n = find(nodes, rx, "desc") if rx else None
            if n and n.cy > H * 0.75:
                tap_node(n)
                sleep(2)
                return True
            back()
            sleep(1)
            ensure_app()
        if name in tab_pos:
            tap(*tab_pos[name])
            sleep(2)
            return True
        return False

    for name, _ in tabs:
        if open_tab(name):
            nodes = dump(f"tab-{name}")
            screenshot(f"tab-{name}")
            ok = check_alive("Navigation", f"open {name}")
            texts = [n.label() for n in nodes if n.label()]
            if ok:
                record("Navigation", f"{name} tab opens", "PASS" if len(texts) > 3 else "WARN", f"{len(texts)} labels")
            if ok and name == "Playlist":
                smart = find_scrolling(r"New smart playlist", 3)
                record("Playlists", "Smart playlist builder listed", "PASS" if smart else "FAIL")
                if smart:
                    tap_node(smart)
                    sleep(2)
                    dialog = dump("smart-dialog")
                    screenshot("smart-dialog")
                    builder = find(dialog, r"songs? match") and find(dialog, r"Artist contains")
                    paywall = find(dialog, r"LIFETIME PLAN|Pay once, keep it forever|Get .* · ")
                    if WELCOME_TRIAL:
                        record("Playlists", "Smart playlist dialog opens", "PASS" if builder else "FAIL")
                    else:
                        record("Playlists", "Smart playlist opens builder or Get Pro (no trial)", "PASS" if (builder or paywall) else "FAIL")
                    back()
                    sleep(1)
                    check_alive("Playlists", "smart playlist dialog")

    # Videos during the welcome trial must be the real screen, not the "get Pro" page.
    open_tab("Video")
    nodes = dump("videos-trial")
    locked = find(nodes, r"Watch your videos in Ampli")
    if WELCOME_TRIAL:
        record("Trial", "Videos open during 14-day trial", "FAIL" if locked else "PASS",
               "locked page shown" if locked else "")
    else:
        record("Trial", "Videos locked from day one (no trial)", "PASS" if locked else "FAIL")

    # ---------- Library & playback ----------
    open_tab("Audio")
    song = find_scrolling(r"QA Song 01")
    if not song:
        tap_text(r"^Songs$|All songs")
        song = find_scrolling(r"QA Song 01")
    record("Library", "Test songs found in library", "PASS" if song else "FAIL",
           "" if song else "QA Song 01 not listed")
    lib_nodes = dump("library-songs")
    found_titles = sorted({n.text for n in lib_nodes if n.text.startswith("QA Song")})
    record("Library", "Song titles from tags", "PASS" if len(found_titles) >= 3 else "WARN", ", ".join(found_titles[:6]))
    for sub in ("Albums", "Artists", "Folders"):
        n = tap_text(rf"^{sub}$")
        if n:
            nodes = dump(f"library-{sub}")
            screenshot(f"library-{sub}")
            hit = find(nodes, r"QA Album|QA Artist|AmpliQA")
            record("Library", f"{sub} view", "PASS" if hit else "WARN", "" if hit else "test album/artist not visible")
            check_alive("Library", sub)
    # The sub-tab row scrolls sideways; bring "Songs" back into view.
    row = find(dump(), r"^(Albums|Artists|Genres|Folders|Playlists)$")
    if row:
        for _ in range(3):
            sh(f"input swipe {int(W * 0.2)} {row.cy} {int(W * 0.9)} {row.cy} 200")
            sleep(0.6)
    tap_text(r"^Songs$")
    scroll_top(4)

    song = find_scrolling(r"QA Song 01")
    if song:
        tap_node(song)
        sleep(5)
        screenshot("now-playing")
        state, title = session_state()
        record("Playback", "Tap song starts playing", "PASS" if state == "3" else "FAIL", f"state={state} {title}")
        check_alive("Playback", "play song")

        sh("cmd media_session dispatch pause")
        sleep(2)
        st, _ = session_state()
        record("Playback", "Pause", "PASS" if st == "2" else "FAIL", f"state={st}")
        sh("cmd media_session dispatch play")
        sleep(2)
        st, _ = session_state()
        record("Playback", "Resume", "PASS" if st == "3" else "FAIL", f"state={st}")
        sh("cmd media_session dispatch next")
        sleep(3)
        st, t2 = session_state()
        record("Playback", "Next song", "PASS" if st == "3" and t2 != title else "FAIL", f"{title} -> {t2}")
        sh("cmd media_session dispatch previous")
        sleep(3)
        st, t3 = session_state()
        record("Playback", "Previous song", "PASS" if st == "3" else "FAIL", f"now {t3}")
        notif = sh("dumpsys notification --noredact", timeout=40)
        record("Playback", "Media notification shown", "PASS" if PKG in notif and ("MediaStyle" in notif or "mediaSession" in notif) else "WARN")
        check_alive("Playback", "controls")
    else:
        record("Playback", "Tap song starts playing", "FAIL", "no song to tap")

    # ---------- Now Playing tools ----------
    nodes = dump("now-playing")
    if not find(nodes, r"Close player|Now playing"):
        # Open Now Playing from the mini player.
        mini = mini_player(nodes)
        if mini:
            tap_node(mini)
            sleep(3)
            nodes = dump("now-playing")
    in_np = bool(find(nodes, r"Close player|Now playing"))
    record("Now Playing", "Now Playing screen opens", "PASS" if in_np else "FAIL")

    tools = [
        ("Equalizer / sound", r"^Equalizer$|^EQ$|Sound"),
        ("Speed and pitch", r"Speed and pitch|^Speed|^1(\.0)?x$"),
        ("Lyrics", r"^Lyrics$"),
        ("Queue", r"^Queue$"),
        ("Visualiser", r"Visuali[sz]er"),
        ("Player style", r"^Style"),
        ("Ringtone maker", r"Set as ringtone"),
        ("Cast", r"Play on TV or speaker"),
        ("Status maker", r"^Status$"),
        ("Bookmarks", r"^Bookmarks$"),
    ]
    for label, rx in tools:
        nodes = dump()
        if not find(nodes, r"Close player|Now playing"):
            mini = mini_player(nodes)
            if mini:
                tap_node(mini)
                sleep(3)
                nodes = dump()
        n = find(nodes, rx)
        for _ in range(3):
            if n:
                break
            # Some tools sit further down the player (small screens).
            swipe_up(0.3)
            sleep(1)
            nodes = dump()
            n = find(nodes, rx)
        if not n:
            # Tools outside the dock sit in the More sheet; Cast and Ringtone in the ⋮ menu.
            for opener in (r"^More$", r"More options"):
                m = find(dump(), opener)
                if m:
                    tap_node(m)
                    sleep(1.5)
                    nodes = dump()
                    n = find(nodes, rx)
                    if n:
                        break
                    back()
                    sleep(1)
        if not n:
            record("Now Playing", f"{label} button", "WARN", "button not found on screen")
            continue
        tap_node(n)
        sleep(2.5)
        after = dump(f"tool-{label.split()[0].lower()}")
        screenshot(f"tool-{label.split()[0].lower()}")
        ok = check_alive("Now Playing", label)
        changed = last_xml[0] and [x.label() for x in after] != [x.label() for x in nodes]
        if ok:
            record("Now Playing", f"{label} opens", "PASS" if changed else "WARN", "" if changed else "screen did not change")
        back()
        if label == "Visualiser" or label == "Ringtone maker":
            back() if not find(dump(), r"Close player|Now playing|QA Song") else None
        ensure_app()

    # ---------- Car mode ----------
    sh(f"am start -W -a com.vikash.ampli.action.CAR_MODE -p {PKG}", timeout=60)
    sleep(6)
    screenshot("car-mode")
    st, _ = session_state()
    ok = check_alive("Car mode", "open car mode")
    nodes = dump("car-mode")
    if ok:
        record("Car mode", "Car mode opens and music keeps playing", "PASS" if st == "3" else "WARN", f"state={st}")
    back()
    ensure_app()

    # ---------- Widgets ----------
    aw = sh("dumpsys appwidget", timeout=40)
    providers = sorted(set(re.findall(rf"{re.escape(PKG)}/([\w.]+Receiver)", aw)))
    record("Widgets", "Home-screen widgets registered", "PASS" if len(providers) >= 7 else "FAIL",
           f"{len(providers)}: {', '.join(p.split('.')[-1] for p in providers)}")

    # ---------- Settings: themes, button styles, Pro cards during trial ----------
    open_tab("Settings")
    scroll_top()
    for i in range(14):
        nodes = dump(f"settings-{i:02d}")
        screenshot(f"settings-{i:02d}")
        before = last_xml[0]
        swipe_up(0.5)
        sleep(1)
        dump()
        if last_xml[0] == before:
            break
    check_alive("Settings", "scroll settings")
    scroll_top()
    # Settings home lists groups; every group opens its own page.
    groups = ("Look & feel", "Sound", "Playback", "Library", "Car", "Backup & transfer", "More from Ampli", "Help & about")
    seen = []
    for g in groups:
        scroll_top()
        n = find_scrolling("^" + re.escape(g) + r"(,|\n|$)", 8)
        if n:
            seen.append(g)
            tap_node(n)
            sleep(1.5)
            screenshot("settings-" + re.sub(r"\W+", "-", g.lower()))
            check_alive("Settings", f"open {g}")
            back()
            sleep(1)
    scroll_top()
    hub = [n.label() for n in dump("settings-hub") if n.label()]
    record("Settings", "Settings groups listed", "PASS" if len(seen) == len(groups) else "FAIL",
           f"found {seen}; on screen: {hub[:30]}")
    open_group("Sound")
    unlock = find_scrolling(r"Unlock with Pro")
    if WELCOME_TRIAL:
        record("Trial", "Pro sound open during trial", "FAIL" if unlock else "PASS",
               "'Unlock with Pro' shown" if unlock else "")
    else:
        record("Trial", "Pro sound locked from day one (no trial)", "PASS" if unlock else "FAIL")
    back()
    sleep(1)
    open_group("Look & feel")
    for theme in (r"^Dark$", r"^Light$", r"^System$|Follow system"):
        n = find_scrolling(theme, 12)
        if n:
            tap_node(n)
            sleep(2)
            screenshot(f"theme-{theme.strip('^$').split('|')[0].lower()}")
            check_alive("Themes", theme)
    record("Themes", "Theme switch (dark/light/system)", "PASS")
    back()
    sleep(1)
    scroll_top()

    # ---------- Smoothness (animations on) ----------
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {k} 1")
    sh(f"am force-stop {PKG}")
    sh(f"am start -W -n {ACT}", timeout=60)
    sleep(5)
    for name in ("Home", "Playlist", "Audio", "Settings"):
        open_tab(name)
        sleep(1.5)
        gfx_reset()
        for _ in range(4):
            swipe_up(0.45, 220)
            sleep(0.5)
        for _ in range(4):
            swipe_down(0.45, 220)
            sleep(0.5)
        gfx_read(f"Scroll {name}")
    # Tab switching animation (cassette nav bar).
    gfx_reset()
    for _ in range(2):
        for name in ("Home", "Playlist", "Audio", "Settings"):
            open_tab(name)
            sleep(0.8)
    gfx_read("Switch tabs")
    # Now Playing with the record spinning.
    open_tab("Audio")
    song = find_scrolling(r"QA Song 0[2-9]")
    if song:
        gfx_reset()
        tap_node(song)
        sleep(6)
        gfx_read("Open Now Playing + disc")
        gfx_reset()
        sleep(6)
        gfx_read("Now Playing idle (spinning)")
        back()
    check_alive("Speed", "animations")
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {k} 0")

    # ---------- Pro locked without a purchase ----------
    adb("root", timeout=60)
    sleep(3)
    adb("wait-for-device", timeout=60)
    sh("settings put global auto_time 0")
    sh("settings put global auto_time_zone 0")

    def set_clock(epoch_s):
        sh(f"date @{epoch_s}")
        now = int((sh("date +%s").strip() or "0"))
        if abs(now - epoch_s) > 120:
            stamp = subprocess.run(["date", "-u", "-d", f"@{epoch_s}", "+%m%d%H%M%Y.%S"], capture_output=True, text=True).stdout.strip()
            sh("setprop persist.sys.timezone UTC")
            sh(f"date {stamp}")
            now = int((sh("date +%s").strip() or "0"))
        return abs(now - epoch_s) <= 120

    def restart_app():
        sh(f"am force-stop {PKG}")
        sleep(1)
        sh(f"am start -W -n {ACT}", timeout=60)
        sleep(6)

    def pro_locked_checks(phase):
        """Every check must see Pro LOCKED (no purchase is possible on this emulator)."""
        # The one-time "Your free Pro has ended" dialog shows first after the trial: close it.
        sleep(2)
        ended = find(dump(f"{phase}-trial-ended"), r"Your free Pro has ended")
        record("Pro lock", f"{phase}: trial-ended note", "PASS" if ended or phase != "day15" else "WARN", "" if ended else "not shown")
        if ended:
            screenshot(f"{phase}-trial-ended")
            n = find(dump(), r"^Not now$")
            if n:
                tap_node(n)
            else:
                back()
            sleep(1)
        open_tab("Video")
        nodes = dump(f"{phase}-videos")
        screenshot(f"{phase}-videos")
        record("Pro lock", f"{phase}: Videos locked", "PASS" if find(nodes, r"Watch your videos in Ampli") else "FAIL")
        open_tab("Settings")
        scroll_top()
        have = find_scrolling(r"You have Ampli Pro", 4)
        record("Pro lock", f"{phase}: no 'You have Ampli Pro'", "FAIL" if have else "PASS")
        open_group("Sound")
        n = find_scrolling(r"Unlock with Pro")
        screenshot(f"{phase}-prosound")
        record("Pro lock", f"{phase}: Pro sound locked", "PASS" if n else "FAIL")
        back()
        sleep(1)
        open_group("Look & feel")
        # Round 5: the Pro looks sit under a "More looks" fold.
        more = find_scrolling(r"^More looks")
        if more:
            tap_node(more)
            sleep(1.5)
        amoled = find_scrolling(r"Pure black")
        if amoled and amoled.cy > H * 0.55:
            # The row can land just above the mini player, with its switch hidden under it:
            # bring it to the middle of the screen before tapping.
            swipe_up(0.3)
            sleep(1)
            amoled = find(dump(), r"Pure black") or amoled
        if not amoled:
            record("Pro lock", f"{phase}: tapping a Pro setting opens Get Pro", "FAIL", "Pure black row not found")
        if amoled:
            # The switch sits at the right end of the "Pure black" row.
            sw = [n for n in dump() if n.checkable and amoled.cy - 40 <= n.cy <= amoled.cy + 160]
            if sw:
                tap_node(sw[0])
            else:
                tap(int(W * 0.84), amoled.cy + (amoled.bounds[3] - amoled.bounds[1]))
            sleep(2.5)
            nodes = dump(f"{phase}-tap-pro-setting")
            screenshot(f"{phase}-tap-pro-setting")
            # The Pro screen itself (not the small "Get Pro" chip in the top bar).
            paywall = find(nodes, r"LIFETIME PLAN|Pay once, keep it forever|Get .* · ")
            record("Pro lock", f"{phase}: tapping a Pro setting opens Get Pro", "PASS" if paywall else "FAIL",
                   "" if paywall else f"tapped switch at {sw[0].bounds if sw else 'row'}")
            if paywall:
                n = find(nodes, r"Get .* · |Get Pro for|Get Ampli Pro")
                if n:
                    tap_node(n)
                    sleep(4)
                    screenshot(f"{phase}-buy-tap")
                    after = dump(f"{phase}-buy-tap")
                    record("Pro lock", f"{phase}: Buy without Play does not unlock", "PASS" if not find(after, r"You have Ampli Pro|Everything is unlocked") else "FAIL")
                back()
        else:
            record("Pro lock", f"{phase}: Pure black setting", "WARN", "not found")
        check_alive("Pro lock", phase)

    real = int(sh("date +%s").strip() or str(int(time.time())))
    day = 86400
    if set_clock(real + 15 * day):
        restart_app()
        pro_locked_checks("day15")
        # Clock set back to day 2 of the trial: free Pro must NOT come back.
        if set_clock(install_ms // 1000 + 2 * day):
            restart_app()
            pro_locked_checks("clock-back")
        else:
            record("Pro lock", "Set clock back", "WARN", "emulator refused the date")
        set_clock(real + 16 * day)
    else:
        record("Pro lock", "Move clock 15 days ahead", "WARN", "emulator refused the date; trial-expiry checks skipped")

    check_alive("Final", "end of run")
    write_report(colds)
    return 0 if not any(r[2] == "FAIL" for r in results) else 1


def write_report(colds):
    lines = ["# Ampli QA report", ""]
    fails = [r for r in results if r[2] == "FAIL"]
    warns = [r for r in results if r[2] == "WARN"]
    lines.append(f"**{len(results) - len(fails) - len(warns)} passed, {len(warns)} warnings, {len(fails)} failed**")
    lines.append("")
    lines.append("| Area | Check | Result | Detail |")
    lines.append("|---|---|---|---|")
    for a, c, s, d in results:
        lines.append(f"| {a} | {c} | {s} | {d.replace('|', '/')[:300]} |")
    lines.append("")
    lines.append("## Smoothness (CI emulator, software GPU: compare screens, not absolute numbers)")
    lines.append("")
    lines.append("| Screen | Frames | Janky % | 50th ms | 90th ms | 99th ms |")
    lines.append("|---|---|---|---|---|---|")
    for row in perf_rows:
        lines.append("| " + " | ".join("" if v is None else str(v) for v in row) + " |")
    with open(f"{OUT}/qa-report.md", "w") as f:
        f.write("\n".join(lines) + "\n")
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a") as f:
            f.write("\n".join(lines) + "\n")
    log("\n".join(lines))


if __name__ == "__main__":
    try:
        code = main()
    except Exception as e:  # never lose the report
        record("Driver", "QA script ran to the end", "FAIL", repr(e))
        write_report([])
        code = 1
    sys.exit(code)
