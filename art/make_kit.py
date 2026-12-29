#!/usr/bin/env python3
"""FireKat's Kit: Mozilla's Kit (MPL-2.0) re-themed for the KitKat/Holo era.
One outfit for every pose; see P below.
Reads upstream/*.svg, writes kit/*.svg."""
import re,colorsys,pathlib
H=pathlib.Path(__file__).parent; (H/'kit').mkdir(exist_ok=True)
CH=['#2B1410','#4A251A','#6B3A26','#8A5236']          # dark -> light chocolate
def hexrgb(h):
    h=h[1:]; h=''.join(c*2 for c in h) if len(h)==3 else h
    return [int(h[i:i+2],16)/255 for i in(0,2,4)]
def lerp(a,b,t): 
    a,b=hexrgb(a),hexrgb(b); return '#%02X%02X%02X'%tuple(round(255*(x+(y-x)*t)) for x,y in zip(a,b))
def recolor(c):
    r,g,b=hexrgb(c); h,l,s=colorsys.rgb_to_hls(r,g,b); d=h*360
    if s<.15: return c
    if l<.16: return '#0A2530' if d>200 and d<250 else CH[0]          # ink / darkest leg
    if 200<=d<300: return lerp('#0E6C92','#5CCBF2',min(1,max(0,(l-.3)/.4)))  # purple/blue -> Holo blue
    if d>=300 or d<8:                                                 # magenta / crimson
        if l>.55 or (l>.5 and s>.9): return '#D9481C'                 # body underside -> burnt orange
        return lerp(CH[1],CH[3],min(1,max(0,(l-.17)/.3)))
    return c
def antenna(x,y,ang,L,w):
    return (f'<g transform="translate({x} {y}) rotate({ang})"><path d="M0 {w} V{-L}" stroke="#7FA313" stroke-width="{w}" stroke-linecap="round"/>'
            f'<circle cy="{-L}" r="{w*1.25}" fill="#A4C639"/><circle cx="{-w*.35}" cy="{-L-w*.4}" r="{w*.4}" fill="#DDF09A"/></g>')
def dip(path,cid,x,y,ang,depth,half):
    """Melted-chocolate dip at a tip (x,y) pointing along ang, kept inside the given outline."""
    n=5; st=2*half/n; w=''.join(f'q{-st/2:.2f} {depth*(.34 if i%2 else -.2):.2f} {-st:.2f} 0' for i in range(n))
    return (f'<clipPath id="{cid}"><path d="{path}"/></clipPath><g clip-path="url(#{cid})"><g transform="translate({x} {y}) rotate({ang})">'
            f'<path d="M{-half} {-depth}H{half}V{depth}{w}Z" fill="url(#choc)"/>'
            f'<path d="M{-depth*.17:.2f} {depth*.2:.2f}q{-depth*.16:.2f} {depth*.22:.2f} {-depth*.17:.2f} {depth*.5:.2f}" fill="none" stroke="#C58F6E" stroke-opacity=".75" stroke-width="{depth*.09:.2f}" stroke-linecap="round"/></g></g>')
def droid(x,y,r,ang=0,ink='#8AAD1F'):
    """The robot's head, as a white badge."""
    return (f'<g transform="translate({x} {y}) rotate({ang}) scale({r})"><path d="M-1 .5A1 1 0 0 1 1 .5Z" fill="#fff"/><path d="M-.5 -.3-.74 -.72M.5 -.3.74 -.72" fill="none" stroke="#fff" stroke-width=".13" stroke-linecap="round"/>'
            f'<circle cx="-.42" cy=".06" r=".12" fill="{ink}"/><circle cx=".42" cy=".06" r=".12" fill="{ink}"/></g>')
def collar(path,x,y,w,ang,r):
    """Android-green collar with a robot tag; w is half the neck's width (the body outline trims the ends), r the tag's radius."""
    b='M-1.1 -.2Q0 .2 1.1 -.2'
    return (f'<clipPath id="neck"><path d="{path}"/></clipPath><g clip-path="url(#neck)" fill="none"><g transform="translate({x} {y}) rotate({ang}) scale({w})">'
            f'<path d="{b}" transform="translate(0 .06)" stroke="#5B2A10" stroke-opacity=".3" stroke-width=".24"/><path d="{b}" stroke="#8AAD1F" stroke-width=".24"/><path d="{b}" transform="translate(0 -.04)" stroke="#B4D64A" stroke-width=".12"/></g></g>'
            +('' if not r else f'<g transform="translate({x} {y}) rotate({ang}) translate(0 {r*.95:.2f})"><circle cy="{r*.12:.2f}" r="{r}" fill="#5B2A10" fill-opacity=".3"/><circle r="{r}" fill="#6C8C12"/><circle r="{r*.88:.2f}" fill="url(#cloth)"/>{droid(0,r*.14,r*.56)}</g>'))
