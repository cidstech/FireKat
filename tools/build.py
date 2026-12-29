#!/usr/bin/env python3
"""Builds FireKat: one APK holding several Gecko engines. See README.md.
usage: build.py --engines DIR --out firekat.apk
DIR/<id>/ holds an unpacked GeckoView AAR (classes.jar, jni/, assets/, res/), deps/*.jar and ubo/."""
import argparse,glob,hashlib,json,lzma,os,re,shutil,struct,subprocess,sys,time,zipfile
from concurrent.futures import ThreadPoolExecutor,ProcessPoolExecutor
P=lambda *a:os.path.join(*a)
ROOT=os.path.dirname(os.path.dirname(os.path.abspath(__file__))); W=P(ROOT,'build')
SDK=os.environ.get('ANDROID_HOME','/opt/homebrew/share/android-commandlinetools')
BT=P(SDK,'build-tools/35.0.0'); JAR=P(SDK,'platforms/android-35/android.jar')
LIB=P(os.path.dirname(os.path.abspath(__file__)),'lib')
JH=os.environ.get('FIREKAT_JDK','/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home')
ENV=dict(os.environ,JAVA_HOME=JH)
VERSION,CODE='1.0-beta4','4'
# id: (gecko version label, min API, ABIs)
ENGINES=json.load(open(P(ROOT,'engines.json')))
def run(*c,**k):
    r=subprocess.run(list(map(str,c)),env=ENV,capture_output=True,text=True,**k)
    if r.returncode: sys.exit(f"FAILED {' '.join(map(str,c))[:300]}\n{(r.stdout+r.stderr)[-6000:]}")
    return r.stdout
def fresh(d): shutil.rmtree(d,ignore_errors=True); os.makedirs(d); return d
def srcs(*ds): return [f for d in ds for f in glob.glob(P(ROOT,'app/src',d,'**/*.java'),recursive=True)]

def manifest(minsdk,eng):
    svc={}
    for e in ENGINES:
        m=open(P(eng,e,'AndroidManifest.xml')).read()
        for s in re.findall(r'<service\b(.*?)>',m,re.S):
            n=re.search(r'android:name="([^"]+)"',s)[1]
            if 'isolatedProcess="true"' in s or 'ipdlunittest' in n: continue
            svc[n]=re.search(r'android:process="([^"]+)"',s)[1]
    services='\n'.join(f'<service android:name="{n}" android:enabled="true" android:exported="false" android:process="{p}"/>' for n,p in sorted(svc.items()))
    m=open(P(ROOT,'app/AndroidManifest.xml')).read()
    return m.replace('<!--GECKO-->',services).replace('@MIN@',str(minsdk)).replace('@CODE@',CODE).replace('@VERSION@',VERSION)

def pack(job):
    dst,entries,bcj=job  # entries: (name, path); cached by content hash
    h=hashlib.sha256(bcj.encode())
    for n,p in entries: h.update(n.encode()); h.update(open(p,'rb').read())
    size=sum(os.path.getsize(p) for _,p in entries); key=h.hexdigest()[:20]; c=P(ROOT,'build-cache',key+'.pack')
    if not os.path.exists(c):
        f=[{'id':lzma.FILTER_LZMA2,'preset':6,'dict_size':8<<20}]  # 8 MB dictionary: all that old heaps can spare
        if bcj: f.insert(0,{'id':{'thumb':lzma.FILTER_ARMTHUMB,'x86':lzma.FILTER_X86}[bcj]})
        with lzma.open(c+'.tmp','wb',check=lzma.CHECK_CRC32,filters=f) as o:
            for n,p in entries:
                b=n.encode(); o.write(struct.pack('>H',len(b))+b+struct.pack('>q',os.path.getsize(p))); o.write(open(p,'rb').read())
        os.rename(c+'.tmp',c)
    shutil.copy(c,dst); return key,size,os.path.getsize(dst)

