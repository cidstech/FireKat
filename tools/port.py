#!/usr/bin/env python3
"""Lays out the p162 engine: native half from Basket5125's release APK, the rest from Mozilla's 162.0.2 AAR.
usage: port.py PORT.apk UNPACKED_AAR DEPS UBO OUTDIR"""
import hashlib,os,shutil,sys,zipfile
SHA='9a723a82d7932047dd2b5ff260a26f6c41d40f6517c07ff918741c246c167d99' # v1.0-beta.3
apk,aar,deps,ubo,out=map(os.path.abspath,sys.argv[1:])
if hashlib.sha256(open(apk,'rb').read()).hexdigest()!=SHA: sys.exit('port APK: checksum mismatch')
shutil.rmtree(out,ignore_errors=True); os.makedirs(out+'/jni/armeabi-v7a'); os.makedirs(out+'/assets')
z=zipfile.ZipFile(apk)
for n in z.namelist():
    if n.startswith('lib/armeabi-v7a/') and n.endswith('.so'): dst='jni/armeabi-v7a/'+os.path.basename(n)
    elif n=='assets/omni.ja': dst=n
    else: continue
    open(f'{out}/{dst}','wb').write(z.read(n)); print(dst,z.getinfo(n).file_size)
for n in ('classes.jar','AndroidManifest.xml','res'): os.symlink(f'{aar}/{n}',f'{out}/{n}')
os.symlink(deps,out+'/deps'); os.symlink(ubo,out+'/ubo')