CHOC=(f'<linearGradient id="choc" x1="0" y1="0" x2="0" y2="1"><stop stop-color="{CH[3]}"/><stop offset=".5" stop-color="{CH[2]}"/><stop offset="1" stop-color="{CH[1]}"/></linearGradient>'
      '<linearGradient id="cloth" x1="0" y1="0" x2="0" y2="1"><stop stop-color="#B4D64A"/><stop offset="1" stop-color="#8FB322"/></linearGradient>')
# Every pose wears the same outfit: chocolate ears, paws and tail tip, Holo-blue eyes, antennae, green collar.
# pose -> output, viewBox, dips [(path index, x, y, angle, depth, half width)], antennae [(x, y, angle, length, width)],
#         collar (outline path, x, y, half width, angle, tag radius, path to draw after or None for on top), extra
P={
 'kit-peek':('kit_peek','-4 -14 107 122',[(0,26,4.5,-8,17,22),(0,63,0,8,17,22)],[(44,27,-9,31,2.6),(53,27,9,31,2.6)],(3,49,84,31,0,10.5,None),''),
 'mozac_error_kit_head_tilt':('kit_sit','18 -6 144 168',[(9,51,10,8,12,14),(9,29,24.5,-28,10,11),(1,130,46,6,17,22)],[(42,34,-33,23,2),(48,31,-14,24,2)],(0,62,77,22,0,7.2,None),''),
 'mozac_error_kit_plug':('kit_plug','10 -14 196 180',[(9,97,10,-4,12,13),(9,73,20,-22,10,10),(5,47,44,-12,17,20)],[(84,33,-28,22,2),(90,31,-9,23,2)],(8,104,77,22,0,7.2,None),''),
 'br-kit-with-heart':('kit_heart','-1 -17 79 99',[(10,51.5,0,10,7,8),(10,65,4.6,16,6,6.5),(0,15.5,12.5,-20,9,12)],[(53.5,12,4,14,1.2),(57.5,13,22,14,1.2)],None,droid(56.5,44,6.6,17,'#1D86B0')),
 'kit-pbw':('kit_private','0 -10 61 114',[(0,20,0,-3,10,11),(0,42,0,3,10,11),(4,14,85,0,40,40)],[(27.5,16,-9,20,1.7),(33.5,16,9,20,1.7)],(1,30.5,49,18,0,6.2,None),''),
 'kit-meditating':('kit_meditate','27 -10 60 67',[(0,47,.2,-3,8,8.5),(0,65,.2,3,8,8.5)],[(54,13,-10,17,1.4),(58.6,13,10,17,1.4)],(1,56.3,40.5,14,0,0,9),''),
}
for src,(out,vb,dips,ants,scarf,extra) in P.items():
    s=(H/'upstream'/f'{src}.svg').read_text()
    paths=re.findall(r'<path\b[^>]*?\bd="([^"]+)"',s)
    s=re.sub(r'(?<=")#[0-9A-Fa-f]{3,6}(?=")',lambda m:recolor(m.group(0)),s)
    s=re.sub(r'<!--.*?-->','',s,flags=re.S).strip()
    if vb:
        if 'viewBox=' not in s[:s.index('>')]: s=s.replace('<svg','<svg viewBox=""',1)
        s=re.sub(r'viewBox="[^"]*"',f'viewBox="{vb}"',s,1); w,h=vb.split()[2:]
        s=re.sub(r'(<svg[^>]*?)\bwidth="[^"]*"',rf'\1width="{w}"',s,1); s=re.sub(r'(<svg[^>]*?)\bheight="[^"]*"',rf'\1height="{h}"',s,1)
        s=re.sub(r'<g clip-path="url\(#a\)">','<g>',s,1)
    # antennae go behind the head: insert right after <svg>
    s=re.sub(r'(<svg[^>]*>)',lambda m:m.group(1)+f'<defs>{CHOC}</defs>'+''.join(antenna(*a) for a in ants),s,1)
    def after(i,x): # draw x straight after path i
        global s
        k=s.index('d="'+paths[i]+'"'); e=s.index('>',k)+1; s=s[:e]+x+s[e:]
    if scarf:
        c=collar(paths[scarf[0]],*scarf[1:6])
        if scarf[6] is None: s=s.replace('</svg>',c+'</svg>')
        else: after(scarf[6],c)
    s=s.replace('</svg>',''.join(dip(paths[pi],f'dip{i}',*d) for i,(pi,*d) in enumerate(dips))+extra+'</svg>')
    (H/'kit'/f'{out}.svg').write_text('<!-- FireKat Kit. Derived from Mozilla Firefox "'+src+'.svg". MPL-2.0: http://mozilla.org/MPL/2.0/ -->\n'+s)

