"""Télécharge les couvertures des livres (Bécassine, Agatha Christie) dans app/src/main/assets/covers/<id>.webp.

Sources, dans l'ordre :
  1. tools/covers_extra.json : {"becassine_3": "https://…/image.jpg", …} pour compléter à la main ;
  2. Open Library (covers.openlibrary.org), recherche par titre exact.

Usage : python -I tools/fetch_covers.py      (nécessite ffmpeg dans le PATH)
Les couvertures déjà présentes ne sont pas retéléchargées.
"""
import json
import os
import re
import subprocess
import tempfile
import time
import unicodedata
import urllib.parse
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
EXTRA = os.path.join(ROOT, "tools", "covers_extra.json")
UA = {"User-Agent": "CollectionApp/1.0 (personal coin and book catalogue)"}


def words(s):
    s = unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode().lower()
    return set(re.sub(r"[^a-z ]", "", s).split())


def open_library(title):
    url = "https://openlibrary.org/search.json?" + urllib.parse.urlencode(
        {"title": title, "fields": "title,cover_i", "limit": 10})
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA)) as r:
        docs = json.load(r)["docs"]
    for d in docs:
        if d.get("cover_i") and words(d["title"]) == words(title):
            return f"https://covers.openlibrary.org/b/id/{d['cover_i']}-L.jpg"
    return None


def main():
    catalog = json.load(open(os.path.join(ASSETS, "catalog.json"), encoding="utf-8"))
    books = catalog["becassine"] + catalog["agatha"]
    extra = json.load(open(EXTRA, encoding="utf-8")) if os.path.exists(EXTRA) else {}
    out_dir = os.path.join(ASSETS, "covers")
    os.makedirs(out_dir, exist_ok=True)
    missing = []
    with tempfile.TemporaryDirectory() as tmp:
        for b in books:
            dst = os.path.join(out_dir, b["id"] + ".webp")
            if os.path.exists(dst):
                continue
            url = extra.get(b["id"])
            if not url:
                url = open_library(b["title"])
                time.sleep(0.4)
            if not url:
                missing.append(b["title"])
                continue
            raw = os.path.join(tmp, "img")
            try:
                with urllib.request.urlopen(urllib.request.Request(url, headers=UA)) as r, open(raw, "wb") as f:
                    f.write(r.read())
            except Exception as e:
                print("Échec", b["title"], ":", e)
                missing.append(b["title"])
                continue
            # 300 px de haut : assez pour la fiche, léger pour la liste.
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", raw,
                            "-vf", "scale=-2:300:flags=lanczos", "-quality", "80", dst], check=True)
    have = len(os.listdir(out_dir))
    print(f"{have}/{len(books)} couvertures")
    if missing:
        print("Sans couverture :", ", ".join(missing))


if __name__ == "__main__":
    main()
