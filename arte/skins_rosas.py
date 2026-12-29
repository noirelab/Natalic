# Gera uma skin rosa em app/build/skins. Uso: python skins_rosas.py "Rosa Clarinho" | "Rosa Médio" | "Pink Forte"
# Precisa de rsvg-convert, Pillow e da fonte Figtree. O SHA-256 do arquivo final vai em SKINS_EMBUTIDAS.
import json,os,subprocess,zipfile,sys
RAIZ=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
O=RAIZ+'/app/build/skins/out/'
B='#FFFFFF'
# nome: corpo, borda, claro, letra, sombra, botão apertado, rótulo no corpo, detalhe do laço, coração do direcional
CORES={
 'Rosa Clarinho':('#FFC4DC','#F7A3C6','#FFDCEA','#B8326F','#F093BA','#E2699F','#B8326F','#FFEAF3','#F7A3C6'),
 'Rosa Médio':('#FF8DBD','#F26BA4','#FFB0D1','#A81D5E','#E0588F','#C93A7C','#7D0F42','#FFE6F0','#FF8DBD'),
 'Pink Forte':('#FF4F9A','#E23A82','#FF7DB5','#B3145C','#D42C74','#B3145C','#FFFFFF','#FFE3EF','#FF4F9A'),
}
NOME=sys.argv[1]; ID={'Rosa Clarinho':'clarinho','Rosa Médio':'medio','Pink Forte':'forte'}[NOME]
O+=ID+'/'; os.makedirs(O,exist_ok=True)
P,PE,PC,T,S,AP,RO,LA,CO=CORES[NOME]
F='font-family="Figtree" font-weight="800" text-anchor="middle"'
def svg(w,h,c): return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">{c}</svg>'
def grava(n,w,h,c):
    open(O+n+'.svg','w').write(svg(w,h,c)); subprocess.run(['rsvg-convert','-f','pdf','-o',O+n+'.pdf',O+n+'.svg'],check=True)
def rr(x,y,w,h,r): return f'M{x+r} {y}h{w-2*r}a{r} {r} 0 0 1 {r} {r}v{h-2*r}a{r} {r} 0 0 1 {-r} {r}h{-(w-2*r)}a{r} {r} 0 0 1 {-r} {-r}v{-(h-2*r)}a{r} {r} 0 0 1 {r} {-r}z'
def cor(cx,cy,s,f): # coração de largura s
    k=s/24; return f'<path transform="translate({cx-12*k} {cy-11.5*k}) scale({k})" fill="{f}" d="M12 21C5 15.500 2 12 2 8a5.500 5.500 0 0 1 10-3.200A5.500 5.500 0 0 1 22 8c0 4-3 7.500-10 13z"/>'
def laco(cx,cy,k):
    lado='M4 0C10-15 28-20 36-14C41-9 41 9 36 14C28 20 10 15 4 0z'; fita='M2 4C8 14 12 22 22 30L26 20L33 21C24 14 16 8 8 2z'
    def um(e,dy,c,d): return f'<g transform="translate({cx} {cy+dy}) scale({e*k} {k})"><path fill="{c}" d="{d}"/></g>'
    s=''.join(um(e,2.5,S,fita)+um(e,2.5,S,lado) for e in(1,-1))
    s+=''.join(um(e,0,LA,fita)+um(e,0,B,lado)+f'<g transform="translate({cx} {cy}) scale({e*k} {k})"><path fill="none" stroke="#FFB3D3" stroke-width="2" stroke-linecap="round" d="M12-2C18-7 24-9 29-8M12 2C18 6 24 8 29 7"/></g>' for e in(1,-1))
    return s+f'<rect x="{cx-7*k}" y="{cy-8*k}" width="{14*k}" height="{16*k}" rx="{5*k}" fill="{B}" stroke="#FFB3D3" stroke-width="{1.500*k}"/>'
