#!/usr/bin/env python3
"""
Full screen gallery of the real app, for the owner to look over every look, mode, setting and
button before a release. Runs on a CI emulator like store_shots.py (same demo library from
store_media.py), but covers everything instead of the 8 Play screens.

Each shard is one CI job so the set fits in the time limit:
  screens-day    every screen, sheet, dialog and settings page (English, day)
  screens-night  the same at night
  screens-hi     the main screens in Hindi
  looks-day-1..4   every app look (skin, a quarter each) on its main screens, by day
  looks-night-1..4 the same at night
  styles-colours   colour themes by day and night
  styles         colour themes, button colours, bottom bars, seek bars, song menu styles,
                 lock screen covers, background
  styles-np      Now Playing styles (day and night) and visualisers

Option lists are read from the app's own Kotlin and strings.xml, so a look added later shows up
without changing this file. Nothing here fails the job: a missing screen is only logged.

Usage: gallery_shots.py <apk> <shard>
Writes gallery/<shard>/NNN-name.png, gallery/<shard>/manifest.jsonl and gallery/<shard>/log.txt.
"""
import glob
import hashlib
import json
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

sys.path.insert(0, os.path.dirname(__file__))
import qa_driver as q  # noqa: E402  (helpers only)

PKG, ACT = q.PKG, q.ACT
RES = "app/src/main/res"
SRC = "app/src/main/java/com/vikash/mp3player"
SHARD = sys.argv[2] if len(sys.argv) > 2 else "screens-day"
OUT = f"gallery/{SHARD}"
os.makedirs(OUT, exist_ok=True)
LOG = open(f"{OUT}/log.txt", "a")
MANIFEST = open(f"{OUT}/manifest.jsonl", "a")
section = ["Start"]
shot_no = [0]
SONG = "Neon Monsoon"


def log(msg):
    print(msg, flush=True)
    LOG.write(msg + "\n")
    LOG.flush()


# ---------------------------------------------------------------- strings
def load_strings(folder):
    out = {}
    for f in glob.glob(f"{RES}/{folder}/strings*.xml"):
        try:
            for e in ET.parse(f).getroot().iter("string"):
                out[e.get("name")] = "".join(e.itertext()).replace("\\'", "'").replace('\\"', '"').strip()
        except ET.ParseError:
            pass
    return out


EN = load_strings("values")
STR = dict(EN)


def S(key):
    return STR.get(key) or EN.get(key) or key


def rx(key, whole=False):
    t = re.escape(S(key))
    for ph in ("%1$s", "%1$d", "%2$s", "%2$d", "%s", "%d"):
        t = t.replace(re.escape(ph), ".*")
    return f"^{t}$" if whole else t


def option_keys(files, prefix, exclude=()):
    """String keys named R.string.<prefix>* in the given Kotlin files, in source order, no repeats."""
    keys = []
    for pattern in files:
        for f in sorted(glob.glob(f"{SRC}/{pattern}")):
            for k in re.findall(r"R\.string\.(" + re.escape(prefix) + r"\w+)", open(f, encoding="utf-8").read()):
                if k not in keys and k not in exclude and k in EN:
                    keys.append(k)
    return keys


# ---------------------------------------------------------------- capture
last_hash = [""]


def anim(on):
    v = "1" if on else "0"
    for k in ("animator_duration_scale", "transition_animation_scale", "window_animation_scale"):
        q.sh(f"settings put global {k} {v}")


def shot(name, title=None, live=False, skip_same=False):
    """Screenshot + manifest line. live=True turns animations on for the picture (moving looks)."""
    if live:
        anim(True)
        q.sleep(3.5)
    else:
        q.sleep(0.9)
    dismiss_anr()
    png = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=30).stdout
    if live:
        anim(False)
    h = hashlib.md5(png).hexdigest()
    if skip_same and h == last_hash[0]:
        return None
    last_hash[0] = h
    shot_no[0] += 1
    fname = f"{shot_no[0]:03d}-{re.sub(r'[^a-z0-9]+', '-', name.lower()).strip('-')}.png"
    with open(f"{OUT}/{fname}", "wb") as f:
        f.write(png)
    MANIFEST.write(json.dumps({"file": fname, "section": section[0], "title": title or name, "shard": SHARD}) + "\n")
    MANIFEST.flush()
    log(f"shot {fname}")
    return fname


