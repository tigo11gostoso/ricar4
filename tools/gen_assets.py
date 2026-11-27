#!/usr/bin/env python3
"""Gera a textura do carro, o ícone do item e o CarModel.java (mantém UVs e modelo sempre coerentes).
Uso: python3 tools/gen_assets.py   (precisa de Pillow)"""
import random, os
from PIL import Image, ImageDraw, ImageOps, ImageFilter

ROOT = os.path.join(os.path.dirname(__file__), '..')
TEX = os.path.join(ROOT, 'src/main/resources/assets/rlcars/textures/')
JAVA = os.path.join(ROOT, 'src/main/java/com/rlcars/client/CarModel.java')

BLUE=(28,98,222); BLUE_D=(18,66,170); BLUE_L=(70,140,255); ORANGE=(255,142,12); ORANGE_D=(200,100,0)
WHITE=(240,244,250); BLACK=(20,20,24); TIRE=(34,34,38); METAL=(58,60,68); GRAY=(176,182,194); GRAY_D=(110,116,128)
GLASS=(26,40,66); GLASS_L=(78,112,160); RED=(226,32,32); RED_D=(130,14,14); LAMP=(255,248,190); YEL=(255,196,20)

# (nome, x, y, z, w, h, d)  -- px (1/16 bloco); frente = +Z, cima = +Y, esquerda = +X
PARTS = {
 'chassis': (-12,-2,-19, 24,4,38), 'nose': (-11,2,6, 22,2,13), 'deck': (-11,2,-19, 22,2,11),
 'cabin': (-9,2,-8, 18,5,14), 'roof': (-8,7,-6, 16,1,10), 'wing': (-12,7,-22, 24,1,6),
 'post': (-8,4,-20, 2,3,2), 'splitter': (-12,-2,19, 24,1,2), 'exhaust': (-6,-1,-21, 3,2,2), 'mirror': (-12,4,3, 2,1,2),
 'tire_f': (11,-5.4,12.4, 3,8,8), 'tire_r': (11,-5.4,-15.3, 3,9,9),
 'rim_f': (14,-3.9,13.9, 1,5,5), 'rim_r': (14,-3.9,-13.8, 1,6,6),
}
# instâncias a desenhar (nome, parte-de-UV, x,y,z) ; espelhos tratados abaixo
def boxes():
    out=[]
    def add(n, part, x=None, y=None, z=None, w=None, h=None, d=None):
        px,py,pz,pw,ph,pd = PARTS[part]
        out.append((n, part, px if x is None else x, py if y is None else y, pz if z is None else z, pw, ph, pd))
    for p in ('chassis','nose','deck','cabin','roof','wing','splitter'): add(p,p)
    add('post_l','post', x=6); add('post_r','post', x=-8)
    add('exhaust_l','exhaust', x=3); add('exhaust_r','exhaust', x=-6)
    add('mirror_l','mirror', x=10); add('mirror_r','mirror', x=-12)
    add('wfl','tire_f'); add('wfr','tire_f', x=-14); add('wrl','tire_r'); add('wrr','tire_r', x=-14)
    add('rfl','rim_f'); add('rfr','rim_f', x=-15); add('rrl','rim_r'); add('rrr','rim_r', x=-15)
    return out

random.seed(7)
def solid(w,h,c): return Image.new('RGBA',(w,h),c+(255,))

