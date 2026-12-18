"""Associe chaque pièce commémorative du catalogue à sa photo officielle (site de la BCE),
puis télécharge les photos réduites dans app/src/main/assets/comm/<id>.webp.

Usage : python -I tools/fetch_commemoratives.py
Nécessite ffmpeg dans le PATH. Les années sans page BCE (ex. l'année en cours)
restent sans photo : l'appli affiche alors la pièce dessinée.
"""
import html, json, os, re, subprocess, sys, tempfile, unicodedata, urllib.request
from collections import defaultdict
from itertools import permutations

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
PAGE = "https://www.ecb.europa.eu/euro/coins/comm/html/comm_{}.en.html"
IMG = "https://www.ecb.europa.eu/euro/coins/comm/html/"
UA = {"User-Agent": "Mozilla/5.0 CollectionApp"}

# Cas que l'appariement automatique ne sait pas trancher : (année, pays, début du thème) -> image BCE.
OVERRIDES = {
    (2009, "luxembourg", "90e anniversaire"): "comm_2009/comm_2009_lu.jpg",
    (2009, "luxembourg", "Émission commune"): "comm_2009/joint_comm_2009_Luxembourg.jpg",
    (2020, "lituanie", "Haute Lituanie"): "comm_2020/comm_2020_lt_aucksta.jpg",
    (2020, "lituanie", "La Colline des Croix"): "comm_2020/comm_2020_li_unesco_kalnas.jpg",
}


def get(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA)) as r:
        return r.read()


def pages():
    out = {}
    for y in range(2004, 2100):
        try:
            out[y] = get(PAGE.format(y)).decode("utf-8")
        except Exception:
            if y > 2024:
                break
    return out


EN={'Germany':'allemagne','Andorra':'andorre','Austria':'autriche','Belgium':'belgique','Bulgaria':'bulgarie','Cyprus':'chypre',
'Croatia':'croatie','Spain':'espagne','Estonia':'estonie','Finland':'finlande','France':'france','Greece':'grece','Ireland':'irlande',
'Italy':'italie','Latvia':'lettonie','Lithuania':'lituanie','Luxembourg':'luxembourg','Malta':'malte','Monaco':'monaco',
'Netherlands':'paysbas','The Netherlands':'paysbas','Portugal':'portugal','San Marino':'saintmarin','Slovakia':'slovaquie',
'Slovenia':'slovenie','Vatican City':'vatican','Vatican':'vatican'}
def slug(s):
    s=unicodedata.normalize('NFKD',s).encode('ascii','ignore').decode(); return re.sub(r'[^a-z0-9]+','',s.lower())
clean=lambda t: html.unescape(re.sub(r'<[^>]+>','',t)).strip()
def vol(t):
    t=t.lower().replace('\xa0',' ')
    m=re.search(r'([\d][\d,. ]*)\s*(million|millions)?',t)
    if not m: return None
    n=float(re.sub(r'[ ,]','',m.group(1)).replace('.','') if not m.group(2) else re.sub(r'[ ,]','',m.group(1)).replace(',','.'))
    return int(n*1e6) if m.group(2) else int(n)