def fundo(n,w,h,telas,extra,rotulos):
    furos=''.join(rr(*t,3) for t in telas); x0=min(t[0] for t in telas)-6; y0=min(t[1] for t in telas)-6
    x1=max(t[0]+t[2] for t in telas)+6; y1=max(t[1]+t[3] for t in telas)+6
    c=f'<path fill="{PE}" fill-rule="evenodd" d="{rr(0,0,w,h,42)}{furos}"/><path fill="{P}" fill-rule="evenodd" d="{rr(3,3,w-6,h-6,39)}{furos}"/>'
    c+=f'<path fill="{S}" fill-rule="evenodd" d="{rr(x0,y0+3,x1-x0,y1-y0,14)}{furos}"/><path fill="{B}" fill-rule="evenodd" d="{rr(x0,y0,x1-x0,y1-y0,14)}{furos}"/>'
    c+=extra+''.join(f'<text x="{x}" y="{y}" {F} font-size="11" letter-spacing=".6" fill="{RO}">{t}</text>' for x,y,t in rotulos)
    grava(n,w,h,c)
def par(n,w,h,desenha):
    grava(n,w,h,desenha(0,B,T)); grava(n+'_ap',w,h,desenha(2,AP,B))
def redondo(l):
    return lambda d,f,t: (f'<circle cx="28" cy="30" r="26" fill="{S}"/>' if not d else '')+f'<circle cx="28" cy="{27+d}" r="26" fill="{f}"/><text x="28" y="{35.500+d}" {F} font-size="24" fill="{t}">{l}</text>'
for l in 'abxy': par(l,56,56,redondo(l.upper()))
for l in 'lr': par(l,96,36,lambda d,f,t,l=l: (f'<rect x="1" y="4" width="94" height="32" rx="16" fill="{S}"/>' if not d else '')+f'<rect x="1" y="{1+d}" width="94" height="32" rx="16" fill="{f}"/><text x="48" y="{23+d}" {F} font-size="17" fill="{t}">{l.upper()}</text>')
for l in 'lr': par(l+'_alto',70,96,lambda d,f,t,l=l: (f'<rect x="1" y="4" width="68" height="92" rx="20" fill="{S}"/>' if not d else '')+f'<rect x="1" y="{1+d}" width="68" height="92" rx="20" fill="{f}"/><text x="35" y="{54+d}" {F} font-size="22" fill="{t}">{l.upper()}</text>')
par('funcao',44,24,lambda d,f,t: (f'<rect x="1" y="4" width="42" height="20" rx="10" fill="{S}"/>' if not d else '')+f'<rect x="1" y="{1+d}" width="42" height="20" rx="10" fill="{f}"/>')
ICONES=dict(menu='<path d="M4 6h16M4 12h16M4 18h16"/>',
 acelerar='<path d="M13 19l8-7-8-7zM3 19l8-7-8-7z"/>',
 salvar='<path d="M19 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11l5 5v11a2 2 0 0 1-2 2zM17 21v-8H7v8M7 3v5h8"/>',
 carregar='<path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2zM12 17v-6M9 13.500l3-3 3 3"/>')
for n,ic in ICONES.items(): par(n,40,40,lambda d,f,t: (f'<circle cx="20" cy="22" r="18" fill="{S}"/>' if not d else '')+f'<circle cx="20" cy="{19+d}" r="18" fill="{f}"/><g transform="translate(10.400 {9.400+d}) scale(.8)" fill="none" stroke="{t}" stroke-width="2.600" stroke-linecap="round" stroke-linejoin="round">{ic}</g>')
cruz=lambda dy:f'M52 {2+dy}h36a12 12 0 0 1 12 12v24h24a14 14 0 0 1 14 14v32a14 14 0 0 1-14 14h-24v24a14 14 0 0 1-14 14h-32a14 14 0 0 1-14-14v-24h-24a14 14 0 0 1-14-14v-32a14 14 0 0 1 14-14h24v-24a12 12 0 0 1 12-12z'
seta=''.join(f'<path transform="rotate({a} 70 68)" fill="{T}" d="M70 14l8.500 12.500a1.500 1.500 0 0 1-1.200 2.300h-14.600a1.500 1.500 0 0 1-1.200-2.300z"/>' for a in(0,90,180,270))
grava('direcional',140,140,f'<path fill="{S}" d="{cruz(3)}"/><path fill="{B}" d="{cruz(0)}"/>{seta}{cor(70,68,26,CO)}')
def it(x,y,w,h,inp,img=None,e=6,ap=True):
    d=dict(frame=dict(x=x,y=y,width=w,height=h),inputs=inp,extendedEdges=dict(top=e,bottom=e,left=e,right=e))
    if img: d['asset']={'normal':img+'.pdf',**({'selected':img+'_ap.pdf'} if ap else {})}
    return d
