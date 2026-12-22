"""Genera las skins originales de Ghost Launcher (PNG 64x64) en app/src/main/assets/skins.
Uso: pip install pillow && python tools/gen_skins.py
"""
from PIL import Image
import os

OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "skins")
os.makedirs(OUT, exist_ok=True)

def faces(u, v, w, h, d):
    return dict(top=(u + d, v, w, d), bottom=(u + d + w, v, w, d), right=(u, v + d, d, h),
                front=(u + d, v + d, w, h), left=(u + d + w, v + d, d, h), back=(u + 2 * d + w, v + d, w, h))

SHADE = dict(top=1.12, front=1.0, back=0.82, right=0.9, left=0.9, bottom=0.68)

def sh(c, f):
    return (max(0, min(255, int(c[0] * f))), max(0, min(255, int(c[1] * f))), max(0, min(255, int(c[2] * f))), c[3] if len(c) > 3 else 255)

def paint(img, box, fn):
    for name, (x0, y0, w, h) in faces(*box).items():
        for yy in range(h):
            for xx in range(w):
                c = fn(name, xx, yy, w, h)
                if c is not None:
                    img.putpixel((x0 + xx, y0 + yy), sh(c, SHADE[name]))

def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))

def make(name, slim, skin, hair, shirt, shirt2, pants, shoes, eye, accent, overlay_alpha=255, hood=True, glow=None):
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    aw = 3 if slim else 4
    # Cabeza
    def head(face, x, y, w, h):
        if face == "top" or face == "back":
            return hair
        if face in ("left", "right"):
            return hair if y < 3 else skin
        if y < 2:
            return hair
        # frente
        if y in (4, 5) and x in (1, 2, 5, 6):
            return eye
        if y == 6 and x in (3, 4):
            return lerp(skin, (200, 80, 120), 0.5)
        return skin
    paint(img, (0, 0, 8, 8, 8), head)
    # Torso con degradado y emblema de fantasma
    def body(face, x, y, w, h):
        t = y / max(1, h - 1)
        c = lerp(shirt, shirt2, t)
        if face == "front" and 1 <= x <= 6 and 2 <= y <= 7:
            ghost = ["..XX..", ".XXXX.", "XXXXXX", "XXXXXX", "X.XX.X", "X....X"]
            gx, gy = x - 1, y - 2
            if 0 <= gx < 6 and 0 <= gy < 6 and ghost[gy][gx] == "X":
                return (255, 255, 255)
        return c
    paint(img, (16, 16, 8, 12, 4), body)
    # Brazos
    def arm(face, x, y, w, h):
        if y >= h - 2:
            return skin
        return lerp(shirt, shirt2, y / max(1, h - 1))
    paint(img, (40, 16, aw, 12, 4), arm)
    paint(img, (32, 48, aw, 12, 4), arm)
    # Piernas
    def leg(face, x, y, w, h):
        if y >= h - 2:
            return shoes
        return pants
    paint(img, (0, 16, 4, 12, 4), leg)
    paint(img, (16, 48, 4, 12, 4), leg)
    # Capa exterior: capucha + detalles luminosos
    if hood:
        def hat(face, x, y, w, h):
            if face == "front":
                if y < 2 or x == 0 or x == w - 1:
                    return (*shirt, overlay_alpha)
                return None
            if face == "bottom":
                return None
            return (*shirt, overlay_alpha)
        paint(img, (32, 0, 8, 8, 8), hat)
    if glow:
        def jacket(face, x, y, w, h):
            if y % 4 == 0:
                return (*glow, 150)
            return None
        paint(img, (16, 32, 8, 12, 4), jacket)
        paint(img, (40, 32, aw, 12, 4), jacket)
        paint(img, (48, 48, aw, 12, 4), jacket)
        def pants_o(face, x, y, w, h):
            if y == 0:
                return (*glow, 170)
            return None
        paint(img, (0, 32, 4, 12, 4), pants_o)
        paint(img, (0, 48, 4, 12, 4), pants_o)
    img.save(os.path.join(OUT, name + ".png"))

P = (109, 40, 217)
make("ghost", False, (238, 238, 252), (28, 24, 44), P, (70, 24, 150), (26, 24, 42), (139, 92, 246), (20, 20, 34), (255, 255, 255), glow=(167, 139, 250))
make("ghost_blue", True, (232, 240, 255), (20, 28, 52), (37, 99, 235), (30, 58, 138), (20, 24, 40), (59, 130, 246), (14, 20, 40), (255, 255, 255), glow=(96, 165, 250))
make("shadow", False, (200, 196, 210), (10, 10, 14), (24, 24, 32), (10, 10, 16), (14, 14, 20), (80, 40, 160), (170, 90, 255), (255, 255, 255), glow=(124, 58, 237))
make("neon", True, (235, 235, 245), (16, 16, 28), (20, 20, 36), (80, 20, 160), (16, 16, 28), (34, 211, 238), (34, 211, 238), (255, 255, 255), glow=(34, 211, 238))
# Premium (solo apariencia)
make("aurora", False, (236, 244, 250), (14, 40, 60), (124, 58, 237), (14, 165, 233), (16, 30, 50), (52, 211, 153), (10, 30, 40), (255, 255, 255), glow=(52, 211, 153))
make("royal", True, (245, 236, 220), (10, 8, 4), (24, 20, 12), (46, 36, 10), (14, 12, 8), (245, 179, 1), (30, 20, 4), (255, 255, 255), glow=(245, 179, 1))
make("spectre", False, (245, 250, 255), (180, 200, 230), (200, 220, 255), (120, 150, 230), (150, 170, 220), (220, 235, 255), (60, 90, 160), (255, 255, 255), overlay_alpha=170, glow=(190, 220, 255))
print(sorted(os.listdir(OUT)))
