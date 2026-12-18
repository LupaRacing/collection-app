"""Convertit le logo (pile de livres) en vecteurs Android.
Génère : ic_launcher_background.xml, ic_launcher_foreground.xml (icône adaptative)
et logo.xml (logo complet arrondi, pour l'écran d'accueil)."""
import sys

out = sys.argv[1]

def rr(x, y, w, h, r):
    r = min(r, w / 2, h / 2)
    return (f"M{x+r},{y} H{x+w-r} A{r},{r} 0 0 1 {x+w},{y+r} V{y+h-r} "
            f"A{r},{r} 0 0 1 {x+w-r},{y+h} H{x+r} A{r},{r} 0 0 1 {x},{y+h-r} "
            f"V{y+r} A{r},{r} 0 0 1 {x+r},{y} Z")

def path(d, fill=None, alpha=None, stroke=None, sw=None, salpha=None, grad=None):
    a = [f'android:pathData="{d}"']
    if fill: a.append(f'android:fillColor="{fill}"')
    if alpha is not None: a.append(f'android:fillAlpha="{alpha}"')
    if stroke:
        a.append(f'android:strokeColor="{stroke}"'); a.append(f'android:strokeWidth="{sw}"')
        if salpha is not None: a.append(f'android:strokeAlpha="{salpha}"')
    if grad:
        return f'<path {" ".join(a)}>\n<aapt:attr name="android:fillColor">{grad}</aapt:attr>\n</path>'
    return f'<path {" ".join(a)}/>'

def brass(x, y, w, h):
    return (f'<gradient android:type="linear" android:startX="{x}" android:startY="{y}" '
            f'android:endX="{x+w}" android:endY="{y+h}">'
            '<item android:offset="0" android:color="#FFF6D98A"/>'
            '<item android:offset="0.5" android:color="#FFD9A840"/>'
            '<item android:offset="1" android:color="#FFA6741F"/></gradient>')

def bg_grad():
    return ('<gradient android:type="radial" android:centerX="512" android:centerY="358" '
            'android:gradientRadius="870">'
            '<item android:offset="0" android:color="#FF8A5328"/>'
            '<item android:offset="1" android:color="#FF2A150A"/></gradient>')

# (x, y, largeur, couleur, abscisse de l'étiquette)
books = [(250, 272, 540, "#243F63", 434), (190, 392, 620, "#C48A2C", 414),
         (240, 512, 580, "#2F6B4A", 444), (176, 632, 660, "#8A2F2B", 420)]

def content():
    p = [path("M152,770 A360,26 0 1 0 872,770 A360,26 0 1 0 152,770 Z", "#1A0C05", 0.45)]
    for x, y, w, col, lx in books:
        h = 118
        p.append(path(rr(x, y, w, h, 16), col, stroke="#1A0C05", sw=4, salpha=0.55))
        p.append(path(rr(x, y, w, h, 16), "#000000", 0.12))
        p.append(path(rr(x, y, w, 30, 15), "#FFFFFF", 0.12))
        for bx in (x + 46, x + w - 56):
            p.append(path(rr(bx, y + 2, 10, 114, 0.01), grad=brass(bx, y + 2, 10, 114)))
        p.append(path(rr(lx, y + 30, 172, 58, 7), "#F6E9C8", stroke="#D9A840", sw=4))
        p.append(path(rr(lx + 26, y + 46, 120, 7, 3.5), "#6A4120", 0.7))
        p.append(path(rr(lx + 46, y + 62, 80, 6, 3), "#6A4120", 0.4))
    # Signet rouge.
    p.append(path("M660,266 V604 L692,574 L724,604 V266 Z", "#C0392B", stroke="#6E1B14", sw=3))
    return "\n".join(p)

HEAD = ('<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    xmlns:aapt="http://schemas.android.com/aapt"\n'
        '    android:width="{w}dp" android:height="{w}dp"\n'
        '    android:viewportWidth="1024" android:viewportHeight="1024">\n')

with open(f"{out}/ic_launcher_background.xml", "w", encoding="utf-8") as f:
    f.write(HEAD.format(w=108) + path("M0,0 H1024 V1024 H0 Z", grad=bg_grad()) + "\n</vector>\n")

# Premier plan réduit pour tenir dans la zone sûre des icônes adaptatives (masque rond).
with open(f"{out}/ic_launcher_foreground.xml", "w", encoding="utf-8") as f:
    f.write(HEAD.format(w=108)
            + '<group android:pivotX="512" android:pivotY="512" android:scaleX="0.78" android:scaleY="0.78"'
              ' android:translateX="6" android:translateY="-9">\n'
            + content() + "\n</group>\n</vector>\n")

with open(f"{out}/logo.xml", "w", encoding="utf-8") as f:
    f.write(HEAD.format(w=96) + path(rr(0, 0, 1024, 1024, 230), grad=bg_grad()) + "\n" + content() + "\n</vector>\n")
print("ok")