DIR=dict(up='up',down='down',left='left',right='right')
def rep(w,h,n,ts,itens):
    t=ts[1]; scr=[dict(inputFrame=dict(x=0,y=192*i,width=256,height=192),outputFrame=dict(zip(('x','y','width','height'),q))) for i,q in enumerate(ts)]
    itens=itens+[dict(frame=dict(zip(('x','y','width','height'),t)),inputs=dict(x='touchScreenX',y='touchScreenY'))]
    return dict(assets=dict(resizable=n+'.pdf'),items=itens,mappingSize=dict(width=w,height=h),screens=scr,translucent=False)
tp=[(12,52,388,291),(12,349,388,291)]
fundo('retrato',412,893,tp,laco(206,672,.8)+cor(206,860,18,B),[(136,883,'SELECT'),(276,883,'START')])
ret=rep(412,893,'retrato',tp,[it(16,698,140,140,DIR,'direcional',10,False),it(340,740,56,56,['a'],'a'),it(287,791,56,56,['b'],'b'),it(287,689,56,56,['x'],'x'),it(234,740,56,56,['y'],'y'),
 it(16,652,96,36,['l'],'l',6),it(300,652,96,36,['r'],'r',6),it(114,848,44,24,['select'],'funcao'),it(254,848,44,24,['start'],'funcao'),
 it(34,3,40,40,['quickSave'],'salvar',4),it(82,3,40,40,['quickLoad'],'carregar',4),it(290,3,40,40,['toggleFastForward'],'acelerar',4),it(338,3,40,40,['menu'],'menu',4)])
tl=[(125,16,318,238),(449,16,318,238)]
fundo('paisagem',893,412,tl,laco(446,330,1.05),[(352,380,'SELECT'),(541,380,'START')])
pai=rep(893,412,'paisagem',tl,[it(30,268,132,132,DIR,'direcional',10,False),it(824,312,48,48,['a'],'a'),it(780,356,48,48,['b'],'b'),it(780,268,48,48,['x'],'x'),it(736,312,48,48,['y'],'y'),
 it(27,78,70,96,['l'],'l_alto',8),it(796,78,70,96,['r'],'r_alto',8),it(330,342,44,24,['select'],'funcao'),it(519,342,44,24,['start'],'funcao'),
 it(20,22,40,40,['quickSave'],'salvar',4),it(68,22,40,40,['quickLoad'],'carregar',4),it(785,22,40,40,['toggleFastForward'],'acelerar',4),it(833,22,40,40,['menu'],'menu',4)])
v=dict(portrait=ret,landscape=pai)
info=dict(name='Natalic '+NOME,identifier='io.github.noirelab.natalic.skin.'+ID,gameTypeIdentifier='public.aoshuang.game.ds',debug=False,representations=dict(iphone=dict(edgeToEdge=v,standard=v)))
z=zipfile.ZipFile(O+'../../Natalic-'+ID+'.manicskin','w',zipfile.ZIP_DEFLATED); z.writestr('info.json',json.dumps(info,indent=1))
usados={'retrato.pdf','paisagem.pdf'}|{i for r in v.values() for t in r['items'] for i in t.get('asset',{}).values()}
for n in sorted(usados): z.write(O+n,n)
z.close()
# prévia
from PIL import Image
import io
Q=Image.open(RAIZ+'/app/src/main/res/drawable-nodpi/previa_jogo.webp').convert('RGBA')
def png(n,w): return Image.open(io.BytesIO(subprocess.run(['rsvg-convert','-w',str(w),O+n+'.svg'],capture_output=True,check=True).stdout)).convert('RGBA')
for n,r in(('retrato',ret),('paisagem',pai)):
    k=2; m=r['mappingSize']; im=Image.new('RGBA',(m['width']*k,m['height']*k),'black')
    for i,s in enumerate(r['screens']):
        o=s['outputFrame']; im.paste(Q.crop((0,384*i,512,384*(i+1))).resize((o['width']*k,o['height']*k)),(o['x']*k,o['y']*k))
    im.alpha_composite(png(n,m['width']*k))
    for t in r['items']:
        if 'asset' in t: a=png(t['asset']['normal'][:-4],t['frame']['width']*k); im.alpha_composite(a,(t['frame']['x']*k,t['frame']['y']*k))
    im.convert('RGB').save(O+n+'.png')
