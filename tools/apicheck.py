#!/usr/bin/env python3
"""Lists Android APIs newer than MIN that a dex file uses, per calling method. Guarded uses show up too: read them.
usage: apicheck.py MIN CLASS_PREFIX file.dex..."""
import os,re,subprocess,sys
import xml.etree.ElementTree as ET
SDK=os.environ.get('ANDROID_HOME','/opt/homebrew/share/android-commandlinetools')
MIN=int(sys.argv[1]); PRE=sys.argv[2]; since={}; sup={}
for c in ET.parse(SDK+'/platforms/android-35/data/api-versions.xml').getroot():
    n=c.get('name'); cs=float(c.get('since','1')); since[n]=cs; sup[n]=[(x.get('name'),float(x.get('since',cs))) for x in c if x.tag in('extends','implements')]
    for m in c:
        if m.tag in('method','field'): since[n+'.'+m.get('name')]=max(cs,float(m.get('since',cs)))
def level(cls,mem):
    k=cls+'.'+mem
    if k in since: return since[k]
    ls=[max(l,s) for p,s in sup.get(cls,()) for l in [level(p,mem)] if l is not None]
    return min(ls) if ls else None
seen={}
for d in sys.argv[3:]:
    p=subprocess.Popen([SDK+'/build-tools/35.0.0/dexdump','-d',d],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True,errors='replace'); cur=''
    for l in p.stdout:
        m=re.search(r'\|\[[0-9a-f]+\] (\S+?):',l)
        if m: cur=m[1].replace('.','/'); continue
        if not cur.startswith(PRE): continue
        m=re.search(r'(?:invoke-\S+ \{.*?\}, |[si](?:get|put)\S* .*?, )L([^;]+);\.([^:]+):(\S+)',l)
        if m:
            v=level(m[1],m[2])
            if v is None and m[1] in since: v=since[m[1]]
            if v and v>MIN: seen.setdefault((v,m[1]+'.'+m[2]+m[3]),set()).add(cur)
for (v,a),w in sorted(seen.items()): print(int(v),a[:110],'<-',', '.join(sorted(x[len(PRE):] for x in w))[:150])