def match(cat, html_pages):
    ecb = []
    for y, s in sorted(html_pages.items()):
        for b in re.split(r'<div class="box">',s)[1:]:
            imgs=re.findall(r'<img src="([^"]+)"',b)
            h3=[clean(x) for x in re.findall(r'<h3>(.*?)</h3>',b,re.S)]
            flat=html.unescape(re.sub(r'\s+',' ',re.sub(r'<[^>]+>',' ',b)))
            feats=[f.strip(' :') for f in re.findall(r'Feature\s*:?\s*(.*?)\s*Description',flat)]
            vols=[clean(x) for x in re.findall(r'<strong>Issuing volume\s*:?\s*</strong>:?(.*?)</p>',b,re.S)]
            if not imgs or not h3: continue
            country=EN.get(h3[0])
            ecb.append(dict(year=y,c=country,feat=feats[0] if feats else '',vol=vol(vols[0]) if vols else None,img=f'comm_{y}/'+imgs[0].split('/')[-1] if '/' in imgs[0] else imgs[0],src=imgs[0],joint=False,label=h3[0]))
            if len(imgs)>1:
                jf=feats[1] if len(feats)>1 else ''
                for im in imgs[1:]:
                    name=im.split('/')[-1]
                    c=None
                    for en,fr in EN.items():
                        if en.replace(' ','').lower() in name.replace(' ','').replace('_','').lower(): c=fr
                    if 'nederland' in name.lower(): c='paysbas'
                    if c is None and 'EU1' in name: c='allemagne'
                    ecb.append(dict(year=y,c=c,feat=jf,vol=None,src=im,joint=True,label=name))
    for e in ecb:
        if e['c'] is None: print('PAYS INCONNU',e['year'],e['label'])
    STOP=set('anniversaire anniversary naissance birth mort death years since from the of and de la le les des du en au aux ans year years'.split())
    def toks(t):
        t=unicodedata.normalize('NFKD',t).encode('ascii','ignore').decode().lower()
        t=re.sub(r'(\d) (\d)',r'\1\2',t)  # « 2 400th » -> « 2400th »
        nums={n for n in re.findall(r'\d+',t)}
        words={w[:5] for w in re.findall(r'[a-z]{4,}',t) if w not in STOP}
        return nums,words
    def sim(a,b):
        na,wa=toks(a); nb,wb=toks(b)
        return 3*len(na&nb)+len(wa&wb)
    JOINT=re.compile(r'[ée]mission commune|mise en circulation des billets|trait[eé] de rome|union [eé]conomique et mon[eé]taire|\buem\b|dix ans|10e anniversaire de l.euro|10 ans de l.euro|euro fiduciaire|drapeau|erasmus|30e anniversaire du drapeau|introduction de l.euro',re.I)
    groups=defaultdict(list); eg=defaultdict(list)
    for c in cat: groups[(c['year'],slug(c['country']))].append(c)
    for e in ecb: eg[(e['year'],e['c'])].append(e)
    res={}; how=defaultdict(int); unsure=[]; matched=[]
    for k,cs in groups.items():
        es=list(eg.get(k,[]))
        cs=list(cs)
        # 1) émissions communes
        jc=[c for c in cs if JOINT.search(c['theme'])]; je=[e for e in es if e['joint']]
        if len(jc)==1 and len(je)==1:
            res[jc[0]['id']]=je[0]; how['commune']+=1; cs.remove(jc[0]); es.remove(je[0])
        es=[e for e in es if not e['joint']] if not jc else es
        # 2) tirage identique
        for c in list(cs):
            m=[e for e in es if c.get('mintage') and e['vol'] and abs(e['vol']-c['mintage'])<=max(1000,c['mintage']*0.001)]
            if len(m)==1:
                res[c['id']]=m[0]; how['tirage']+=1; cs.remove(c); es.remove(m[0])
        # 3) un seul restant
        if len(cs)==1 and len(es)==1:
            res[cs[0]['id']]=es[0]; how['unique']+=1; cs=[]; es=[]
        # 4) ressemblance des thèmes (nombres et noms propres)
        from itertools import permutations
        if cs and es:
            n=min(len(cs),len(es))
            best=None; scores=[]
            for perm in permutations(range(len(es)),n) if len(cs)<=len(es) else []:
                sc=sum(sim(cs[i]['theme'],es[j]['feat']) for i,j in enumerate(perm))
                scores.append(sc)
                if best is None or sc>best[0]: best=(sc,perm)
            if best and best[0]>0 and scores.count(best[0])==1:
                for i,j in enumerate(best[1]):
                    res[cs[i]['id']]=es[j]; how['ressemblance']+=1; matched.append((cs[i],es[j]))
                cs=cs[n:]
            else:
                for c in cs: unsure.append((c,None)); how['incertain']+=1
                cs=[]
        for c in cs:
            how['sans image']+=1; unsure.append((c,None))
    for c in cat:
        for (y, co, start), img in OVERRIDES.items():
            if c["year"] == y and slug(c["country"]) == co and c["theme"].startswith(start):
                res[c["id"]] = {"src": img}
    print(dict(how), "->", len(res), "photos sur", len(cat))
    return {k: v["src"] for k, v in res.items()}


def main():
    cat = json.load(open(os.path.join(ASSETS, "catalog.json"), encoding="utf-8"))["commemoratives"]
    found = match(cat, pages())
    out_dir = os.path.join(ASSETS, "comm")
    os.makedirs(out_dir, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        for i, (cid, src) in enumerate(sorted(found.items())):
            dst = os.path.join(out_dir, cid + ".webp")
            if os.path.exists(dst):
                continue
            raw = os.path.join(tmp, "img")
            open(raw, "wb").write(get(IMG + urllib.request.quote(src)))
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", raw,
                            "-vf", "scale=240:240:flags=lanczos", "-quality", "78", dst], check=True)
            if i % 50 == 0:
                print(i, "/", len(found))
    total = sum(os.path.getsize(os.path.join(out_dir, f)) for f in os.listdir(out_dir))
    print(len(os.listdir(out_dir)), "photos,", total // 1024, "Ko")


if __name__ == "__main__":
    main()