def needed(path): # DT_NEEDED entries of a little-endian ELF file
    b=open(path,'rb').read(); w64=b[4]==2; u=struct.unpack_from
    ph,=u('<Q' if w64 else '<I',b,32 if w64 else 28); sz,n=u('<HH',b,54 if w64 else 42); load=[]; dyn=None
    for i in range(n):
        o=ph+i*sz; t,=u('<I',b,o)
        off,va,fs=(u('<Q',b,o+8)[0],u('<Q',b,o+16)[0],u('<Q',b,o+32)[0]) if w64 else (u('<I',b,o+4)[0],u('<I',b,o+8)[0],u('<I',b,o+16)[0])
        if t==1: load.append((off,va,fs))
        if t==2: dyn=(off,fs)
    f,s=('<qQ',16) if w64 else ('<iI',8); d=[u(f,b,dyn[0]+i) for i in range(0,dyn[1],s)]
    va=next(v for t,v in d if t==5); st=next(off+va-v for off,v,fs in load if v<=va<v+fs)
    return [b[st+v:b.index(b'\0',st+v)].decode() for t,v in d if t==1]
def load_order(d): # dependencies first: old linkers find already loaded libraries only, and never retry a failed one
    libs={f:needed(P(d,f)) for f in sorted(os.listdir(d)) if f.endswith('.so')}; want=[]
    def visit(f):
        if f in libs and f not in want:
            for x in libs[f]: visit(x)
            want.append(f)
    for f in ('libmozglue.so','libnss3.so','libxul.so','libsoftokn3.so','libfreebl3.so','libmozavcodec.so','libcrashhelper.so'): visit(f)
    return [f for f in want if f not in ('libxul.so','libcrashhelper.so')]