def paint_part(name, w, h, d):
    """Devolve dict de faces já na orientação 'vista de fora' (cima = cima). side: frente à esquerda."""
    F={}
    if name=='chassis':
        top=solid(w,d,BLUE); t=ImageDraw.Draw(top)
        t.rectangle([w//2-2,0,w//2+1,d],fill=ORANGE); t.rectangle([w//2-3,0,w//2-3,d],fill=WHITE); t.rectangle([w//2+2,0,w//2+2,d],fill=WHITE)
        t.rectangle([0,0,1,d],fill=BLUE_D); t.rectangle([w-2,0,w-1,d],fill=BLUE_D)
        F['top']=top; F['bottom']=solid(w,d,METAL)
        side=solid(d,h,BLUE); s=ImageDraw.Draw(side)
        s.rectangle([0,0,d,0],fill=BLUE_L); s.rectangle([2,1,d-3,2],fill=ORANGE); s.rectangle([2,3,d-3,3],fill=BLUE_D)
        for x0 in (1,d-11):                                  # sombra dos cavados das rodas
            s.rectangle([x0,0,x0+9,h],fill=BLUE_D)
        F['side']=side
        front=solid(w,h,BLUE_D); f=ImageDraw.Draw(front)
        f.rectangle([8,1,w-9,2],fill=BLACK)                  # grelha
        for x0 in (1,w-6): f.rectangle([x0,1,x0+4,2],fill=LAMP); f.rectangle([x0,3,x0+4,3],fill=YEL)
        F['front']=front
        rear=solid(w,h,BLUE_D); r=ImageDraw.Draw(rear)
        for x0 in (1,w-8): r.rectangle([x0,1,x0+6,2],fill=RED); r.rectangle([x0,3,x0+6,3],fill=RED_D)
        r.rectangle([9,1,w-10,2],fill=METAL)
        F['rear']=rear
    elif name=='nose':
        top=solid(w,d,BLUE); t=ImageDraw.Draw(top)
        t.rectangle([w//2-2,0,w//2+1,d],fill=ORANGE)
        for i in range(3): t.rectangle([3,3+i*3,6,3+i*3],fill=BLUE_D); t.rectangle([w-7,3+i*3,w-4,3+i*3],fill=BLUE_D)
        F['top']=top; F['bottom']=solid(w,d,METAL); F['side']=solid(d,h,BLUE); 
        fr=solid(w,h,BLUE_D); ImageDraw.Draw(fr).rectangle([0,0,w,h],fill=BLUE); F['front']=fr; F['rear']=solid(w,h,BLUE)
    elif name=='deck':
        top=solid(w,d,BLUE); t=ImageDraw.Draw(top); t.rectangle([w//2-2,0,w//2+1,d],fill=ORANGE)
        F['top']=top; F['bottom']=solid(w,d,METAL); F['side']=solid(d,h,BLUE); F['front']=solid(w,h,BLUE); F['rear']=solid(w,h,BLUE_D)
    elif name=='cabin':
        top=solid(w,d,BLUE); F['top']=top; F['bottom']=solid(w,d,METAL)
        side=solid(d,h,BLUE); s=ImageDraw.Draw(side)
        s.rectangle([2,1,d-3,h-2],fill=GLASS); s.rectangle([3,1,d-4,1],fill=GLASS_L); s.rectangle([d//2,1,d//2,h-2],fill=BLUE)   # montante central
        F['side']=side
        for k in ('front','rear'):
            g=solid(w,h,BLUE); gd=ImageDraw.Draw(g); gd.rectangle([1,1,w-2,h-2],fill=GLASS); gd.rectangle([2,1,w-8,1],fill=GLASS_L); F[k]=g
    elif name=='roof':
        top=solid(w,d,BLUE_L); t=ImageDraw.Draw(top); t.rectangle([w//2-1,0,w//2,d],fill=WHITE)
        F['top']=top; F['bottom']=solid(w,d,BLUE_D); F['side']=solid(d,h,BLUE); F['front']=solid(w,h,BLUE); F['rear']=solid(w,h,BLUE)
    elif name=='wing':
        top=solid(w,d,ORANGE); t=ImageDraw.Draw(top); t.rectangle([0,0,w,0],fill=ORANGE_D); t.rectangle([0,d-1,w,d],fill=ORANGE_D); t.rectangle([w//2-1,0,w//2,d],fill=WHITE)
        F['top']=top; F['bottom']=solid(w,d,ORANGE_D); F['side']=solid(d,h,ORANGE_D); F['front']=solid(w,h,ORANGE_D); F['rear']=solid(w,h,ORANGE)
    elif name=='post':
        for k in ('top','bottom'): F[k]=solid(w,d,METAL)
        F['side']=solid(d,h,METAL); F['front']=solid(w,h,METAL); F['rear']=solid(w,h,METAL)
    elif name=='splitter':
        for k in ('top','bottom'): F[k]=solid(w,d,BLACK)
        F['side']=solid(d,h,BLACK); F['front']=solid(w,h,METAL); F['rear']=solid(w,h,BLACK)
    elif name=='exhaust':
        for k in ('top','bottom'): F[k]=solid(w,d,METAL)
        F['side']=solid(d,h,METAL); F['front']=solid(w,h,METAL)
        r=solid(w,h,GRAY_D); ImageDraw.Draw(r).rectangle([1,0,w-2,h-1],fill=BLACK); F['rear']=r
    elif name=='mirror':
        for k in ('top','bottom'): F[k]=solid(w,d,BLUE_D)
        F['side']=solid(d,h,BLUE_D); F['front']=solid(w,h,BLUE_D); F['rear']=solid(w,h,GLASS_L)
    elif name in ('tire_f','tire_r'):
        for k in ('top','bottom'):
            im=solid(w,d,TIRE); i=ImageDraw.Draw(im)
            for y in range(0,d,2): i.line([0,y,w,y],fill=BLACK)      # piso
            F[k]=im
        sd=solid(d,h,TIRE); F['side']=sd; F['front']=solid(w,h,TIRE); F['rear']=solid(w,h,TIRE)
    elif name in ('rim_f','rim_r'):
        for k in ('top','bottom','front','rear'): F[k]=solid(max(w,1),max(d if k in('top','bottom') else h,1),GRAY_D)
        sd=solid(d,h,GRAY); i=ImageDraw.Draw(sd)
        cx,cy=(d-1)/2,(h-1)/2
        i.line([0,cy,d,cy],fill=GRAY_D); i.line([cx,0,cx,h],fill=GRAY_D)   # raios
        i.rectangle([int(cx),int(cy),int(cx)+(1 if d%2==0 else 0),int(cy)+(1 if h%2==0 else 0)],fill=ORANGE)  # cubo
        F['side']=sd
    return F

def noise(img, amp=6):
    px=img.load()
    for y in range(img.height):
        for x in range(img.width):
            r,g,b,a=px[x,y]
            if a:
                n=random.randint(-amp,amp); px[x,y]=(max(0,min(255,r+n)),max(0,min(255,g+n)),max(0,min(255,b+n)),a)
    return img

def build():
    uv_parts=list(PARTS.keys())
    # layout vertical: cada parte ocupa 2*(d+w) x (d+h)
    cur=0; offs={}
    for n in uv_parts:
        x,y,z,w,h,d=PARTS[n]; w_,h_,d_=int(round(w)),int(round(h)),int(round(d))
        offs[n]=(0,cur); cur+=d_+h_+1
    H=((cur+15)//16)*16
    tex=Image.new('RGBA',(128,H),(0,0,0,0))
    for n in uv_parts:
        x,y,z,w,h,d=PARTS[n]; w,h,d=int(round(w)),int(round(h)),int(round(d)); u,v=offs[n]
        base = n
        F=paint_part(base,w,h,d)
        def put(img,box,flipv=False,fliph=False):
            im=img
            if flipv: im=ImageOps.flip(im)
            if fliph: im=ImageOps.mirror(im)
            im=im.resize((box[2],box[3]),Image.NEAREST); tex.paste(im,(box[0],box[1]))
        put(F['bottom'],(u+d,v,w,d)); put(F['top'],(u+d+w,v,w,d))
        put(F['side'],(u,v+d,d,h),flipv=True)                        # oeste (frente à esquerda)
        put(F['side'],(u+d+w,v+d,d,h),flipv=True,fliph=True)         # este (espelhado)
        put(F['rear'],(u+d,v+d,w,h),flipv=True); put(F['front'],(u+2*d+w,v+d,w,h),flipv=True)
    noise(tex,5)
    os.makedirs(TEX+'entity',exist_ok=True); tex.save(TEX+'entity/rocket_car.png')
    return offs,H

def java(offs,H):
    L=[]
    for (n,part,x,y,z,w,h,d) in boxes():
        u,v=offs[part]
        L.append(f'        root.addOrReplaceChild("{n}", CubeListBuilder.create().texOffs({u}, {v}).addBox({x}f, {y}f, {z}f, {w}f, {h}f, {d}f), PartPose.ZERO);')
    src=f'''package com.rlcars.client;

import com.rlcars.RLCarsMod;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

/**
 * GERADO por tools/gen_assets.py (não editar à mão: muda o script e volta a correr).
 * Carro estilo Octane centrado no centro de massa. Eixos do modelo = eixos do mundo com o carro virado
 * para +Z (frente), +Y cima, +X esquerda. Unidades: píxeis (1/16 de bloco).
 */
public final class CarModel {{
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(RLCarsMod.id("rocket_car"), "main");

    public static LayerDefinition createBodyLayer() {{
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
{chr(10).join(L)}
        return LayerDefinition.create(mesh, 128, {H});
    }}
}}
'''
    open(JAVA,'w').write(src)

def icon():
    # ícone 16x16 (vista lateral)
    pix={}
    def rect(x1,y1,x2,y2,c):
        for y in range(y1,y2+1):
            for x in range(x1,x2+1): pix[(x,y)]=c
    rect(1,7,14,10,BLUE); rect(2,6,13,6,BLUE_L); rect(5,3,10,6,BLUE); rect(6,4,9,5,GLASS); rect(7,4,7,5,GLASS_L)
    rect(2,8,13,8,ORANGE); rect(1,5,3,5,ORANGE); rect(1,4,1,4,ORANGE_D)    # spoiler
    rect(14,8,14,9,LAMP); rect(1,8,1,9,RED)
    for cx in (4,11): rect(cx-1,10,cx+1,13,BLACK); pix[(cx,11)]=GRAY; pix[(cx,12)]=GRAY
    out=Image.new('RGBA',(16,16),(0,0,0,0)); px=out.load()
    for (x,y),c in pix.items(): px[x,y]=c+(255,)
    # contorno escuro
    outl=out.copy(); op=outl.load()
    for y in range(16):
        for x in range(16):
            if px[x,y][3]==0:
                for dx,dy in ((1,0),(-1,0),(0,1),(0,-1)):
                    nx,ny=x+dx,y+dy
                    if 0<=nx<16 and 0<=ny<16 and px[nx,ny][3]: op[x,y]=(10,10,14,255); break
    os.makedirs(TEX+'item',exist_ok=True); outl.save(TEX+'item/rocket_car.png')

if __name__=='__main__':
    offs,H=build(); java(offs,H); icon(); print('textura 128x%d, %d caixas'%(H,len(boxes())))
