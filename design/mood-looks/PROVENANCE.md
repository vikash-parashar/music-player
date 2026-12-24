# Collision Mode globes

`app/src/main/res/drawable-nodpi/mood_earth_gold.webp` and `mood_earth_green.webp` are 36-frame
strips (160 px per frame) of a rotating Earth, rendered by `render_earth.py`.

Source textures: NASA Visible Earth "Blue Marble" (day) and "Black Marble" (night lights), as
packaged in the three-globe example images (github.com/vasturiano/three-globe, example/img).
NASA imagery is not protected by copyright in the United States; NASA's media guidelines ask that
it is not used to imply NASA endorsement. Credit: NASA.

Run: `python3 render_earth.py <folder with earth-blue-marble.jpg and earth-night.jpg> <out folder>`

`mood_earth_gold_piece.webp` / `mood_earth_green_piece.webp`: one front-lit Earth each (160 px), cut into the
50 pieces per planet that Collision Mode shatters and re-assembles. Rendered by `render_pieces.py <src> <out> 160`.

`mood_smoke_gold.webp` / `mood_smoke_green.webp`: procedural smoke (fractal noise, no outside images), made by `render_smoke.py <out> 480 280`.
