# four picture proposals, 1600 x 712 (the shape of the chat's preview box)
from PIL import Image, ImageDraw, ImageFont, ImageFilter
W,H=1600,712
R='/home/user/meteo-alarm-android/'
B=R+'assets/fonts/LiberationSans-Bold.ttf'; N=R+'assets/fonts/LiberationSans-Regular.ttf'
F=lambda s,b=True: ImageFont.truetype(B if b else N,s)
icon=Image.open(R+'res/drawable-xxxhdpi/ic_launcher.png').convert('RGBA')
def load(n):
    im=Image.open('/tmp/promo/%s.png'%n).convert('RGBA'); bg=Image.new('RGBA',im.size,(255,255,255,255)); bg.alpha_composite(im); return bg.convert('RGB')
main,quakes,parcels,trail=load('ro-main'),load('ro-quakes'),load('ro-parcels'),load('trail')
def card(page,shot,x,y,w,h,top=0,r=28,angle=0,shadow=True):
    s=shot.crop((0,top,1080,top+round(1080*h/w))).resize((w,h),Image.LANCZOS).convert('RGBA')
    m=Image.new('L',(w*4,h*4),0); ImageDraw.Draw(m).rounded_rectangle((0,0,w*4-1,h*4-1),r*4,fill=255); s.putalpha(m.resize((w,h),Image.LANCZOS))
    if angle: s=s.rotate(angle,Image.BICUBIC,expand=True); 
    cx,cy=x+w//2,y+h//2; x,y=cx-s.width//2,cy-s.height//2
    if shadow:
        sh=Image.new('RGBA',(W//4,H//4),(0,0,0,0)); a=s.getchannel('A').resize((s.width//4,s.height//4)).point(lambda v:v*110//255)
        sh.paste((0,0,0,255),(x//4,(y+14)//4),a); sh=sh.filter(ImageFilter.GaussianBlur(4)).resize((W,H),Image.BILINEAR); page.alpha_composite(sh)
    page.alpha_composite(s,(max(x,0),max(y,0)),(max(-x,0),max(-y,0)))
def mark(page,x,y,size,color,anchor_center=False):
    d=ImageDraw.Draw(page); f=F(size); ic=int(size*1.35); tw=d.textlength('Meteo Alarm',font=f)
    if anchor_center: x=int((W-ic-18-tw)/2)
    page.alpha_composite(icon.resize((ic,ic),Image.LANCZOS),(x,y))
    d.text((x+ic+18,y+ic//2),'Meteo Alarm',font=f,fill=color,anchor='lm')
def sample(page,fill=(255,255,255),ink=(30,30,30),y=H-50):
    d=ImageDraw.Draw(page); d.rounded_rectangle((W-142,y,W-14,y+38),19,fill=fill); d.text((W-78,y+19),'Exemplu',font=F(24),fill=ink,anchor='mm')
def save(p,n): p.convert('RGB').save('/mnt/project-files/partajare-v2344/propuneri/%d.jpg'%n,quality=90)
import os; os.makedirs('/mnt/project-files/partajare-v2344/propuneri',exist_ok=True)

# 1: four screens side by side, each with its name
p=Image.new('RGBA',(W,H),(24,52,82,255)); mark(p,0,14,52,(255,255,255),True)
pw,ph,g=370,505,22; x=(W-4*pw-3*g)//2
for sh,top,t in ((main,0,'Vreme și avertizări'),(quakes,0,'Cutremure'),(parcels,130,'Culturi'),(trail,480,'Navigare de avarie')):
    card(p,sh,x,104,pw,ph,top); ImageDraw.Draw(p).text((x+pw//2,646),t,font=F(32),fill=(255,255,255),anchor='mm'); x+=pw+g
sample(p); save(p,1)

# 2: text at the left, a fan of three phones at the right
p=Image.new('RGBA',(W,H),(238,240,244,255)); d=ImageDraw.Draw(p)
mark(p,60,60,56,(12,12,14))
d.text((60,205),'Mai mult decât\nvremea.',font=F(70),fill=(12,12,14),spacing=10)
for i,t in enumerate(('Avertizări și cutremure','Jurnal pentru culturi','Navigare fără internet','Gratuit, fără reclame')):
    y=420+i*58; d.ellipse((62,y+12,78,y+28),fill=(214,120,20)); d.text((98,y),t,font=F(36,False),fill=(40,44,52))
card(p,parcels,690,120,330,715,0,36,10); card(p,trail,1200,120,330,715,0,36,-10); card(p,main,935,70,350,758,0,38)
sample(p,(12,12,14),(255,255,255)); save(p,2)

# 3: one large weather screen and three tiles
p=Image.new('RGBA',(W,H),(14,20,28,255)); d=ImageDraw.Draw(p)
card(p,main,40,40,480,900,0,36)
mark(p,570,42,56,(255,255,255))
d.text((1560,80),'Mai mult decât vremea',font=F(34,False),fill=(160,190,220),anchor='rm')
x=570
for sh,top,t in ((quakes,0,'Cutremure'),(parcels,130,'Culturi'),(trail,480,'Navigare de avarie')):
    card(p,sh,x,152,316,470,top,26); d.text((x+158,660),t,font=F(32),fill=(255,255,255),anchor='mm'); x+=337
sample(p,y=106); save(p,3)

# 4: four screens stepped up and down, each with a coloured name
p=Image.new('RGBA',(W,H),(232,240,236,255)); d=ImageDraw.Draw(p)
for x in range(W):
    d.line((x,0,x,H),fill=(24+int(20*x/W),52+int(58*x/W),82+int(10*x/W),255))
mark(p,0,16,52,(255,255,255),True)
pw,ph,g=360,520,26; x=(W-4*pw-3*g)//2
for k,(sh,top,t,col) in enumerate(((main,0,'Vreme și avertizări',(190,90,30)),(quakes,0,'Cutremure',(150,40,40)),(parcels,130,'Culturi',(30,110,60)),(trail,480,'Navigare de avarie',(14,120,120)))):
    y=112+(70 if k%2 else 0)
    card(p,sh,x,y,pw,ph,top,32)
    d=ImageDraw.Draw(p); f=F(30); tw=d.textlength(t,font=f); cx=x+pw//2; yy=y+ph-44
    d.rounded_rectangle((cx-tw/2-20,yy,cx+tw/2+20,yy+60),30,fill=col,outline=(255,255,255),width=3); d.text((cx,yy+30),t,font=f,fill=(255,255,255),anchor='mm')
    x+=pw+g
sample(p,y=30); save(p,4)
# one sheet with the numbers
s=Image.new('RGB',(1600,4*(712+90)),(255,255,255)); d=ImageDraw.Draw(s)
for i in range(4):
    y=i*802; d.rectangle((0,y,1600,y+78),fill=(20,20,24)); d.text((28,y+39),'Propunerea %d'%(i+1),font=F(52),fill=(255,255,255),anchor='lm')
    s.paste(Image.open('/mnt/project-files/partajare-v2344/propuneri/%d.jpg'%(i+1)),(0,y+78))
s.save('/mnt/project-files/partajare-v2344/propuneri/toate.jpg',quality=88)
