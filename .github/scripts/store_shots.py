#!/usr/bin/env python3
"""
Play Store screenshots from the real app on a CI emulator.

Installs the QA APK, loads the demo library from store_media.py, and captures each feature
screen in every language given (default: en hi). The app's own strings.xml files are used to
find buttons, so the same steps work in Hindi. Nothing here fails the job: a missing screen is
only logged, so one moved button never costs the whole set.

Usage: store_shots.py <apk> [lang ...]    Writes store/<lang>/NN-name.png and store/log.txt.
"""
import glob
import os
import re
import sys
import time
import xml.etree.ElementTree as ET

sys.path.insert(0, os.path.dirname(__file__))
import qa_driver as q  # noqa: E402  (helpers only; its main() runs only as a script)

PKG, ACT = q.PKG, q.ACT
OUT = "store"
os.makedirs(OUT, exist_ok=True)
LOG = open(f"{OUT}/log.txt", "a")
RES = "app/src/main/res"


def log(msg):
    print(msg, flush=True)
    LOG.write(msg + "\n")
    LOG.flush()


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
    for ph in ("%1$s", "%1$d", "%2$s", "%2$d"):
        t = t.replace(re.escape(ph), ".*")
    return f"^{t}$" if whole else t


lang = ["en"]
shot_no = [0]


def shot(name):
    shot_no[0] += 1
    path = f"{OUT}/{lang[0]}/{shot_no[0]:02d}-{name}.png"
    os.makedirs(os.path.dirname(path), exist_ok=True)
    q.sleep(0.8)
    dismiss_anr()
    with open(path, "wb") as f:
        f.write(q.subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=30).stdout)
    log(f"[{lang[0]}] shot {path}")
    return path


def dismiss_anr():
    """A slow CI emulator sometimes shows "<app> isn't responding" over everything."""
    for _ in range(3):
        nodes = q.dump()
        if q.find(nodes, r"^Viewing full screen$"):
            g = q.find(nodes, r"^Got it$")
            if g:
                q.tap_node(g)
                q.sleep(1)
                continue
        if not q.find(nodes, r"isn.t responding"):
            return
        n = q.find(nodes, r"^Close app$") or q.find(nodes, r"^Wait$")
        if not n:
            return
        q.tap_node(n)
        log(f"[{lang[0]}] dismissed a system 'not responding' dialog")
        q.sleep(1.5)


def find(pattern, attr="any"):
    return q.find(q.dump(), pattern, attr)


def tap(pattern, wait=2.0, scroll=False, attr="any"):
    n = q.find_scrolling(pattern, 10, attr) if scroll else find(pattern, attr)
    if n:
        q.tap_node(n)
        q.sleep(wait)
    else:
        log(f"[{lang[0]}] not found: {pattern}")
    return n


def home_app():
    q.ensure_app()


def restart():
    q.sh(f"am force-stop {PKG}")
    q.sleep(1)
    q.sh(f"am start -W -n {ACT}", timeout=60)
    q.sleep(6)
    close_popups()


def close_popups():
    words = ["Not now", "Maybe later", "Later", "Skip", "No thanks", "Got it", "OK"]
    words += [S(k) for k in ("common_not_now", "common_later", "common_skip", "common_got_it", "party_ok") if k in STR]
    pattern = "^(" + "|".join(re.escape(w) for w in words) + ")$"
    for _ in range(3):
        n = q.find(q.dump(), pattern)
        if not n:
            return
        q.tap_node(n)
        q.sleep(1.2)


def tab(key):
    """Bottom tab by its label (content description)."""
    for _ in range(3):
        dismiss_anr()
        nodes = q.dump()
        n = q.find(nodes, rx(key, True), "desc") or q.find(nodes, rx(key, True))
        if n and n.cy > q.H * 0.75:
            q.tap_node(n)
            q.sleep(2.2)
            return True
        q.back()
        home_app()
    log(f"[{lang[0]}] tab not found {key}")
    return False


def at_settings_hub():
    return bool(find(re.escape(S("settings_search_hint"))))