def shot_scroll(name, title=None, pages=8):
    """Shoots a long page top to bottom, one picture per screenful, until it stops moving."""
    q.scroll_top(4)
    prev = None
    for i in range(pages):
        sig = "|".join(n.label() for n in q.dump() if n.label())
        if sig == prev:
            break
        prev = sig
        shot(f"{name}-{i + 1}", f"{title or name} ({i + 1})" if i else (title or name), skip_same=True)
        q.sh(f"input swipe {q.W // 2} {int(q.H * 0.78)} {q.W // 2} {int(q.H * 0.30)} 600")
        q.sleep(1.2)
    q.scroll_top(4)


def tree():
    """Current screen as nodes that know their parent and children (to find the tappable box
    next to a label: a look swatch is a clickable box with its name under it)."""
    q.dump()
    xml = q.last_xml[0]
    out = []
    try:
        root = ET.fromstring(xml[xml.index("<hierarchy"):])
    except Exception:
        return out

    def walk(e, parent):
        n = q.Node(e)
        n.parent, n.kids = parent, []
        if parent is not None:
            parent.kids.append(n)
        out.append(n)
        for c in e:
            if c.tag == "node":
                walk(c, n)
    for c in root:
        if c.tag == "node":
            walk(c, None)
    return out


def tap_target(n):
    if n.clickable:
        return n
    p, depth = n.parent, 0
    while p is not None and depth < 4:
        if p.clickable:
            return p
        near = [k for k in p.kids if k is not n and k.clickable]
        if near:
            return min(near, key=lambda k: abs(k.cy - n.cy) + abs(k.cx - n.cx))
        p, depth = p.parent, depth + 1
    return n


def log_screen(tag):
    log(f"{tag}: " + " | ".join(n.label() for n in q.dump() if n.label())[:1200])


def dismiss_anr():
    for _ in range(3):
        nodes = q.dump()
        if not q.find(nodes, r"isn.t responding"):
            return
        n = q.find(nodes, r"^Close app$") or q.find(nodes, r"^Wait$")
        if not n:
            return
        q.tap_node(n)
        q.sleep(1.5)


def find(pattern, attr="any"):
    return q.find(q.dump(), pattern, attr)


def tap(pattern, wait=2.0, scroll=False, attr="any"):
    n = q.find_scrolling(pattern, 12, attr) if scroll else find(pattern, attr)
    if n:
        q.tap_node(n)
        q.sleep(wait)
    else:
        log(f"not found: {pattern}")
    return n


def long_press(n, ms=900):
    q.sh(f"input swipe {n.cx} {n.cy} {n.cx} {n.cy} {ms}")
    q.sleep(1.8)


def restart():
    q.sh(f"am force-stop {PKG}")
    q.sleep(1)
    q.sh(f"am start -W -n {ACT}", timeout=60)
    q.sleep(6)
    close_popups()


def close_popups():
    words = ["Not now", "Maybe later", "Later", "Skip", "No thanks", "Got it", "OK", "Close"]
    words += [S(k) for k in ("common_not_now", "common_later", "common_skip", "common_got_it") if k in STR]
    pattern = "^(" + "|".join(re.escape(w) for w in words) + ")$"
    for _ in range(3):
        n = q.find(q.dump(), pattern)
        if not n:
            return
        q.tap_node(n)
        q.sleep(1.2)


def tab(key):
    for _ in range(3):
        dismiss_anr()
        nodes = q.dump()
        n = q.find(nodes, rx(key, True), "desc") or q.find(nodes, rx(key, True))
        if n and n.cy > q.H * 0.75:
            q.tap_node(n)
            q.sleep(2.2)
            return True
        q.back()
        q.ensure_app()
    log(f"tab not found {key}")
    return False


def at_settings_hub():
    return bool(find(re.escape(S("settings_search_hint"))))


def settings_hub():
    q.sh("cmd statusbar collapse")
    tab("nav_settings")
    for _ in range(3):
        if at_settings_hub():
            break
        q.back()
        tab("nav_settings")
    q.scroll_top(4)


def group(key):
    settings_hub()
    n = q.find_scrolling("^" + rx(key) + r"(,|\n|$)", 10) or q.find_scrolling(rx(key), 10)
    if n:
        q.tap_node(n)
        q.sleep(1.8)
        return True
    log(f"group not found {key}")
    return False


def more_looks():
    """Settings > Look with the "More looks" fold open (the fold remembers its state, so only
    tap it when the App style card is not there yet)."""
    if not group("sg_look"):
        return False
    if q.find_scrolling(rx("skin_card_title", True), 8):
        return True
    q.scroll_top(4)
    n = q.find_scrolling(rx("look_more", True), 10)
    if n:
        q.tap_node(n)
        q.sleep(1.5)
        return True
    return False


