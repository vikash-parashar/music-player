import re, os
"""Compose Play Store slides (1080x1920) from raw emulator screens.
Usage: python3 compose.py <raw_dir_root> <out_dir> <lang>   (raw_dir_root/<lang>/NN-name.png)
"""
import base64
import glob
import json
import os
import sys

from playwright.sync_api import sync_playwright

root, out, lang = sys.argv[1], sys.argv[2], sys.argv[3]
spec = json.load(open(os.path.join(os.path.dirname(__file__), "slides.json")))
os.makedirs(out, exist_ok=True)
HERE = os.path.dirname(os.path.abspath(__file__))


def raw(name):
    hits = sorted(h for h in glob.glob(f"{root}/{lang}/*.png") if re.fullmatch(r"\d+-"+re.escape(name)+r"\.png", os.path.basename(h)))
    if not hits:
        raise SystemExit(f"missing {lang}/{name}")
    return "data:image/png;base64," + base64.b64encode(open(hits[-1], "rb").read()).decode()


CSS = open(f"{HERE}/fonts.css").read()
PAGE = """<!doctype html><html><head><meta charset=utf-8><style>%(css)s
*{margin:0;box-sizing:border-box}
body{width:1080px;height:1920px;overflow:hidden;font-family:Poppins,sans-serif;
 background:%(bg)s;color:#fff;position:relative}
.glow{position:absolute;width:900px;height:900px;border-radius:50%%;filter:blur(140px);opacity:.55}
.head{position:absolute;top:110px;left:80px;right:80px;text-align:center}
h1{font-size:%(hs)spx;line-height:1.15;font-weight:800;letter-spacing:-.5px}
h1 em{font-style:normal;color:#FB7185}
p{margin-top:22px;font-size:40px;line-height:1.35;font-weight:500;color:rgba(255,255,255,.78)}
.pro{display:inline-block;margin-left:14px;padding:4px 18px;border-radius:30px;font-size:34px;font-weight:700;
 background:linear-gradient(90deg,#F43F5E,#F59E0B);vertical-align:middle;position:relative;top:-6px}
.shot{position:absolute;border-radius:34px;overflow:hidden;box-shadow:0 40px 90px rgba(0,0,0,.55),0 0 0 3px rgba(255,255,255,.10)}
.shot img{display:block;width:100%%}
</style></head><body>
<div class=glow style="background:#F43F5E;left:-300px;top:-250px"></div>
<div class=glow style="background:#7C3AED;right:-380px;bottom:-200px;opacity:.45"></div>
<div class=head><h1>%(title)s%(pro)s</h1><p>%(sub)s</p></div>
%(shots)s
</body></html>"""


def shots_html(names):
    if len(names) == 1:
        return f'<div class=shot style="left:150px;top:470px;width:780px"><img src="{raw(names[0])}"></div>'
    if len(names) == 2:
        return (f'<div class=shot style="left:40px;top:480px;width:510px"><img src="{raw(names[0])}"></div>'
                f'<div class=shot style="left:530px;top:600px;width:510px"><img src="{raw(names[1])}"></div>')
    a, b, c = names[:3]
    return (f'<div class=shot style="left:20px;top:640px;width:420px;opacity:.96"><img src="{raw(b)}"></div>'
            f'<div class=shot style="left:640px;top:640px;width:420px;opacity:.96"><img src="{raw(c)}"></div>'
            f'<div class=shot style="left:250px;top:470px;width:580px;z-index:2"><img src="{raw(a)}"></div>')


with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/opt/pw-browsers/chromium", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 1080, "height": 1920}, device_scale_factor=1)
    for i, s in enumerate(spec, 1):
        t = s[lang]
        s["shots"] = s.get("shots_" + lang, s["shots"])
        if not all(glob.glob(f"{root}/{lang}/*-{n}.png") for n in s["shots"]):
            print("skip (missing screens)", s["id"])
            continue
        html = PAGE % dict(
            css=CSS, bg=s.get("bg", "#16121B"), hs=s.get("hs", 76),
            title=t["title"], sub=t["sub"],
            pro=f'<span class=pro>PRO</span>' if s.get("pro") else "",
            shots=shots_html(s["shots"]))
        open(f"{HERE}/_tmp.html", "w").write(html)
        pg.goto(f"file://{HERE}/_tmp.html")
        pg.wait_for_timeout(400)
        pg.screenshot(path=f"{out}/{i:02d}-{s['id']}.png")
        print("slide", i, s["id"])
    b.close()