# ---- launcher icon: Kit bursting out of a torn Holo-blue candy wrapper ----
kit=(H/'kit'/'kit_peek.svg').read_text(); kit=kit[kit.index('<svg'):]
kit=re.sub(r'<svg[^>]*>','<svg x="78" y="6" width="356" height="412" viewBox="-4 -14 107 124" fill="none">',kit,1)
def zig(y,amp,n=11,x0=66,x1=446):
    st=(x1-x0)/n; return ''.join(f'L{x0+st*(i+.5):.0f} {y-amp*(1 if i%2 else .55):.0f}L{x0+st*(i+1):.0f} {y:.0f}' for i in range(n))
crimp=''.join(f'<path d="M{x} 462V500" stroke="#0B5E80" stroke-opacity=".45" stroke-width="4"/>' for x in range(76,444,14))
W=f'M66 292{zig(292,30)}L436 462H76Z'
icon=f'''<!-- FireKat icon. Kit derived from Mozilla Firefox art. MPL-2.0: http://mozilla.org/MPL/2.0/ -->
<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512" fill="none"><defs>
<linearGradient id="w" x1="66" y1="0" x2="446" y2="0" gradientUnits="userSpaceOnUse"><stop stop-color="#0A6D96"/><stop offset=".14" stop-color="#33B5E5"/><stop offset=".3" stop-color="#8FDDF8"/><stop offset=".42" stop-color="#33B5E5"/><stop offset=".8" stop-color="#1495C6"/><stop offset="1" stop-color="#075373"/></linearGradient>
<linearGradient id="f" x1="60" y1="0" x2="452" y2="60" gradientUnits="userSpaceOnUse"><stop stop-color="#A9B1B8"/><stop offset=".25" stop-color="#FFFFFF"/><stop offset=".45" stop-color="#BCC5CC"/><stop offset=".7" stop-color="#F5F8FA"/><stop offset="1" stop-color="#8E979E"/></linearGradient>
<linearGradient id="sh" x1="0" y1="290" x2="0" y2="345" gradientUnits="userSpaceOnUse"><stop stop-color="#04303F" stop-opacity=".45"/><stop offset="1" stop-color="#04303F" stop-opacity="0"/></linearGradient>
<clipPath id="wc"><path d="{W}"/></clipPath></defs>
<ellipse cx="256" cy="498" rx="196" ry="11" fill="#000" fill-opacity=".28"/>
<path d="M58 300{zig(268,34,9,58,454)}L446 330H66Z" fill="#7C868D"/>
{kit}
<path d="M58 300{zig(300,44,9,58,454)}L440 380H72Z" fill="url(#f)"/>
<path d="{W}" fill="url(#w)"/><path d="{W}" fill="url(#sh)"/>
<g clip-path="url(#wc)" stroke="#fff" stroke-opacity=".9" stroke-width="9"><circle cx="256" cy="391" r="56"/><ellipse cx="256" cy="391" rx="24" ry="56"/><path d="M200 391H312M209 363H303M209 419H303"/></g>
<path d="M76 460H436L446 500L432 494L418 502L404 494L390 502L376 494L362 502L348 494L334 502L320 494L306 502L292 494L278 502L264 494L250 502L236 494L222 502L208 494L194 502L180 494L166 502L152 494L138 502L124 494L110 502L96 494L82 502L66 498Z" fill="url(#w)"/>{crimp}
</svg>'''
(H/'kit'/'icon.svg').write_text(icon)