def pick(label, siblings=(), attr="any", after=None):
    """Taps an option by its visible label. Scrolls down; for a sideways row, swipes it left.
    after = string key of the card title: only options below that title count (two cards can
    both have a "Classic")."""
    pat = "^" + re.escape(label) + "$"
    q.scroll_top(4)
    seen_title = after is None
    for _ in range(16):
        nodes = tree()
        top = 0
        if after is not None:
            t = q.find(nodes, rx(after, True))
            if t:
                seen_title, top = True, t.cy
            elif not seen_title:
                q.swipe_up(0.35)
                q.sleep(0.7)
                continue
        ok = [x for x in nodes if x.cy > top and x.cy < q.H * 0.88 and re.search(pat, x.text if attr == "text" else x.desc if attr == "desc" else (x.text or x.desc), re.I)]
        if ok:
            q.tap_node(tap_target(ok[0]))
            q.sleep(1.8)
            return True
        row = next((x for x in nodes for s_ in siblings if s_ != label and (x.text == s_ or x.desc == s_) and top < x.cy < q.H * 0.88), None)
        if row:
            for _ in range(6):
                q.sh(f"input swipe {int(q.W * 0.85)} {row.cy} {int(q.W * 0.15)} {row.cy} 400")
                q.sleep(0.8)
                n = next((x for x in tree() if re.search(pat, x.label(), re.I)), None)
                if n:
                    q.tap_node(tap_target(n))
                    q.sleep(1.8)
                    return True
            for _ in range(6):
                q.sh(f"input swipe {int(q.W * 0.15)} {row.cy} {int(q.W * 0.85)} {row.cy} 200")
        q.swipe_up(0.3)
        q.sleep(0.7)
    log_screen(f"option not found: {label} (after {after})")
    return False


def open_now_playing(song=SONG):
    if find(rx("player_close"), "desc"):
        return True
    tab("nav_audio")
    q.scroll_top(4)
    n = q.find_scrolling("^" + re.escape(song) + "$", 8)
    if n:
        q.tap_node(n)
        q.sleep(4)
    if find(rx("player_close"), "desc"):
        return True
    nodes = q.dump()
    hits = [x for x in nodes if x.text == song and x.cy > q.H * 0.6]
    if hits:
        q.tap_node(max(hits, key=lambda x: x.cy))
        q.sleep(3)
    return bool(find(rx("player_close"), "desc"))


def close_now_playing():
    n = find(rx("player_close"), "desc")
    if n:
        q.tap_node(n)
        q.sleep(1.5)


def pause():
    q.sh("cmd media_session dispatch pause")


def chip(key, wait=3.0):
    """Now Playing tool buttons (a sideways row today, a Tool Dock + More sheet later)."""
    pat = rx(key)
    for i in range(8):
        nodes = q.dump()
        n = q.find(nodes, pat)
        if n and n.cy < q.H * 0.97:
            q.tap_node(n)
            q.sleep(wait)
            return n
        if i == 0:
            more = q.find(nodes, r"^(More|" + re.escape(S("common_more")) + ")$") if "common_more" in STR else q.find(nodes, r"^More$")
            if more and more.cy > q.H * 0.6:
                q.tap_node(more)
                q.sleep(1.5)
                continue
        anchor = q.find(nodes, rx("settings_equalizer", True)) or q.find(nodes, rx("player_ab_repeat"))
        y = anchor.cy if anchor else int(q.H * 0.93)
        a, b = (0.85, 0.2) if i < 5 else (0.2, 0.85)
        q.sh(f"input swipe {int(q.W * a)} {y} {int(q.W * b)} {y} 300")
        q.sleep(0.8)
    log(f"chip not found {key}")
    return None


def home():
    q.ensure_app()
    close_popups()


def step(name, fn):
    q.sh("cmd statusbar collapse")
    dismiss_anr()
    log(f"== {name}")
    try:
        fn()
    except Exception as e:  # one broken screen must not cost the rest
        log(f"step {name} failed: {e!r}")
    try:
        if not q.sh(f"pidof {PKG}").strip():
            log(f"app died after {name}; restarting")
            shot(f"crash-after-{name}", f"App closed after: {name}")
            restart()
    except Exception:
        pass
    for _ in range(3):
        if find(rx("player_close"), "desc"):
            close_now_playing()
        if find(rx("nav_home", True), "desc"):
            break
        q.back()
    home()


def night(on):
    q.sh(f"cmd uimode night {'yes' if on else 'no'}")
    q.sleep(2)
    restart()