def group(key):
    q.sh("cmd statusbar collapse")
    tab("nav_settings")
    for _ in range(3):
        if at_settings_hub():
            break
        q.back()
        tab("nav_settings")
    # Only swipe up from the middle: a swipe that starts near the top opens the notification shade.
    for pattern in ("^" + rx(key) + r"(,|\n|$)", rx(key)):
        n = q.find_scrolling(pattern, 10)
        if n:
            q.tap_node(n)
            q.sleep(1.8)
            return True
        for _ in range(4):
            q.sh(f"input swipe {q.W // 2} {int(q.H * 0.45)} {q.W // 2} {int(q.H * 0.85)} 200")
    q.sh("cmd statusbar collapse")
    log_screen(f"group not found {key}")
    return False


def scroll_to(key_or_rx, raw=False, attr="any"):
    n = q.find_scrolling(key_or_rx if raw else rx(key_or_rx), 14, attr)
    if n and n.cy > q.H * 0.55:
        # Bring it up to the upper half so the card below it shows too.
        q.sh(f"input swipe {q.W // 2} {n.cy} {q.W // 2} {int(q.H * 0.22)} 500")
        q.sleep(1.2)
        n = find(key_or_rx if raw else rx(key_or_rx), attr)
    return n


def open_now_playing():
    nodes = q.dump()
    if q.find(nodes, rx("player_close"), "desc"):
        return True
    tab("nav_audio")
    song = q.find_scrolling(r"^Neon Monsoon$", 6)
    if song:
        q.tap_node(song)
        q.sleep(4)
    nodes = q.dump()
    if q.find(nodes, rx("player_close"), "desc"):
        return True
    hits = [n for n in nodes if n.text in ("Neon Monsoon", "Chai at Dawn") and n.cy > q.H * 0.6]
    if hits:
        q.tap_node(max(hits, key=lambda n: n.cy))
        q.sleep(3)
    return bool(find(rx("player_close"), "desc"))


def chip(key, wait=3.0, alt=()):
    """Now Playing tools: five pinned in the Tool Dock, the rest in the More sheet."""
    keys = (key,) + tuple(alt)
    def look():
        nodes = q.dump()
        for k in keys:
            n = q.find(nodes, "^" + rx(k) + "$") or q.find(nodes, rx(k))
            if n:
                return n
        return None
    n = look()
    if not n:
        more = q.find(q.dump(), "^" + rx("np_more") + "$")
        if more:
            q.tap_node(more)
            q.sleep(1.5)
            n = look()
    if n:
        q.tap_node(n)
        q.sleep(wait)
        return n
    log(f"[{lang[0]}] tool not found {key}")
    log_screen("tool missing")
    q.back()
    return None


def dismiss_import_card():
    for _ in range(2):
        nodes = q.dump()
        head = q.find(nodes, rx("import_home_title"))
        if not head:
            return
        closes = [n for n in nodes if n.desc and abs(n.cy - head.cy) < 120 and n.cx > q.W * 0.7]
        if not closes:
            return
        q.tap_node(closes[0])
        q.sleep(1.5)


def log_screen(tag):
    log(f"[{lang[0]}] {tag}: " + " | ".join(n.label() for n in q.dump() if n.label())[:900])


def play(title):
    tab("nav_audio")
    q.scroll_top(4)
    n = q.find_scrolling("^" + re.escape(title) + "$", 8)
    if n:
        q.tap_node(n)
        q.sleep(4)
    return n


def step(name, fn):
    q.sh("cmd statusbar collapse")
    dismiss_anr()
    try:
        fn()
    except Exception as e:  # keep going: one broken screen must not cost the rest
        log(f"[{lang[0]}] step {name} failed: {e!r}")
    try:
        if not q.sh(f"pidof {PKG}").strip():
            log(f"[{lang[0]}] app died after {name}; restarting")
            restart()
    except Exception:
        pass


# --------------------------------------------------------------------------------------------
def quiet_system():
    """The stock launcher keeps freezing on the CI emulator; we never need it, so turn it off."""
    q.sh("settings put global anr_show_background 0")
    # Full-screen screens (visualiser) show a one-time "Viewing full screen / Got it" banner.
    q.sh("settings put secure immersive_mode_confirmations confirmed")
    for pkg in ("com.google.android.apps.nexuslauncher", "com.android.launcher3"):
        q.sh(f"pm disable-user --user 0 {pkg}")
    q.sh("cmd statusbar collapse")


