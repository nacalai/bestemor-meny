import json,re,math
L=lambda n:json.load(open('/mnt/user-data/uploads/bestemor-skjerm/'+n,encoding='utf-8-sig'))
d=L('emner.json'); K={x['t'] for x in d}; e=[x for x in L('emner2.json') if x['t'] not in K]
for x in e: x['v']=max(x['v'],15000 if len(x['a'])>=3 else 2500)
d+=e; print(len(d), sum('d' in x for x in d), sum(len(x['a']) for x in d))
bad=re.compile(r"(?i)\b(sex|seks(uell|ualitet|\b)|sæd|porn|erot|sperma|spermier|penis|vagina|samleie|onani|orgasme|oralsex|analsex|anal|voldtekt|overgrep|drap|draps|seriemorder|morder|terror|massakre|selvmord|narkotika|kokain|heroin|amfetamin|cannabis|lsd|fetisj|bordell|prostitu|kjønnslepp|kjønnsorgan|testik|klitoris|incest|pedofil|swing|dildo|kondom|bdsm|nakenhet|striptease|escort|only ?fans|henrett|tortur|kannib)")
skip=re.compile(r"^(Liste over|Lister over|\d{1,4}$|\d+\. (januar|februar|mars|april|mai|juni|juli|august|september|oktober|november|desember)$|Spesial:|XHamster|Dødsfall|Fil:|MediaWiki|-$|\.|\d{4} )|sesong|episod",re.I)
ut=[]
for x in d:
    t,b=x['t'],x.get('b','')
    if 'd' in x or bad.search(t) or bad.search(b) or skip.search(t) or len(t)<2 or '\t' in t: continue
    al=[]
    seen={t.lower()}
    for a in x['a']:
        if a.lower() in seen or len(a)>45 or bad.search(a) or '|' in a or not re.search('[a-zæøå]',a.lower()): continue
        seen.add(a.lower()); al.append(a)
    ut.append((max(3.0,math.log10(x['v']+1)),t,b.replace('\t',' ')[:90],x.get('i',''),al[:14]))
ut.sort(key=lambda r:-r[0]); print(len(ut))
open('/home/claude/bestemor-meny/app/src/main/assets/emner.tsv','w').write(''.join(f"{t}\t{b}\t{i}\t{v:.2f}\t{'|'.join(a)}\n" for v,t,b,i,a in ut))
