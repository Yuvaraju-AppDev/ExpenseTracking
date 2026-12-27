"""Render the adaptive launcher icon (108-unit canvas) to a 512x512 Play Store PNG.
Shapes mirror app/src/main/res/drawable/ic_launcher_{background,foreground}.xml."""
import re, sys
from PIL import Image, ImageDraw

OUT = sys.argv[1]
SS = 4                      # supersampling
N = 512 * SS
K = N / 108.0               # vector unit -> pixels

def hexc(h): return tuple(int(h[i:i+2], 16) for i in (0, 2, 4))

# Background: diagonal linear gradient #00897B -> #005048 (0,0)->(108,108)
a, b = hexc("00897B"), hexc("005048")
grad = Image.new("RGB", (256, 1))
for i in range(256):
    t = i / 255
    grad.putpixel((i, 0), tuple(round(a[c] + (b[c] - a[c]) * t) for c in range(3)))
# t = (x+y)/(2N): build via a rotated-free approach on a small canvas then resize
small = Image.new("RGB", (256, 256))
px = small.load()
for y in range(256):
    for x in range(256):
        px[x, y] = grad.getpixel(((x + y) // 2, 0))
img = small.resize((N, N), Image.BICUBIC).convert("RGBA")
d = ImageDraw.Draw(img)

def rr(x0, y0, x1, y1, r, col):
    d.rounded_rectangle([x0*K, y0*K, x1*K, y1*K], radius=r*K, fill="#" + col)

rr(35, 31, 75, 44, 4, "74F8E5")   # card (bottom hidden by wallet)
rr(30, 40, 80, 74, 7, "FFFFFF")   # wallet body
rr(60, 50, 84, 66, 5, "FFB951")   # clasp
d.ellipse([67*K, 55*K, 73*K, 61*K], fill="#845400")  # clasp dot

# Rupee path (Material Symbols currency_rupee), group scale 1.1, translate (29.4, 44.7)
P = ("M13.66,7C13.1,5.82 11.9,5 10.5,5L6,5V3h12v2H14.74c0.48,0.58 0.84,1.26 1.05,2L18,7v2"
     "l-2.02,0c-0.25,2.8 -2.61,5 -5.48,5H9.77l6.73,7h-2.77L7,14v-2h3.5c1.76,0 3.22,-1.3 3.46,-3"
     "L6,9V7L13.66,7z")
tok = re.findall(r"[A-Za-z]|-?\d*\.?\d+", P)
pts, i, cmd, cx, cy = [], 0, None, 0.0, 0.0
def num():
    global i; v = float(tok[i]); i += 1; return v
while i < len(tok):
    if tok[i].isalpha(): cmd = tok[i]; i += 1
    if cmd in "zZ": continue
    rel = cmd.islower(); C = cmd.upper()
    if C in "ML":
        x, y = num(), num()
        if rel: x, y = cx + x, cy + y
        cx, cy = x, y; pts.append((cx, cy))
    elif C == "H":
        x = num(); cx = cx + x if rel else x; pts.append((cx, cy))
    elif C == "V":
        y = num(); cy = cy + y if rel else y; pts.append((cx, cy))
    elif C == "C":
        c = [num() for _ in range(6)]
        if rel: c = [c[j] + (cx if j % 2 == 0 else cy) for j in range(6)]
        x0, y0 = cx, cy
        for s in range(1, 25):
            t = s / 24; u = 1 - t
            pts.append((u**3*x0 + 3*u*u*t*c[0] + 3*u*t*t*c[2] + t**3*c[4],
                        u**3*y0 + 3*u*u*t*c[1] + 3*u*t*t*c[3] + t**3*c[5]))
        cx, cy = c[4], c[5]
d.polygon([((x*1.1 + 29.4)*K, (y*1.1 + 44.7)*K) for x, y in pts], fill="#006A60")

img.resize((512, 512), Image.LANCZOS).convert("RGB").convert("RGBA").save(OUT, optimize=True)
print("wrote", OUT)