def engine(e,cfg,eng,rdir):
    d=P(eng,e); w=fresh(P(W,e)); classes=fresh(P(w,'classes'))
    deps=glob.glob(P(d,'deps/*.jar'))
    # drop every Mozilla class we compile our own version of (EnterpriseRoots; all patched ones for the 4.1+ port)
    ours={re.sub(r'.*/(org/mozilla/.*)\.java$',r'\1',f) for f in srcs(e,'roots') if '/org/mozilla/' in f}
    gv=P(w,'gv.jar')
    with zipfile.ZipFile(P(d,'classes.jar')) as i,zipfile.ZipFile(gv,'w') as o:
        for n in i.infolist():
            if n.filename.removesuffix('.class').split('$')[0] not in ours: o.writestr(n,i.read(n))
    cp=':'.join([JAR,gv,P(W,'boot.jar')]+deps)
    run(P(JH,'bin/javac'),'-nowarn','-Xlint:-options','-source','8','-target','8','-encoding','UTF-8','-bootclasspath',JAR+':'+P(BT,'core-lambda-stubs.jar'),'-cp',cp,'-d',classes,*srcs('ui',e,'roots'))
    app=P(w,'app.jar'); run(P(JH,'bin/jar'),'cf',app,'-C',classes,'.')
    out=fresh(P(w,'dex')); desugar=['--desugared-lib',P(LIB,'desugar.json')] if cfg.get('desugar') else []
    run(P(JH,'bin/java'),'-Xmx2g','-cp',P(BT,'lib/d8.jar'),'com.android.tools.r8.R8','--release','--min-api',cfg['minSdk'],*desugar,
        '--lib',JAR,'--classpath',P(W,'boot.jar'),'--pg-conf',P(ROOT,'app/engine.pro'),'--output',out,app,gv,*[x for x in deps if not re.search(r'(kotlin-stdlib-jdk|kotlin-stdlib-common|empty-to-avoid|/annotations?-|collection-1\.7\.0|lifecycle-common-2\.11\.0|listenablefuture-9999|coroutines-core-1\.9)',x)])
    if desugar: # java.util.stream, java.time and friends, under j$, in a dex file of their own
        ld=fresh(P(w,'desugar')); run(P(JH,'bin/java'),'-cp',P(BT,'lib/d8.jar'),'com.android.tools.r8.L8','--release','--min-api',cfg['minSdk'],'--lib',JAR,*desugar,'--output',ld,P(LIB,'desugar_jdk_libs.jar'),P(LIB,'desugar_cfg.jar'))
        n=len(glob.glob(P(out,'*.dex'))); os.rename(P(ld,'classes.dex'),P(out,f'classes{n+1}.dex'))
    codes=[]
    for i in range(1,len(glob.glob(P(out,'classes*.dex')))+1): # one dex per jar: Dalvik ignores classes2.dex
        c=P(w,f'code{i}.jar'); codes.append((f'code{i}.jar',c))
        with zipfile.ZipFile(c,'w',zipfile.ZIP_DEFLATED) as z: z.writestr(zipfile.ZipInfo('classes.dex',(1981,1,1,0,0,0)),open(P(out,'classes.dex' if i==1 else f'classes{i}.dex'),'rb').read(),zipfile.ZIP_DEFLATED)
    # what Gecko sees as "the APK": omni.ja must be stored uncompressed
    apk=P(w,'engine.apk')
    with zipfile.ZipFile(apk,'w',zipfile.ZIP_STORED) as z:
        t=(1981,1,1,0,0,0)
        def add(n,p,c):
            i=zipfile.ZipInfo(n,t); i.compress_type=c; z.writestr(i,open(p,'rb').read())
        for r,_,fs in sorted(os.walk(P(d,'assets'))):
            for f in sorted(fs): add('assets/'+os.path.relpath(P(r,f),P(d,'assets')),P(r,f),zipfile.ZIP_STORED)
        for r,_,fs in sorted(os.walk(P(d,'ubo'))):
            if 'META-INF' in r: continue
            for f in sorted(fs):
                if r==P(d,'ubo') and f=='manifest.json' and int(cfg['gecko'].split('.')[0])<128: # key unknown to old Gecko, fatal for built-ins
                    m=json.load(open(P(r,f))); m['browser_specific_settings']['gecko'].pop('data_collection_permissions',None)
                    z.writestr(zipfile.ZipInfo('assets/ubo/manifest.json',t),json.dumps(m)); continue
                add('assets/ubo/'+os.path.relpath(P(r,f),P(d,'ubo')),P(r,f),zipfile.ZIP_DEFLATED)
    jobs=[(P(w,'common.pack'),codes+[('engine.apk',apk)],'')]
    for a in cfg['abis']:
        order=P(w,a+'.order'); open(order,'w').write('\n'.join(load_order(P(d,'jni',a)))+'\n')
        jobs.append((P(w,a+'.pack'),[('lib/order.txt',order)]+[('lib/'+f,P(d,'jni',a,f)) for f in sorted(os.listdir(P(d,'jni',a))) if f.endswith('.so')],{'armeabi-v7a':'thumb','x86':'x86'}.get(a,'')))
    return e,cfg,jobs

