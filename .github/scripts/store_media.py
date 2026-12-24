#!/usr/bin/env python3
"""
Demo library for Play Store screenshots: original songs, cover art, lyrics and one video,
all made here from scratch (no third-party music, names or artwork).

Writes store_media/Music/*.mp3|*.flac (+ .lrc) and store_media/Movies/*.mp4.
Needs ffmpeg and Pillow.
"""
import os
import random
import subprocess

from PIL import Image, ImageDraw, ImageFilter

OUT = "store_media"
os.makedirs(f"{OUT}/Music", exist_ok=True)
os.makedirs(f"{OUT}/Movies", exist_ok=True)
os.makedirs(f"{OUT}/art", exist_ok=True)

# title, artist, album, seconds, format, palette (two colours), tempo
SONGS = [
    ("Neon Monsoon", "Neon Harbor", "Night Signals", 214, "mp3", ("#F43F5E", "#2B0A3D"), 2.0),
    ("Chai at Dawn", "Mira Sol", "Morning Pages", 187, "mp3", ("#F59E0B", "#7C2D12"), 1.6),
    ("Velvet Skyline", "Lumen Coast", "Velvet Skyline", 242, "flac16", ("#A855F7", "#0F172A"), 1.8),
    ("Paper Lanterns", "Kabir Nights", "Old Town", 199, "mp3", ("#FB923C", "#1E1B4B"), 1.4),
    ("Sundown Express", "Velvet Echo", "Long Way Home", 228, "mp3", ("#EF4444", "#422006"), 2.2),
    ("Moonlit Rickshaw", "Neon Harbor", "Night Signals", 176, "mp3", ("#38BDF8", "#0B1026"), 2.1),
    ("Saffron Sky", "Mira Sol", "Morning Pages", 205, "flac24", ("#FACC15", "#9A3412"), 1.5),
    ("Glass River", "The Night Quartet", "Blue Rooms", 263, "flac24", ("#22D3EE", "#083344"), 1.2),
    ("Tape Hiss Love", "Velvet Echo", "Long Way Home", 191, "mp3", ("#F472B6", "#3B0764"), 1.9),
    ("Late Night Static", "Lumen Coast", "Velvet Skyline", 233, "mp3", ("#818CF8", "#111827"), 2.0),
    ("Coastal Drive", "Kabir Nights", "Old Town", 218, "mp3", ("#34D399", "#064E3B"), 2.3),
    ("Amber Streetlights", "The Night Quartet", "Blue Rooms", 247, "flac16", ("#FDBA74", "#431407"), 1.3),
    ("Quiet Orbit", "Lumen Coast", "Velvet Skyline", 202, "mp3", ("#C4B5FD", "#1E1B4B"), 1.1),
    ("Rooftop Rain", "Mira Sol", "Morning Pages", 224, "mp3", ("#60A5FA", "#172554"), 1.7),
]

# Original lines written for the demo (shown in the synced-lyrics screenshot).
LYRICS = {
    "Neon Monsoon": [
        "Rain on the window, city in blue",
        "Every street light is singing to you",
        "Hold on to the night, don't let it go",
        "Neon monsoon, dancing slow",
        "Headphones on and the world fades out",
        "This is what the music is about",
        "Neon monsoon, take me home",
        "Under the lights I'm never alone",
    ],
}


