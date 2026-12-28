import json,re
src=open('sett.py').read(); exec(src.split('ut={}; mangler')[0]); U='/mnt/user-data/uploads/bestemor-skjerm/'
A.update(json.load(open(U+'artbilde2.json',encoding='utf-8-sig')))
A.update({'Sigmund Freud':dict(t='Sigmund Freud',i='Sigmund_Freud,_by_Max_Halberstadt_(cropped).jpg',w=1647,h=2240),'Isaac Newton':dict(t='Isaac Newton',i='GodfreyKneller-IsaacNewton-1689.jpg',w=1364,h=1916),'Damplokomotiv':dict(t='Damplokomotiv',i="Stephenson's_Rocket.jpg",w=800,h=600),'Sykling':dict(t='Sykling',i='TourDeFrance_2005_07_09.jpg',w=2143,h=1709),'Datamaskin':dict(t='Datamaskin',i='HypertextEditingSystemConsoleBrownUniv1969.jpg',w=1428,h=1098),'Jul':dict(t='Jul',i='Adolph_Tidemand_Norsk_juleskik.jpg',w=445,h=600)})
if 'Anne Frank' in A: A['Anne Frank']['w'],A['Anne Frank']['h']=A['Anne Frank']['w']*3,A['Anne Frank']['h']*3
exec('ut={}; mangler'+src.split('ut={}; mangler')[1].split("json.dump(ut")[0])
for l in open('valg.txt'):
    k,a,t,c=l.strip().split('|'); c=c.split(';'); g=next((x for x in c if bilde(x)),None)
    if not g: print('UTEN BILDE',k,t,c,[A.get(x,{}).get('i') for x in c]); continue
    if c.index(g)>0: print('reserve',k,g,'|',[(x,A.get(x,{}).get('i')) for x in c[:c.index(g)]])
    t=t.replace('’',"’"); h=[q for q in ut[k]['h'] if not (str(q[0])==a)]
    ut[k]['h']=[[int(a),t+('' if t.endswith('.') else ''),bilde(g),1]]+h[:4]
for k,x in ut.items():
    for q in x['h']:
        q[1]=q[1].rstrip(' .'); b=A.get(q[2]) if q[3] else None
        q[3:]=[b['i'],round(b['w']/b['h'],2)] if b else ['',0]
    if not x['h'] or not x['h'][0][3]: print('MANGLER',k)
json.dump(ut,open('dager-ny.json','w'),ensure_ascii=False,separators=(',',':')); import os; print(os.path.getsize('dager-ny.json'))
for l in open('kort.txt'):
    k,t=l.strip().split('|'); ut[k]['h'][0][1]=t
for x in ut.values():
    y=[x['h'][0]]
    for q in x['h'][1:]:
        t=re.sub(r'\s*Se (også )?artikkel.*','',q[1]).strip(' .'); 
        if len(t)>150: t=re.split(r'(?<=[a-zæøå»\d]{3})\. ',t)[0]
        if len(t)<=170 and not re.search(r'(?i)jøde|holocaust|henret|drept|drep|semtex|voldt|myrd|omkom|trampes|gestapo|arrester|deporter',t): q[1]=t; y.append(q)
    x['h']=y
json.dump(ut,open('dager-ny.json','w'),ensure_ascii=False,separators=(',',':'))
print(max(len(x['h'][0][1]) for x in ut.values()), sum(len(x['h']) for x in ut.values()))
STYGT=re.compile(r'(?i)omkom|drept|drep|dør\b|død|krig|mord|myrd|henrett|massak|jordskjelv|ulykke|styrt|forlis|terror|bombe|angr[ie]p|okkup|erobr|slaget|belei|attent|kidnap|statsminister|delstat|jøde|nazi|hitler|sovjet|skutt|skyt|brann|flom|orkan|voldt|invad|kupp|opprør|fengs|dømt|dømm|domm|arrest|kapitul|general|hær\b|hæren|børs|aksje|pave|keiser|statue')
W=json.load(open(U+'dagwiki.json',encoding='utf-8-sig')); MN='januar februar mars april mai juni juli august september oktober november desember'.split()
def rent(x): x=re.sub(r'<ref.*?(</ref>|/>)','',x,flags=re.S); x=re.sub(r'<!--.*?-->','',x,flags=re.S); x=re.sub(r'\{\{formatnum:(\d+)\}\}',r'\1',x); x=re.sub(r'\{\{[^}]*\}\}','',x); return x
def flat(x): x=re.sub(r'\[\[(?:[^|\]]*\|)?([^\]]*)\]\]',r'\1',x); return re.sub(r"'{2,}|\[https?:\S+ ?|\]",'',x).strip(' .')
KJENT=re.compile(r'(?i)norsk|norge|oslo|bergen|trond|først|åpn|premiere|film|sang|plate|tog|jernbane|fly|skip|kino|radio|tv|patent|oppfin|oppdag|konge|dronning|prins|bok|roman|måne|rom|\bOL\b|olymp|fotball|teater|bro\b|tunnel')
import collections
for k,x in ut.items():
    if len(x['h'])>=5: continue
    mm,dd=k.split('-'); w=rent(W[f'{int(dd)}. {MN[int(mm)-1]}']); m=re.search(r'\n==\s*(Historie|Begivenheter|Hendelser)\s*==\n(.*?)(?=\n==[^=]|\Z)',w,re.S)
    if not m: print('ingen historie',k); continue
    har={str(q[0]) for q in x['h']}; kan=[]
    for l in m.group(2).split('\n'):
        q=re.match(r"^\*+\s*\[?\[?(\d{3,4})\]?\]?\s*[–:-]+\s*(.+)$",l)
        if not q or q.group(1) in har: continue
        t=flat(q.group(2)); a=int(q.group(1))
        if a<1000 or not 18<len(t)<135 or STYGT.search(t) or '{' in t or '|' in t: continue
        ln=[z.split('|')[0].split('#')[0].strip() for z in re.findall(r'\[\[([^\]]+)\]\]',q.group(2))]; ln=[z for z in ln if not re.match(r'^\d|^(USA|Norge|Sverige|England|Paris|London|Oslo|Frankrike|Tyskland|Italia|Storbritannia|Danmark)$',z)]
        kan.append((bool(KJENT.search(t))*2+(a>1850)+(a<2000)*.5,a,t,ln[0] if ln else ''))
    kan.sort(key=lambda z:-z[0])
    for s,a,t,ar in kan:
        if len(x['h'])>=5: break
        if str(a) in har: continue
        har.add(str(a)); x['h'].append([a,t[0].upper()+t[1:],ar,'',0])
json.dump(ut,open('dager-ny.json','w'),ensure_ascii=False,separators=(',',':')); print(collections.Counter(len(x['h']) for x in ut.values())); print(ut['12-28']['h'],[k for k,x in ut.items() if len(x['h'])<3])
import random; random.seed(3)
for k in random.sample(list(ut),9): print(k,[(q[0],q[1][:80]) for q in ut[k]['h'][1:]])
