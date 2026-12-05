import json,re,sys
src,dst=sys.argv[1],sys.argv[2]
d=json.load(open(src))
L=[l for l in d['lessons'] if l['status']=='written']
n_sub=0
for l in L:
    for b in l['exercises']['substitution']:
        for it in b['items']:
            bs=re.findall(r'\[([^\]]+)\]',it['prompt'])
            if len(bs)>=2 and len(set(bs))==1:
                it['prompt']=f"{b['frame']}  [{bs[0]}]"; n_sub+=1
SLOTS={
 ('A1.2-L03-P3',0):'Zeitangabe (jed-)', ('A1.2-L03-P3',1):'Zeitangabe (nächst-)',
 ('A1.2-L13-P2',0):'Verb (Partizip II auf -en)',
 ('A1.2-L17-P1',1):'Adjektiv', ('A1.2-L17-P1',2):'Ort', ('A1.2-L17-P1',3):'Nomen',
}
n_slot=0
for l in L:
    for p in l['patterns']:
        for i,s in enumerate(p['slots']):
            if not s['fillers'] and (p['id'],i) in SLOTS:
                s['fillers']=[x.strip() for x in s['name'].split('/')]; s['name']=SLOTS[(p['id'],i)]; n_slot+=1
assert n_sub==52 and n_slot==6,(n_sub,n_slot)
d['schemaVersion']='1.0.1'
d['content']['changelog']=d['content'].get('changelog',[])+[{"version":"1.0.1","date":"2026-12-05","changes":[
 "52 substitution prompts: duplicated composite cue replaced by frame + cue",
 "6 pattern slots: fillers were stored in slot name; moved to fillers[] and named"]}]
json.dump(d,open(dst,'w'),ensure_ascii=False,indent=1)
print('fixed',n_sub,n_slot)