# ---------------------------------------------------------------- screens
def all_screens(tag=""):
    t = f" {tag}" if tag else ""

    def s_home():
        section[0] = "Home"
        tab("nav_home")
        shot_scroll("home", "Home" + t)

    def s_audio():
        section[0] = "Audio (library)"
        tab("nav_audio")
        shot_scroll("audio-songs", "Audio: Songs" + t, pages=3)
        for key in ("tab_albums", "library_tab_artists", "tab_folders", "tab_genres", "library_tab_playlists"):
            if key in EN and tap("^" + rx(key) + "$", 2):
                shot(f"audio-{key}", f"Audio: {S(key)}{t}")
                if key == "tab_albums":
                    first = find(r"^(Night Signals|Morning Pages|Velvet Skyline)$")
                    if first:
                        q.tap_node(first)
                        q.sleep(2.5)
                        shot("album-detail", "Album page" + t)
                        q.back()
        tap("^" + rx("tab_songs") + "$", 1.5)
        for key in ("library_sort_songs", "library_search_hint", "car_voice_search"):
            n = find(rx(key)) if key in EN else None
            if n and n.cy < q.H * 0.4:
                q.tap_node(n)
                q.sleep(1.8)
                shot(f"audio-{key}", f"Audio: {S(key)}{t}")
                q.sh("input keyevent 111")
                q.back()

    def s_song_menu():
        section[0] = "Song menu"
        tab("nav_audio")
        q.scroll_top(4)
        n = q.find_scrolling("^" + re.escape("Chai at Dawn") + "$", 6)
        if n:
            long_press(n)
            shot("song-select", "Long-press: select songs" + t)
            q.back()
        n = q.find_scrolling("^" + re.escape("Chai at Dawn") + "$", 6)
        if n:
            more = [x for x in q.dump() if x.desc and abs(x.cy - n.cy) < 60 and x.cx > q.W * 0.8]
            if more:
                q.tap_node(more[0])
                q.sleep(2)
                shot("song-menu", "Song menu (⋮)" + t)
                q.swipe_up(0.4)
                q.sleep(1)
                shot("song-menu-2", "Song menu, lower part" + t, skip_same=True)
                q.back()

    def s_playlist():
        section[0] = "Playlist"
        tab("nav_playlist")
        shot_scroll("playlist", "Playlist" + t)
        for key in ("library_lossless", "library_stats_subtitle", "fav_title", "smart_title"):
            if key not in EN:
                continue
            tab("nav_playlist")
            n = q.find_scrolling(rx(key), 10)
            if n:
                q.tap_node(n)
                q.sleep(2.5)
                shot(f"playlist-{key}", f"{S(key)}{t}")
                q.back()

    def s_video():
        section[0] = "Video"
        if tab("nav_video"):
            shot("video", "Video" + t)
            n = find(r"^(Beach evening|Hill road trip)")
            if n:
                q.tap_node(n)
                q.sleep(4)
                shot("video-player", "Video player" + t)
                q.back()

    def s_now_playing():
        section[0] = "Now Playing"
        if open_now_playing():
            q.sleep(2)
            shot("now-playing", "Now Playing" + t, live=True)
            pause()
            shot("now-playing-paused", "Now Playing, paused" + t)
            q.swipe_up(0.4)
            q.sleep(1)
            shot("now-playing-lower", "Now Playing, lower part" + t, skip_same=True)
            q.swipe_down(0.4)
            close_now_playing()
            tab("nav_home")
            shot("mini-player", "Mini player above the bar" + t)

    def s_tools():
        section[0] = "Now Playing tools"
        # (name, how to find it): chip = tool button, desc = icon in the top bar, raw = regex.
        tools = [("chip", "settings_equalizer"), ("raw", r"^[0-9.]+x$"), ("chip", "pstyle_chip"), ("chip", "lyrics_title"),
                 ("chip", "bookmarks_title"), ("chip", "visualizer_title"), ("chip", "status_chip"),
                 ("desc", "player_queue"), ("desc", "party_title"), ("desc", "song_set_ringtone"),
                 ("desc", "cast_play_on_tv"), ("chip", "sleep_timer_chip"), ("chip", "song_info")]
        for how, key in tools:
            if how != "raw" and key not in EN:
                continue
            if not open_now_playing():
                return
            label = "Speed" if how == "raw" else S(key)
            if how == "desc":
                n = find(rx(key, True), "desc")
                if not n:
                    log(f"top button not found {key}")
                    continue
                q.tap_node(n)
                q.sleep(2.5)
            elif how == "raw":
                n = find(key)
                if not n:
                    continue
                q.tap_node(n)
                q.sleep(2.5)
            elif not chip(key):
                continue
            slug = re.sub(r"\W+", "", key)[:20]
            shot(f"tool-{slug}", f"{label}{t}", live=key == "visualizer_title")
            q.swipe_up(0.35)
            q.sleep(1)
            shot(f"tool-{slug}-2", f"{label} (more){t}", skip_same=True)
            for _ in range(2):
                if find(rx("player_close"), "desc"):
                    break
                q.back()
            pause()

    def s_settings():
        section[0] = "Settings"
        settings_hub()
        shot_scroll("settings-home", "Settings" + t)
        for g in ("sg_look", "sg_sound", "sg_playback", "sg_library", "sg_car", "sg_backup", "sg_more", "sg_help"):
            section[0] = f"Settings: {S(g)}"
            if group(g):
                if g == "sg_look":
                    n = q.find_scrolling(rx("look_more", True), 10)
                    if n:
                        q.tap_node(n)
                        q.sleep(1.5)
                shot_scroll(f"settings-{g}", f"Settings > {S(g)}{t}", pages=14 if g == "sg_look" else 8)
        section[0] = "Settings"
        settings_hub()
        q.sh("input tap {} {}".format(q.W // 2, int(q.H * 0.2)))
        n = find(re.escape(S("settings_search_hint")))
        if n:
            q.tap_node(n)
            q.sleep(1)
            q.sh("input text sleep")
            q.sleep(1.5)
            shot("settings-search", "Settings search" + t)
            q.sh("input keyevent 111")
            q.back()

    def s_dialogs():
        section[0] = "Dialogs and sheets"
        if group("sg_playback"):
            n = q.find_scrolling(rx("settings_sleep_timer"), 8)
            if n:
                shot("sleep-timer-card", "Sleep timer card" + t)
        if group("sg_look"):
            n = q.find_scrolling(rx("settings_language"), 8) if "settings_language" in EN else None
            if n:
                q.tap_node(n)
                q.sleep(2.5)
                shot_scroll("language-picker", "Language picker" + t, pages=4)
                q.back()

    def s_pages():
        section[0] = "Other pages"
        settings_hub()
        n = find(rx("pro_name", True)) or find(r"Ampli Pro")
        if n:
            q.tap_node(n)
            q.sleep(3)
            shot_scroll("pro", "Ampli Pro page" + t, pages=5)
            q.back()
        tab("nav_home")
        for key in ("dj_card_title", "home_stories_title", "party_title"):
            if key not in EN:
                continue
            tab("nav_home")
            n = q.find_scrolling(rx(key), 10)
            if n:
                q.tap_node(n)
                q.sleep(4)
                shot(f"page-{key}", f"{S(key)}{t}", live=key == "dj_card_title")
                q.back()
        q.sh(f"am start -W -a com.vikash.ampli.action.CAR_MODE -p {PKG}", timeout=60)
        q.sleep(6)
        shot("car-mode", "Car mode" + t, live=True)
        q.back()
        home()
        if group("sg_backup"):
            for key in ("import_settings_button", "transfer_title"):
                if key in EN and tap(rx(key, True), 3, scroll=True):
                    shot(f"page-{key}", f"{S(key)}{t}")
                    q.back()
        if group("sg_help") and "help_title" in EN and tap(rx("help_title"), 3, scroll=True):
            shot_scroll("help", "Help" + t, pages=4)
            q.back()

    def s_system():
        section[0] = "Outside the app"
        if open_now_playing():
            close_now_playing()
        q.sh("cmd statusbar expand-notifications")
        q.sleep(2.5)
        shot("notification", "Notification player" + t)
        q.sh("cmd statusbar collapse")
        q.sh("locksettings set-disabled false")
        q.sh("input keyevent 26")
        q.sleep(1.5)
        q.sh("input keyevent 224")
        q.sleep(2.5)
        shot("lock-screen", "Lock screen" + t)
        q.sh("input keyevent 82")
        q.sleep(1.5)
        q.sh("wm dismiss-keyguard")
        q.sh("locksettings set-disabled true")
        q.sleep(1)
        home()

    return [("home", s_home), ("audio", s_audio), ("song menu", s_song_menu), ("playlist", s_playlist),
            ("video", s_video), ("now playing", s_now_playing), ("tools", s_tools), ("settings", s_settings),
            ("dialogs", s_dialogs), ("pages", s_pages), ("system", s_system)]


def main_screens(tag):
    keep = {"home", "audio", "playlist", "video", "now playing", "tools", "settings", "pages"}
    return [(n, f) for n, f in all_screens(tag) if n in keep]


# ---------------------------------------------------------------- looks and styles
SKINS = option_keys(["data/UiSkin.kt"], "skin_")
DEFAULT_SKIN = None  # read from UiSkin.Default at start


def default_skin_key():
    src = open(f"{SRC}/data/UiSkin.kt", encoding="utf-8").read()
    m = re.search(r"val Default\s*=\s*(\w+)", src)
    if m:
        m2 = re.search(r"\b" + m.group(1) + r"\(\"\w+\",\s*R\.string\.(\w+)\)", src)
        if m2:
            return m2.group(1)
    return "skin_ampli"


def set_skin(key):
    if not more_looks():
        return False
    return pick(S(key), [S(k) for k in SKINS], after="skin_card_title")


def look_shots(key, tag):
    """The screens where a look shows most: Home, Audio, song menu, Now Playing (+ lyrics),
    Settings home, Look page, Sound page and Help page (forms)."""
    name = S(key)
    tab("nav_home")
    shot(f"{key}-home", f"{name}: Home{tag}", live=True)
    tab("nav_audio")
    q.scroll_top(4)
    shot(f"{key}-audio", f"{name}: Audio{tag}")
    n = find("^Chai at Dawn$")
    if n:
        more = [x for x in q.dump() if x.desc and abs(x.cy - n.cy) < 60 and x.cx > q.W * 0.8]
        if more:
            q.tap_node(more[0])
            q.sleep(2)
            shot(f"{key}-menu", f"{name}: song menu{tag}")
            q.back()
    if open_now_playing():
        q.sleep(2)
        shot(f"{key}-np", f"{name}: Now Playing{tag}", live=True)
        if chip("lyrics_title"):
            shot(f"{key}-lyrics", f"{name}: Lyrics{tag}")
            q.back()
        if chip("settings_equalizer"):
            shot(f"{key}-eq", f"{name}: Equalizer{tag}")
            q.back()
        pause()
        if find(rx("player_close"), "desc"):
            close_now_playing()
    settings_hub()
    shot(f"{key}-settings", f"{name}: Settings{tag}")
    q.swipe_up(0.45)
    q.sleep(1)
    shot(f"{key}-settings-2", f"{name}: Settings, lower{tag}", skip_same=True)
    if more_looks():
        shot(f"{key}-look", f"{name}: Look & feel{tag}")
        q.find_scrolling(rx("skin_card_title", True), 8)
        shot(f"{key}-look-2", f"{name}: App style picker{tag}")
    if group("sg_sound"):
        shot(f"{key}-sound", f"{name}: Sound settings{tag}")
    if group("sg_more"):
        q.swipe_up(0.4)
        q.sleep(1)
        shot(f"{key}-more", f"{name}: More from Ampli{tag}")


def looks(is_night, part, parts=4):
    tag = " (night)" if is_night else " (day)"
    mine = SKINS[part - 1::parts]
    steps = []
    for key in mine:
        def fn(key=key):
            section[0] = f"Look: {S(key)}"
            if set_skin(key):
                look_shots(key, tag)
        steps.append((key, fn))
    steps.append(("reset", lambda: set_skin(default_skin_key())))
    return steps


def styles(part):
    steps = []
    skin_names = [S(k) for k in SKINS]

    def dimension(title, keys, where_shoot, card, setup=None, reset=None):
        names = [S(k) for k in keys]
        for key in keys:
            def fn(key=key):
                section[0] = title
                if setup:
                    setup()
                if not more_looks():
                    return
                if pick(S(key), names, after=card):
                    where_shoot(key)
            steps.append((f"{title}:{key}", fn))
        if reset:
            steps.append((f"{title}:reset", lambda: more_looks() and pick(S(reset), names, after=card)))

    def shoot_home(key):
        tab("nav_home")
        shot(f"home-{key}", S(key), live=True)

    def shoot_home_np(key):
        shoot_home(key)
        if open_now_playing():
            shot(f"np-{key}", f"{S(key)}: Now Playing", live=True)
            pause()
            close_now_playing()

    def shoot_np(key):
        if open_now_playing():
            shot(f"np-{key}", S(key), live=True)
            pause()
            close_now_playing()

    def shoot_menu(key):
        tab("nav_audio")
        q.scroll_top(4)
        n = q.find_scrolling("^Chai at Dawn$", 6)
        if n:
            more = [x for x in q.dump() if x.desc and abs(x.cy - n.cy) < 60 and x.cx > q.W * 0.8]
            if more:
                q.tap_node(more[0])
                q.sleep(2)
                shot(f"menu-{key}", S(key))
                q.back()

    def shoot_lock(key):
        if open_now_playing():
            close_now_playing()
        q.sh("locksettings set-disabled false")
        q.sh("input keyevent 26")
        q.sleep(1.5)
        q.sh("input keyevent 224")
        q.sleep(2.5)
        shot(f"lock-{key}", S(key))
        q.sh("input keyevent 82")
        q.sh("wm dismiss-keyguard")
        q.sh("locksettings set-disabled true")
        q.sleep(1)
        home()

    colours = option_keys(["ui/SettingsProCards.kt"], "color_profile_")
    main_steps = steps
    steps = []
    dimension("Colour themes (day)", colours, shoot_home_np, "prolook_colors", reset="color_profile_ampli")
    steps.append(("night on", lambda: night(True)))
    dimension("Colour themes (night)", colours, shoot_home, "prolook_colors", reset="color_profile_ampli")
    steps.append(("night off", lambda: night(False)))
    colour_steps = steps
    steps = main_steps

    bars = option_keys(["data/NavStyle.kt"], "navstyle_", exclude=("navstyle_title", "navstyle_desc"))
    dimension("Bottom bar styles", bars, shoot_home, "navstyle_title", reset=bars[0] if bars else None)

    seeks = option_keys(["ui/SeekBars.kt"], "seek_")
    dimension("Seek bar styles", seeks, shoot_np, "settings_seek_style", reset=seeks[0] if seeks else None)

    menus = option_keys(["ui/SongRowUi.kt"], "menu_style_")
    dimension("Song menu styles", menus, shoot_menu, "settings_menu_style", reset=menus[0] if menus else None)

    locks = option_keys(["ui/ProPlanUi.kt"], "lockart_", exclude=("lockart_title", "lockart_desc"))
    dimension("Lock screen covers", locks, shoot_lock, "lockart_title", reset=locks[0] if locks else None)

    # Button colours only show on the Pro looks: wear one (Paper) while trying them.
    def key_colours():
        section[0] = "Button colours"
        if not set_skin("skin_paper"):
            return
        for c in ("Purple", "Rose", "Blue", "Teal", "Orange", "Indigo", "Gold", "Black"):
            if more_looks() and pick(c, ["Purple", "Rose", "Blue", "Teal"], attr="desc", after="skin_card_title"):
                tab("nav_home")
                q.scroll_top(4)
                shot(f"key-{c}", f"Button colour: {c} (Paper look)")
        set_skin(default_skin_key())
    steps.append(("key colours", key_colours))

    # Now Playing pictures, picked from the Style sheet on Now Playing.
    pstyles = option_keys(["ui/PlayerStylePicker.kt", "ui/PlayerStyles.kt", "data/PlayerStyle.kt"], "pstyle_",
                          exclude=("pstyle_title", "pstyle_desc", "pstyle_free", "pstyle_try", "pstyle_pro", "pstyle_chip",
                                   "pstyle_more", "pstyle_locked", "pstyle_new"))

    def player_styles(is_night):
        tag = " (night)" if is_night else ""
        names = [S(k) for k in pstyles]
        for key in pstyles:
            section[0] = "Now Playing styles" + tag
            if not open_now_playing():
                return
            if not chip("pstyle_chip"):
                return
            if key == pstyles[0] and not is_night:
                shot("style-sheet", "Style picker")
            if pick(S(key), names):
                if not find(rx("player_close"), "desc"):
                    q.back()
                shot(f"pstyle-{key}{'-n' if is_night else ''}", S(key) + tag, live=True)
                pause()
            else:
                q.back()
        if open_now_playing() and chip("pstyle_chip"):
            pick(S(pstyles[0]), names)
            q.back()
    np_steps = [("player styles", lambda: player_styles(False)), ("night on 2", lambda: night(True)),
                ("player styles night", lambda: player_styles(True)), ("night off 2", lambda: night(False))]

    # Visualisers: every style the full-screen visualiser offers.
    vkeys = option_keys(["ui/VisualizerScreen.kt", "ui/visualizers/*.kt"], "viz_",
                        exclude=("viz_title", "viz_desc", "viz_free", "viz_pro", "viz_try", "viz_lite"))

    def visualisers():
        section[0] = "Visualisers"
        if not open_now_playing():
            return
        q.sh("cmd media_session dispatch play")
        if not chip("visualizer_title", 4):
            return
        shot("viz-open", "Visualiser", live=True)
        names = [S(k) for k in vkeys]
        for key in vkeys:
            q.sh(f"input tap {q.W // 2} {q.H // 2}")  # controls show for a few seconds on tap
            q.sleep(0.6)
            if pick(S(key), names):
                shot(f"viz-{key}", S(key), live=True)
        q.back()
        pause()
    np_steps.append(("visualisers", visualisers))

    # Backdrop (rose / from the song) and AMOLED black.
    def backdrops():
        section[0] = "Background"
        for key in ("look_bg_song", "look_bg_rose"):
            if group("sg_look") and pick(S(key)):
                shoot_home_np(key)
    steps.append(("backdrops", backdrops))
    del skin_names
    return {"np": np_steps, "colours": colour_steps}.get(part, steps)


# ---------------------------------------------------------------- setup
def demo_status_bar():
    q.sh("settings put global sysui_demo_allowed 1")
    b = "am broadcast -a com.android.systemui.demo -e command"
    q.sh(f"{b} enter")
    q.sh(f"{b} clock -e hhmm 0930")
    q.sh(f"{b} battery -e level 100 -e plugged false")
    q.sh(f"{b} network -e wifi show -e level 4 -e fully true")
    q.sh(f"{b} network -e mobile show -e datatype none -e level 4")
    q.sh(f"{b} notifications -e visible false")


def quiet_system():
    q.sh("settings put global anr_show_background 0")
    for pkg in ("com.google.android.apps.nexuslauncher", "com.android.launcher3"):
        q.sh(f"pm disable-user --user 0 {pkg}")
    q.sh("cmd statusbar collapse")
    q.sh("locksettings set-disabled true")
    q.sh("svc power stayon true")
    q.sh("input keyevent 224")
    q.sh("input keyevent 82")
    q.sh("wm dismiss-keyguard")


def main():
    global STR
    apk = sys.argv[1]
    wanted = os.environ.get("GALLERY_SHARDS", "").strip()
    if not wanted and os.path.exists(".github/gallery-shards"):
        wanted = open(".github/gallery-shards").read().strip()
    if wanted and SHARD not in wanted.replace(",", " ").split():
        log("shard not wanted this run")
        return
    q.OUT = OUT
    q.W, q.H = q.screen_size()
    log(f"shard {SHARD}, screen {q.W}x{q.H}")
    log(q.adb("install", "-r", "-g", apk, timeout=240, check=True).strip()[-200:])
    q.sh("mkdir -p /sdcard/Music/Ampli /sdcard/Movies")
    for f in sorted(os.listdir("store_media/Music")):
        q.adb("push", f"store_media/Music/{f}", f"/sdcard/Music/Ampli/{f}", timeout=120)
    for f in sorted(os.listdir("store_media/Movies")):
        q.adb("push", f"store_media/Movies/{f}", f"/sdcard/Movies/{f}", timeout=120)
    q.sh("content call --method scan_volume --uri content://media --arg external_primary", timeout=120)
    q.sleep(8)
    for p in ("READ_MEDIA_AUDIO", "READ_MEDIA_VIDEO", "POST_NOTIFICATIONS", "READ_EXTERNAL_STORAGE", "RECORD_AUDIO"):
        q.sh(f"pm grant {PKG} android.permission.{p}")
    demo_status_bar()
    quiet_system()
    anim(False)
    lang = "hi" if SHARD == "screens-hi" else "en"
    if lang != "en":
        STR.update(load_strings(f"values-{lang}"))
    q.sh(f"cmd locale set-app-locales {PKG} --locales {lang}")
    q.sh("cmd uimode night no")
    q.sh(f"am start -W -n {ACT}", timeout=90)
    q.sleep(8)
    if SHARD == "screens-day":
        section[0] = "First launch"
        shot("first-launch", "First launch")
    close_popups()
    restart()

    if SHARD == "screens-day":
        plan = all_screens()
    elif SHARD == "screens-night":
        night(True)
        plan = all_screens("(night)")
    elif SHARD == "screens-hi":
        plan = main_screens("(हिंदी)")
    elif SHARD.startswith("looks-"):
        # looks-day-1..4, looks-night-1..4: a quarter of the looks each.
        is_night = "night" in SHARD
        if is_night:
            night(True)
        plan = looks(is_night, int(SHARD.rsplit("-", 1)[1]))
    elif SHARD == "styles":
        plan = styles("main")
    elif SHARD == "styles-np":
        plan = styles("np")
    elif SHARD == "styles-colours":
        plan = styles("colours")
    else:
        raise SystemExit(f"unknown shard {SHARD}")
    only = os.environ.get("GALLERY_ONLY", "")
    for name, fn in plan:
        if only and not any(o in name for o in only.split(",")):
            continue
        step(name, fn)
    log("done")


if __name__ == "__main__":
    main()
