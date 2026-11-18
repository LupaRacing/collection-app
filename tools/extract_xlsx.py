"""Extrait le catalogue et l'état initial du fichier Excel vers app/src/main/assets.
Usage : python -I tools/extract_xlsx.py "<fichier.xlsx>" app/src/main/assets
"""
import json, re, sys, unicodedata, zipfile, xml.etree.ElementTree as ET

NS = {'m': 'http://schemas.openxmlformats.org/spreadsheetml/2006/main'}
REL = '{http://schemas.openxmlformats.org/officeDocument/2006/relationships}id'

def col_index(ref):
    letters = re.match(r'[A-Z]+', ref).group(0)
    n = 0
    for ch in letters:
        n = n * 26 + ord(ch) - 64
    return n - 1

def slug(s):
    s = unicodedata.normalize('NFKD', s).encode('ascii', 'ignore').decode()
    return re.sub(r'[^a-z0-9]+', '', s.lower())

def load(path):
    z = zipfile.ZipFile(path)
    ss = []
    if 'xl/sharedStrings.xml' in z.namelist():
        for si in ET.fromstring(z.read('xl/sharedStrings.xml')):
            ss.append(''.join(t.text or '' for t in si.iter('{%s}t' % NS['m'])))
    wb = ET.fromstring(z.read('xl/workbook.xml'))
    rels = ET.fromstring(z.read('xl/_rels/workbook.xml.rels'))
    target = {r.get('Id'): r.get('Target') for r in rels}
    sheets = {}
    for s in wb.find('m:sheets', NS):
        t = target[s.get(REL)].lstrip('/')
        if not t.startswith('xl/'):
            t = 'xl/' + t
        root = ET.fromstring(z.read(t))
        grid = {}
        for row in root.iter('{%s}row' % NS['m']):
            r = int(row.get('r'))
            for c in row.findall('m:c', NS):
                v = c.find('m:v', NS)
                if v is None or v.text is None:
                    isv = c.find('m:is', NS)
                    if isv is None:
                        continue
                    val = ''.join(t.text or '' for t in isv.iter('{%s}t' % NS['m']))
                else:
                    t_ = c.get('t')
                    val = v.text
                    if t_ == 's':
                        val = ss[int(val)]
                    elif t_ == 'b':
                        val = val == '1'
                    elif t_ in (None, 'n'):
                        f = float(val)
                        val = int(f) if f.is_integer() else f
                grid[(r, col_index(c.get('r')))] = val
        sheets[s.get('name')] = grid
    return sheets

def text(v):
    if v is None:
        return ''
    if isinstance(v, float) and v.is_integer():
        v = int(v)
    return str(v).strip()

def num(v):
    try:
        return int(float(v))
    except (TypeError, ValueError):
        return None

def truthy(v):
    return v is True or v == 1

def main(xlsx, out):
    sh = load(xlsx)
    catalog, state = {}, {}

    # --- 2 euros courantes : ligne 1 = années, lignes 3.. = pays
    g = sh['2€']
    years = {}
    c = 5
    while (1, c) in g:
        years[c] = num(g[(1, c)])
        c += 1
    countries = []
    r = 3
    while (r, 0) in g and text(g[(r, 0)]):
        name = text(g[(r, 0)])
        first = num(g.get((r, 1)))
        cid = slug(name)
        countries.append({'id': cid, 'name': name, 'firstYear': first})
        for col, y in years.items():
            if first is not None and y >= first and truthy(g.get((r, col))):
                state.setdefault('courantes', {})[f'{cid}_{y}'] = {'owned': True}
        r += 1
    catalog['courantes'] = {'years': [years[k] for k in sorted(years)], 'countries': countries}

    # --- commémoratives
    g = sh['2€ Commémoratives']
    items, seen = [], {}
    r = 2
    while (r, 0) in g or (r, 1) in g:
        year, country = num(g.get((r, 0))), text(g.get((r, 1)))
        if year is None and not country:
            r += 1
            continue
        key = f'{year}_{slug(country)}'
        seen[key] = seen.get(key, 0) + 1
        iid = f'{key}_{seen[key]}'
        items.append({'id': iid, 'year': year, 'country': country,
                      'theme': text(g.get((r, 2))), 'mintage': num(g.get((r, 7)))})
        st = {}
        if truthy(g.get((r, 3))): st['owned'] = True
        if num(g.get((r, 4))): st['doubles'] = num(g.get((r, 4)))
        if text(g.get((r, 5))): st['condition'] = text(g.get((r, 5)))
        if text(g.get((r, 6))): st['value'] = text(g.get((r, 6)))
        if st: state.setdefault('commemoratives', {})[iid] = st
        r += 1
    catalog['commemoratives'] = items

    # --- livres : Bécassine A..F, Agatha Christie H..N, à partir de la ligne 3
    g = sh['Livres']
    def books(c0, cols, sid):
        out_, r_ = [], 3
        while (r_, c0 + 1) in g and text(g[(r_, c0 + 1)]):
            n = num(g.get((r_, c0)))
            # Les hors-séries n'ont pas de numéro : identifiant distinct pour ne pas
            # entrer en collision avec un album numéroté.
            b = {'id': f'{sid}_{n}' if n is not None else f'{sid}_hs{r_}', 'num': n,
                 'title': text(g.get((r_, c0 + 1))), 'year': num(g.get((r_, c0 + 2))),
                 'type': text(g.get((r_, c0 + 3)))}
            if 'hero' in cols: b['hero'] = text(g.get((r_, c0 + cols['hero'])))
            out_.append(b)
            st = {}
            if truthy(g.get((r_, c0 + cols['owned']))): st['owned'] = True
            note = text(g.get((r_, c0 + cols['note'])))
            if note: st['note'] = note
            if st: state.setdefault(sid, {})[b['id']] = st
            r_ += 1
        return out_
    catalog['becassine'] = books(0, {'owned': 4, 'note': 5}, 'becassine')
    catalog['agatha'] = books(7, {'hero': 4, 'owned': 5, 'note': 6}, 'agatha')

    for k in ('commemoratives', 'becassine', 'agatha'):
        ids = [x['id'] for x in catalog[k]]
        dups = sorted({i for i in ids if ids.count(i) > 1})
        if dups:
            sys.exit(f'Identifiants en double dans {k} : {dups}')

    for k, v in [('catalog.json', catalog), ('seed.json', state)]:
        with open(f'{out}/{k}', 'w', encoding='utf-8') as f:
            json.dump(v, f, ensure_ascii=False, separators=(',', ':'))
    print('pays', len(countries), 'annees', len(years),
          'commemo', len(items), 'becassine', len(catalog['becassine']),
          'agatha', len(catalog['agatha']))
    print('seed', {k: len(v) for k, v in state.items()})

if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