def main():
    ap=argparse.ArgumentParser(); ap.add_argument('--engines',required=True); ap.add_argument('--out',default=P(ROOT,'firekat.apk')); o=ap.parse_args()
    t0=time.time(); eng=os.path.abspath(o.engines); fresh(W); os.makedirs(P(ROOT,'build-cache'),exist_ok=True)
    minsdk=min(c['minSdk'] for c in ENGINES.values())
    # resources: ours plus each engine's
    flats=[]; libs=sorted(glob.glob(P(eng,'*/deps/res/*')))
    pkgs=':'.join(sorted({'org.mozilla.geckoview'}|{open(P(l,'package')).read() for l in libs}))
    for i,r in enumerate([P(l,'res') for l in libs]+[P(eng,e,'res') for e in reversed(list(ENGINES)) if os.path.isdir(P(eng,e,'res'))]+[P(ROOT,'app/res')]):
        f=P(W,f'res{i}.zip'); run(P(BT,'aapt2'),'compile','--dir',r,'-o',f); flats+=['-R',f]
    open(P(W,'AndroidManifest.xml'),'w').write(manifest(minsdk,eng))
    gen=fresh(P(W,'gen')); base=P(W,'base.apk')
    run(P(BT,'aapt2'),'link','-I',JAR,'--manifest',P(W,'AndroidManifest.xml'),'--java',gen,'--extra-packages',pkgs,'--auto-add-overlay','-A',P(ROOT,'app/assets'),'-0','pack','-o',base,*flats)
    bc=fresh(P(W,'boot')); xz=P(ROOT,'app/libs/xz.jar')
    run(P(JH,'bin/javac'),'-nowarn','-Xlint:-options','-source','8','-target','8','-bootclasspath',JAR+':'+P(BT,'core-lambda-stubs.jar'),'-cp',xz,'-d',bc,*srcs('boot'),*glob.glob(P(gen,'**/*.java'),recursive=True))
    run(P(JH,'bin/jar'),'cf',P(W,'boot.jar'),'-C',bc,'.')
    bd=fresh(P(W,'bootdex')); run(P(JH,'bin/java'),'-cp',P(BT,'lib/d8.jar'),'com.android.tools.r8.D8','--release','--min-api',minsdk,'--lib',JAR,'--output',bd,P(W,'boot.jar'),xz)
    with ThreadPoolExecutor(3) as ex: built=list(ex.map(lambda i:engine(i[0],i[1],eng,gen),ENGINES.items()))
    print(f'compiled {time.time()-t0:.0f}s',flush=True)
    with ProcessPoolExecutor(6) as ex: packed={e:list(ex.map(pack,jobs)) for e,c,jobs in built}
    print(f'packed {time.time()-t0:.0f}s',flush=True)
    raw=P(W,'raw.apk'); shutil.copy(base,raw)
    with zipfile.ZipFile(raw,'a') as z:
        z.write(P(bd,'classes.dex'),'classes.dex',zipfile.ZIP_DEFLATED)
        abis=sorted({a for c in ENGINES.values() for a in c['abis']})
        for a in abis: # a tiny library per ABI makes Android pick the right process architecture (x86 on x86_64)
            src=next(P(eng,e,'jni',a,'liblgpllibs.so') for e,c in ENGINES.items() if a in c['abis'])
            z.write(src,f'lib/{a}/libfirekat.so',zipfile.ZIP_DEFLATED)
        for e,c,jobs in built:
            names=['common']+c['abis']; meta={'gecko':c['gecko'],'minSdk':c['minSdk'],'abis':' '.join(c['abis']),'build':hashlib.sha256(''.join(k for k,_,_ in packed[e]).encode()).hexdigest()[:12]}
            for n,j,(k,size,comp) in zip(names,jobs,packed[e]):
                meta['size.'+n]=size; z.write(j[0],f'assets/engines/{e}/{n}.pack',zipfile.ZIP_STORED); print(f'  {e}/{n}: {size>>20} MB -> {comp>>20} MB')
            z.writestr(f'assets/engines/{e}/meta.properties',''.join(f'{k}={v}\n' for k,v in meta.items()))
    al=P(W,'aligned.apk'); run(P(BT,'zipalign'),'-f','4',raw,al)
    ks=P(ROOT,'keys/firekat.jks')
    if not os.path.exists(ks):
        os.makedirs(P(ROOT,'keys'),exist_ok=True); pw=os.urandom(12).hex(); open(P(ROOT,'keys/password'),'w').write(pw); os.chmod(P(ROOT,'keys/password'),0o600)
        run(P(JH,'bin/keytool'),'-genkeypair','-keystore',ks,'-storetype','JKS','-alias','firekat','-keyalg','RSA','-keysize','2048','-sigalg','SHA1withRSA','-validity','12000','-storepass',pw,'-keypass',pw,'-dname','CN=FireKat')
    run(P(BT,'apksigner'),'sign','--ks',ks,'--ks-pass','file:'+P(ROOT,'keys/password'),'--min-sdk-version',minsdk,'--v1-signing-enabled','true','--v2-signing-enabled','true','--out',o.out,al)
    print(f'{o.out}: {os.path.getsize(o.out)>>20} MB in {time.time()-t0:.0f}s')
if __name__=='__main__': main()
