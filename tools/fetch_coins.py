"""Télécharge les faces nationales des pièces de 2 € courantes depuis le site de la BCE
et les place dans app/src/main/assets/coins/ (WebP 320 px), avec la table des périodes
dans app/src/main/assets/coin_designs.json.

Usage : python -I tools/fetch_coins.py
Nécessite ffmpeg dans le PATH.
"""
import json
import os
import subprocess
import sys
import tempfile
import urllib.request

BASE = "https://www.ecb.europa.eu/euro/coins/common/shared/img/"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")

# Pays (identifiant du catalogue) -> [(première année du dessin, image BCE)]
# Chaque dessin s'applique de son année jusqu'à la veille du suivant.
DESIGNS = {
    "allemagne": [(2002, "de/Germany_2euro.jpg")],
    "andorre": [(2014, "ad/ad_2euro.jpg")],
    "autriche": [(2002, "at/Austria_2Euro.jpg")],
    "belgique": [(1999, "be/Belgium_2euroAl.jpg"), (2008, "be/Belgium_2euro_2008.jpg"),
                 (2014, "be/Belgium_2euro_2014ph.jpg")],
    "bulgarie": [(2026, "bg/Bulgaria_2euro.jpg")],
    "chypre": [(2008, "cy/Cyprus_2Euro.jpg")],
    "croatie": [(2023, "hr/Croatia_2euro.jpg")],
    "espagne": [(1999, "es/Spain_2Euro_2003.jpg"), (2010, "es/Spain_2euro_2014.jpg"),
                (2015, "es/Spain_2euro_2015.jpg")],
    "estonie": [(2011, "et/Estonia_2Euro.jpg")],
    "finlande": [(1999, "fi/Finland_2euro.jpg")],
    "france": [(1999, "fr/France_2euro.jpg"), (2022, "fr/France_2euro_2022.jpg")],
    "grece": [(2002, "gr/Greece_2euro.jpg")],
    "irlande": [(2002, "ie/Ireland_2euro.jpg")],
    "italie": [(2002, "it/Italy_2euro.jpg")],
    "lettonie": [(2014, "lv/Latvia_2euro.jpg")],
    "lituanie": [(2015, "lt/Lithuania_2euro_2015.jpg")],
    "luxembourg": [(2002, "lu/Luxembourg_2euro.jpg")],
    "malte": [(2008, "mt/Malta_2euro.jpg")],
    "monaco": [(2001, "mo/Monaco_2euro_2001.jpg"), (2006, "mo/Monaco_2euro_2006.jpg"),
               (2025, "mo/Monaco_2euro_2025.jpg")],
    "paysbas": [(1999, "nl/Netherlands_2euro_2001.jpg"), (2014, "nl/Netherlands_2Euro.jpg")],
    "portugal": [(2002, "pt/Portugal_2euro.jpg")],
    "saintmarin": [(2002, "sm/SanMarino_2euro_2010.jpg"), (2017, "sm/SanMarino_2euro_2017.jpg")],
    "slovaquie": [(2009, "sk/Slovakia_2Euro.jpg")],
    "slovenie": [(2007, "sl/Slovenia_2Euro.jpg")],
    # Jean-Paul II, Benoît XVI, François (portrait), François (armoiries).
    "vatican": [(2002, "va/Vaticano_2euro_2002.jpg"), (2006, "va/Vaticano_2euro_2013.jpg"),
                (2014, "va/Vaticano_2euro_2016.jpg"), (2017, "va/Vatican_2euro_2017.jpg")],
}


def main():
    out_dir = os.path.join(ASSETS, "coins")
    os.makedirs(out_dir, exist_ok=True)
    table = {}
    with tempfile.TemporaryDirectory() as tmp:
        for country, designs in DESIGNS.items():
            table[country] = []
            for year, path in designs:
                name = f"{country}_{year}.webp"
                src = os.path.join(tmp, os.path.basename(path))
                req = urllib.request.Request(BASE + path, headers={"User-Agent": "Mozilla/5.0 CollectionApp"})
                with urllib.request.urlopen(req) as r, open(src, "wb") as f:
                    f.write(r.read())
                subprocess.run(
                    ["ffmpeg", "-loglevel", "error", "-y", "-i", src,
                     "-vf", "scale=320:320:flags=lanczos", "-quality", "82",
                     os.path.join(out_dir, name)],
                    check=True,
                )
                table[country].append({"from": year, "file": f"coins/{name}"})
    with open(os.path.join(ASSETS, "coin_designs.json"), "w", encoding="utf-8") as f:
        json.dump(table, f, ensure_ascii=False, indent=1)
    total = sum(os.path.getsize(os.path.join(out_dir, x)) for x in os.listdir(out_dir))
    print(f"{sum(len(v) for v in table.values())} dessins, {total // 1024} Ko")


if __name__ == "__main__":
    sys.exit(main())