def hex2rgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def cover(path, c1, c2, seed):
    """Abstract cover: soft gradient, glow circles and rings. No text, no logos."""
    rnd = random.Random(seed)
    n = 600
    a, b = hex2rgb(c1), hex2rgb(c2)
    img = Image.new("RGB", (n, n))
    px = img.load()
    for y in range(n):
        for x in range(n):
            t = min(1.0, (x * 0.4 + y * 0.9) / (n * 1.3))
            px[x, y] = tuple(int(b[i] + (a[i] - b[i]) * t * 0.55) for i in range(3))
    glow = Image.new("RGB", (n // 4, n // 4), (0, 0, 0))
    d = ImageDraw.Draw(glow)
    for _ in range(3):
        r = rnd.randint(18, 40)
        cx, cy = rnd.randint(20, n // 4 - 20), rnd.randint(20, n // 4 - 20)
        d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=a)
    glow = glow.filter(ImageFilter.GaussianBlur(10)).resize((n, n))
    img = Image.blend(img, glow, 0.45)
    d = ImageDraw.Draw(img)
    cx, cy = rnd.randint(200, 400), rnd.randint(200, 400)
    for k in range(rnd.randint(3, 6)):
        r = 60 + k * 38
        d.ellipse((cx - r, cy - r, cx + r, cy + r), outline=tuple(min(255, v + 40) for v in a), width=3)
    for _ in range(rnd.randint(4, 9)):
        y = rnd.randint(0, n)
        d.line((0, y, n, y + rnd.randint(-80, 80)), fill=tuple(v // 2 + 60 for v in a), width=1)
    img.save(path, quality=92)


def ff(*args):
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", *args], check=True)


for i, (title, artist, album, secs, fmt, (c1, c2), tempo) in enumerate(SONGS, 1):
    art = f"{OUT}/art/{i:02d}.jpg"
    cover(art, c1, c2, i)
    root = 55 * (1 + (i % 5) / 4)
    beat = 1.0 / tempo
    # Kick + bass + a slow pad, with a long swell so waveforms and meters look like real music.
    expr = (
        f"0.55*sin(2*PI*{root:.1f}*t)*exp(-9*mod(t,{beat:.3f}))"
        f"+0.18*sin(2*PI*{root * 4:.1f}*t)*(0.5+0.5*sin(2*PI*t/{8 * beat:.3f}))"
        f"+0.12*sin(2*PI*{root * 6:.1f}*t)*(0.6+0.4*sin(2*PI*t/23))"
        f"+0.08*(random(0)-0.5)*exp(-30*mod(t+{beat / 2:.3f},{beat:.3f}))"
    )
    expr = expr.replace(",", "\\,")  # commas split filters in a filtergraph
    rate = 96000 if fmt == "flac24" else 44100
    src = ["-f", "lavfi", "-i", f"aevalsrc={expr}|{expr}:s={rate}:d={secs}", "-i", art,
           "-map", "0:a", "-map", "1:v", "-disposition:v", "attached_pic",
           "-metadata", f"title={title}", "-metadata", f"artist={artist}", "-metadata", f"album={album}",
           "-metadata", f"track={i}", "-metadata", "genre=Pop", "-metadata", "date=2026",
           "-metadata:s:v", "title=Album cover", "-metadata:s:v", "comment=Cover (front)"]
    name = f"{OUT}/Music/{i:02d} {title}"
    if fmt == "mp3":
        ff(*src, "-c:a", "libmp3lame", "-b:a", "192k", "-c:v", "mjpeg", "-id3v2_version", "3", f"{name}.mp3")
    else:
        bits = ["-sample_fmt", "s32", "-bits_per_raw_sample", "24"] if fmt == "flac24" else ["-sample_fmt", "s16"]
        ff(*src, "-c:a", "flac", *bits, "-c:v", "mjpeg", f"{name}.flac")
    if title in LYRICS:
        lines = LYRICS[title]
        with open(f"{name}.lrc", "w") as f:
            f.write(f"[ti:{title}]\n[ar:{artist}]\n")
            for k, line in enumerate(lines):
                s = 8 + k * 6
                f.write(f"[{s // 60:02d}:{s % 60:02d}.00]{line}\n")
    print("made", name)

# One short holiday-style clip for the Video tab (moving gradient, no people, no logos).
ff("-f", "lavfi", "-i", "gradients=s=1280x720:c0=0xF43F5E:c1=0xF59E0B:c2=0x7C3AED:x0=0:y0=0:x1=1280:y1=720:speed=0.02:d=40:r=25",
   "-f", "lavfi", "-i", "sine=frequency=220:duration=40", "-shortest", "-c:v", "libx264", "-pix_fmt", "yuv420p",
   "-c:a", "aac", "-metadata", "title=Beach evening", f"{OUT}/Movies/Beach evening.mp4")
ff("-f", "lavfi", "-i", "gradients=s=1280x720:c0=0x0EA5E9:c1=0x22C55E:x0=0:y0=720:x1=1280:y1=0:speed=0.03:d=25:r=25",
   "-f", "lavfi", "-i", "sine=frequency=330:duration=25", "-shortest", "-c:v", "libx264", "-pix_fmt", "yuv420p",
   "-c:a", "aac", "-metadata", "title=Hill road trip", f"{OUT}/Movies/Hill road trip.mp4")
print("done")