def demo_status_bar():
    q.sh("settings put global sysui_demo_allowed 1")
    b = "am broadcast -a com.android.systemui.demo -e command"
    q.sh(f"{b} enter")
    q.sh(f"{b} clock -e hhmm 0930")
    q.sh(f"{b} battery -e level 100 -e plugged false")
    q.sh(f"{b} network -e wifi show -e level 4 -e fully true")
    q.sh(f"{b} network -e mobile show -e datatype none -e level 4")
    q.sh(f"{b} notifications -e visible false")


def run_language(code):
    global STR
    lang[0] = code
    shot_no[0] = 0
    STR = dict(EN)
    if code != "en":
        STR.update(load_strings(f"values-{code}"))
    q.sh(f"cmd locale set-app-locales {PKG} --locales {code}")
    q.sh("cmd uimode night no")
    restart()

    def s_home():
        tab("nav_home")
        q.scroll_top(4)
        dismiss_import_card()
        q.scroll_top(2)
        shot("home")

    def s_library():
        tab("nav_audio")
        q.scroll_top(4)
        shot("library-songs")
        if tap("^" + rx("tab_albums") + "$", 2):
            shot("library-albums")
            q.back() if find(rx("player_close"), "desc") else None
            tap("^" + rx("library_tab_songs") + "$|^Songs$", 1.5)

    def s_playlists():
        tab("nav_playlist")
        q.scroll_top(4)
        shot("playlists")
        n = scroll_to("library_lossless")
        if n:
            shot("playlists-lossless-row")
            q.tap_node(n)
            q.sleep(2.5)
            shot("lossless-list")
            q.back()

    def s_now_playing():
        play("Neon Monsoon")
        if open_now_playing():
            q.sleep(3)
            shot("now-playing")
            q.sh("input keyevent 85")  # pause so the time stays put for later screens
            q.sh("input keyevent 85")

    def s_player_style():
        if open_now_playing() and chip("np_style_current", alt=("pstyle_chip",)):
            shot("player-styles")
            q.back()

    def s_lyrics():
        play("Neon Monsoon")
        if open_now_playing() and chip("lyrics_title"):
            shot("lyrics")
            q.back()

    def s_sound_sheet():
        if open_now_playing() and chip("np_eq", 2.5, alt=("settings_equalizer",)):
            shot("sound-sheet")
            q.swipe_up(0.4)
            q.sleep(1)
            shot("sound-sheet-2")
            q.back()

    def s_visualizer():
        if open_now_playing():
            q.sh("input keyevent 126")  # play
            if chip("visualizer_title", 4):
                q.sleep(3)
                shot("visualizer")
                w, h = q.W, q.H
                for i in range(3):  # swipe to more visualizers
                    q.sh(f"input swipe {int(w*0.85)} {h//2} {int(w*0.15)} {h//2} 250")
                    q.sleep(3)
                    shot(f"visualizer-{i+2}")
                q.back()

    def s_status():
        if open_now_playing() and chip("status_chip", 4):
            shot("status-maker")
            q.back()

    def s_party():
        play("Neon Monsoon")
        if open_now_playing():
            q.sh("cmd media_session dispatch play")
            q.sleep(1)
            if tap(rx("party_title", True), 2.5, attr="desc"):
                shot("party-start")
                starts = [n for n in q.dump() if re.search(rx("party_start", True), n.label())]
                if starts:
                    q.tap_node(max(starts, key=lambda n: n.cy))
                    q.sleep(8)
                    log_screen("party after start")
                    shot("party-live")
                    q.back()
                q.back()

    def s_queue():
        if open_now_playing() and tap(rx("player_queue", True), 2, attr="desc"):
            shot("queue")
            tap(rx("player_queue", True), 1.5, attr="desc")

    def s_dj():
        tab("nav_home")
        q.scroll_top(4)
        n = scroll_to("dj_card_title")
        if n:
            shot("home-dj-card")
            q.tap_node(n)
            q.sleep(4)
            shot("dj-empty")
            # Each deck has a LOAD button; the picker lists songs with A / B buttons per row.
            for deck, title in (("A", "Velvet Skyline"), ("B", "Coastal Drive")):
                nodes = q.dump()
                loads = sorted([x for x in nodes if re.search(rx("dj_load", True), x.label())], key=lambda x: x.cx)
                if loads:
                    q.tap_node(loads[0])
                    q.sleep(2.5)
                row = q.find_scrolling("^" + re.escape(title) + "$", 8)
                if row:
                    to = S("dj_load_to").replace("%1$s", deck)
                    btns = [x for x in q.dump() if (x.label() == deck or x.label() == to) and abs(x.cy - row.cy) < 70]
                    if btns:
                        q.tap_node(btns[0])
                        q.sleep(3)
                log_screen(f"dj after deck {deck}")
                if find(re.escape(S("dj_title")) + "|DJ"):
                    pass
            q.sleep(2)
            shot("dj-loaded")
            q.back()
            q.back()
            home_app()

    def s_import():
        if group("sg_backup"):
            if tap(rx("import_settings_button", True), 3, scroll=True):
                shot("import")
                if tap(rx("import_src_paste", True), 2.5, scroll=True):
                    lines = ["Neon Monsoon - Neon Harbor", "Glass River - The Night Quartet", "Coastal Drive - Kabir Nights",
                             "Saffron Sky - Mira Sol", "Rooftop Rain - Mira Sol", "Velvet Skyline - Lumen Coast",
                             "Morning Ferry - Kabir Nights", "Late Night Static - Lumen Coast", "Silver Kite - Velvet Echo"]
                    hint = find(re.escape(S("import_paste_hint")[:20]))
                    if hint:
                        q.tap_node(hint)
                        q.sleep(1)
                    for i, line in enumerate(lines):
                        q.sh("input text " + line.replace(" ", "%s"))
                        if i < len(lines) - 1:
                            q.sh("input keyevent 66")
                    q.sleep(1)
                    shot("import-paste")
                    q.sh("input keyevent 111")  # hide keyboard
                    q.sleep(1)
                    if tap(rx("import_read_list", True), 5, scroll=True):
                        for k in range(4):
                            log_screen(f"import step {k}")
                            shot(f"import-step{k}")
                            btn = q.find(q.dump(), r"Bring \d+|Next|Continue|Done|Save|" + re.escape(S("import_yes")))
                            if not btn:
                                break
                            q.tap_node(btn)
                            q.sleep(3)
                for _ in range(4):
                    q.back()

    def s_transfer():
        if group("sg_backup"):
            n = q.find_scrolling(r"Wi-?Fi|वाई-?फ़ाई|वाईफाई", 8)
            if n:
                q.tap_node(n)
                q.sleep(3)
                shot("wifi-transfer")
                q.back()

    def s_sound_settings():
        if group("sg_sound"):
            shot("settings-sound")
            if scroll_to("prosound_title"):
                shot("settings-prosound")
            if scroll_to("space_title"):
                shot("settings-space")
            if scroll_to("hires_title"):
                shot("settings-hires")

    def s_playback_settings():
        if group("sg_playback"):
            shot("settings-playback")
            if scroll_to("sleep_sounds_title"):
                shot("settings-sleep-sounds")
            if scroll_to("alarm_title"):
                shot("settings-alarm")

    def s_library_settings():
        if group("sg_library"):
            shot("settings-library")
            if scroll_to("vault_title"):
                shot("settings-vault")
            if scroll_to("net_title"):
                shot("settings-network")

    def s_look():
        if group("sg_look"):
            shot("settings-look")
            n = q.find_scrolling(rx("settings_language"), 10)
            if n:
                scroll_to("settings_language")
                shot("settings-language")
                q.tap_node(find(rx("settings_language")) or n)
                q.sleep(2.5)
                shot("language-picker")
                q.back()
            more = q.find_scrolling(r"^More looks|" + rx("more_looks_title") if "more_looks_title" in STR else r"^More looks", 10)
            if more:
                q.tap_node(more)
                q.sleep(2)
                shot("settings-more-looks")
                q.swipe_up(0.5)
                q.sleep(1)
                shot("settings-more-looks-2")

    def s_car():
        q.sh(f"am start -W -a com.vikash.ampli.action.CAR_MODE -p {PKG}", timeout=60)
        q.sleep(6)
        shot("car-mode")
        q.back()
        home_app()

    def s_video():
        if tab("nav_video"):
            shot("videos")

    def s_stories():
        tab("nav_home")
        n = scroll_to("home_stories_title")
        if n:
            shot("home-stories")

    def s_stats():
        tab("nav_playlist")
        n = scroll_to("library_stats_subtitle")
        if n:
            q.tap_node(n)
            q.sleep(3)
            shot("stats")
            q.back()

    def s_pro():
        tab("nav_settings")
        q.scroll_top(6)
        shot("settings-home")
        n = q.find(q.dump(), rx("pro_name", True)) or q.find(q.dump(), r"Ampli Pro")
        if n:
            q.tap_node(n)
            q.sleep(3)
            shot("pro")
            q.back()

    def s_night():
        q.sh("cmd uimode night yes")
        q.sleep(3)
        restart()
        q.sleep(4)
        tab("nav_home")
        dismiss_import_card()
        q.sleep(3)
        shot("night-home")
        play("Glass River")
        if open_now_playing():
            q.sleep(2)
            shot("night-now-playing")
            q.back()
        tab("nav_audio")
        shot("night-library")
        q.sh("cmd uimode night no")
        q.sleep(2)
        restart()

    def s_mood():
        q.sh("cmd uimode night no")
        q.sleep(2)
        restart()
        q.sleep(3)
        if group("sg_look") and tap("^" + rx("look_more") + "$", 2.0, scroll=True):
            lab = q.find_scrolling("^" + rx("skin_siren") + "$", 10)
            if lab:
                # The label sits under the swatch; the swatch is what takes the tap.
                q.sh(f"input tap {lab.cx} {lab.cy - 220}")
                q.sleep(3)
                shot("look-siren-settings")
                tab("nav_home")
                dismiss_import_card()
                q.sleep(3)
                shot("look-siren-home")
                play("Glass River")
                if open_now_playing():
                    q.sleep(3)
                    shot("look-siren-now-playing")
                    q.back()
                tab("nav_audio")
                q.sleep(2)
                shot("look-siren-library")

    def record(name, secs, actions):
        """Short screen recording (mp4, 1080x2400) while actions() runs."""
        dev = f"/sdcard/{name}.mp4"
        q.sh(f"rm -f {dev}")
        rec = q.subprocess.Popen(["adb", "shell", "screenrecord", "--bit-rate", "12000000", "--time-limit", str(secs), dev])
        q.sleep(1)
        try:
            actions()
        finally:
            try:
                rec.wait(timeout=secs + 20)
            except Exception:
                rec.kill()
        q.sleep(2)
        out = f"{OUT}/clips/{lang[0]}-{name}.mp4"
        os.makedirs(os.path.dirname(out), exist_ok=True)
        q.subprocess.run(["adb", "pull", dev, out], capture_output=True, timeout=60)
        log(f"[{lang[0]}] clip {out}")

    def s_np_styles():
        play("Neon Monsoon")
        for key in ("pstyle_record", "pstyle_hifi", "pstyle_prism", "pstyle_chrome", "pstyle_aura", "pstyle_tape"):
            if not open_now_playing():
                return
            if chip("np_style_current", 2.0, alt=("pstyle_chip",)):
                n = q.find_scrolling("^" + rx(key) + "$", 6)
                if n:
                    q.tap_node(n)
                    q.sleep(2)
                    for _ in range(2):  # close the sheet if it stays open
                        if find("^" + rx(key) + "$") and find(rx("np_style_current")) is None:
                            q.back(); q.sleep(1)
                    q.sleep(2)
                    shot("np-style-" + key.split("_")[1])
                else:
                    log(f"[{lang[0]}] style not found {key}")
                    q.back()
            q.back()

    def pick_viz(key):
        w, h = q.W, q.H
        q.sh(f"input tap {w // 2} {h // 2}")
        q.sleep(0.8)
        for i in range(10):
            n = find("^" + rx(key) + "$")
            if n:
                q.tap_node(n)
                return True
            nodes = q.dump()
            row = [x for x in nodes if x.cy > h * 0.7 and x.text]
            y = row[0].cy if row else int(h * 0.88)
            q.sh(f"input swipe {int(w*0.85)} {y} {int(w*0.15)} {y} 300" if i < 6 else f"input swipe {int(w*0.15)} {y} {int(w*0.85)} {y} 300")
            q.sleep(0.8)
        log(f"[{lang[0]}] viz not found {key}")
        return False

    def s_viz_set():
        play("Sundown Express")
        if open_now_playing() and chip("visualizer_title", 3):
            for key in ("viz_neon_sun", "viz_star_warp", "viz_galaxy", "viz_mandala", "viz_planet_orbit", "viz_lava_lamp"):
                if pick_viz(key):
                    q.sleep(5)  # controls hide after ~3 s
                    shot("viz-" + key[4:].replace("_", "-"))
            if lang[0] == "en" and pick_viz("viz_star_warp"):
                q.sleep(4)
                record("visualizer-star-warp", 12, lambda: q.sleep(12))
                if pick_viz("viz_galaxy"):
                    q.sleep(4)
                    record("visualizer-galaxy", 10, lambda: q.sleep(10))
            q.back()

    def s_dj_clip():
        q.sh("cmd media_session dispatch pause")
        tab("nav_home")
        q.scroll_top(4)
        n = scroll_to("dj_card_title")
        if not n:
            return
        q.tap_node(n)
        q.sleep(4)
        for deck, title in (("A", "Velvet Skyline"), ("B", "Coastal Drive")):
            loads = sorted([x for x in q.dump() if re.search(rx("dj_load", True), x.label())], key=lambda x: x.cx)
            if loads:
                q.tap_node(loads[0])
                q.sleep(2.5)
            row = q.find_scrolling("^" + re.escape(title) + "$", 8)
            if row:
                to = S("dj_load_to").replace("%1$s", deck)
                btns = [x for x in q.dump() if (x.label() == deck or x.label() == to) and abs(x.cy - row.cy) < 70]
                if btns:
                    q.tap_node(btns[0])
                    q.sleep(3)
        q.sleep(2)

        def act():
            cues = sorted([x for x in q.dump() if x.label() == S("dj_cue")], key=lambda x: x.cx)
            for c in cues[:2]:
                q.sh(f"input tap {c.cx + 243} {c.cy}")
                q.sleep(0.6)
            q.sleep(2)
            sync = [x for x in q.dump() if x.label() == S("dj_sync")]
            if sync:
                q.tap_node(sync[-1])
            q.sleep(2)
            mix = [x for x in q.dump() if "MIX" in x.label().upper() and ("→" in x.label() or "⟶" in x.label())]
            if mix:
                q.tap_node(mix[0])
            q.sleep(10)
        if lang[0] == "en":
            record("dj-mix", 18, act)
        else:
            act()
        shot("dj-playing")
        rec = [x for x in q.dump() if x.label() == S("dj_rec")]
        if rec:
            q.tap_node(rec[0])
            q.sleep(3)
            shot("dj-recording")
            q.tap_node(rec[0])
            q.sleep(2)
        q.sh("cmd media_session dispatch pause")
        q.back()
        q.back()
        home_app()

    steps = [
        ("home", s_home), ("library", s_library), ("now playing", s_now_playing), ("styles", s_player_style),
        ("lyrics", s_lyrics), ("sound sheet", s_sound_sheet), ("visualizer", s_visualizer), ("status", s_status),
("party", s_party), ("playlists", s_playlists), ("dj", s_dj), ("import", s_import),
        ("transfer", s_transfer), ("sound settings", s_sound_settings), ("playback settings", s_playback_settings),
        ("library settings", s_library_settings), ("look", s_look), ("car", s_car), ("video", s_video),
        ("pro", s_pro), ("np styles", s_np_styles), ("viz set", s_viz_set), ("dj clip", s_dj_clip),
        ("night", s_night), ("mood", s_mood),
    ]
    only = os.environ.get("STORE_ONLY", "")
    if not only and os.path.exists(".github/store-only"):
        only = open(".github/store-only").read().strip()
    for name, fn in steps:
        if only and name not in only.split(","):
            continue
        log(f"[{code}] == {name}")
        step(name, fn)
        home_app()


def main():
    apk = sys.argv[1]
    langs = sys.argv[2:] or ["en", "hi"]
    q.OUT = OUT
    q.W, q.H = q.screen_size()
    log(f"screen {q.W}x{q.H}")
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
    q.sh(f"am start -W -n {ACT}", timeout=90)
    q.sleep(8)
    shot("first-launch")
    close_popups()
    for code in langs:
        run_language(code)
    log("done")


if __name__ == "__main__":
    main()
