#!/usr/bin/env python3
"""Resolve a GeckoView POM's runtime dependencies into plain jars. usage: deps.py geckoview.pom OUTDIR"""
import sys,re,os,io,zipfile,urllib.request
from concurrent.futures import ThreadPoolExecutor
import xml.etree.ElementTree as ET
REPOS=['https://dl.google.com/dl/android/maven2','https://repo1.maven.org/maven2','https://maven.mozilla.org/maven2']
def get(p):
    for r in REPOS:
        for _ in range(3):
            try: return urllib.request.urlopen(f'{r}/{p}',timeout=40).read()
            except urllib.error.HTTPError: break
            except Exception: continue
    return None
def path(g,a,v,ext): return f"{g.replace('.','/')}/{a}/{v}/{a}-{v}.{ext}"
def key(v): return [int(x) if x.isdigit() else -1 for x in re.split(r'[.\-]',v)]
def parse(data):
    root=ET.fromstring(re.sub(rb'xmlns="[^"]+"',b'',data,count=1)); out=[]
    props={p.tag:p.text or '' for p in root.findall('properties/*')}
    props['project.version']=root.findtext('version') or root.findtext('parent/version') or ''
    for d in root.findall('dependencies/dependency'):
        f=lambda t:re.sub(r'\$\{([^}]+)\}',lambda m:props.get(m[1],''),d.findtext(t) or '')
        if f('scope') in('test','provided','import') or f('optional')=='true': continue
        v=f('version').strip('[]()').split(',')[0]
        if v: out.append((f('groupId'),f('artifactId'),v))
    return out
pom,out=sys.argv[1:]; os.makedirs(out,exist_ok=True); best={}; q=parse(open(pom,'rb').read())
while q:
    new=[]
    for g,a,v in q:
        if (g,a)==('androidx.legacy','legacy-support-v4'): continue
        if (g,a) not in best or key(v)>key(best[g,a]): best[g,a]=v; new.append((g,a,v))
    with ThreadPoolExecutor(8) as ex: poms=list(ex.map(lambda d:get(path(*d,'pom')),new))
    q=[d for p in poms if p for d in parse(p)]
def fetch(i):
    (g,a),v=i; dst=f'{out}/{a}-{v}.jar'
    if os.path.exists(dst): return
    d=get(path(g,a,v,'aar'))
    if d:
        z=zipfile.ZipFile(io.BytesIO(d))
        res=[n for n in z.namelist() if n.startswith('res/') and not n.endswith('/')]
        if res: # keep resources: library code looks them up through its own R class
            r=f'{out}/res/{a}'; z.extractall(r,res)
            open(f'{r}/package','w').write(re.search(rb'package="([^"]+)"',z.read('AndroidManifest.xml'))[1].decode())
        d=z.read('classes.jar') if 'classes.jar' in z.namelist() else None
    else: d=get(path(g,a,v,'jar'))
    if d: open(dst,'wb').write(d)
    else: print('no artifact',g,a,v)
with ThreadPoolExecutor(8) as ex: list(ex.map(fetch,best.items()))
print(len(best),'deps',sum(os.path.getsize(f'{out}/{f}') for f in os.listdir(out))>>10,'KB')
