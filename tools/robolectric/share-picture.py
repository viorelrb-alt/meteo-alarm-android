# The picture sent with "Send the app" (v2.344, Viorel chose proposal 2): text at the left, a fan of three screens.
# usage: share-picture.py LANG SCREENS_PREFIX TRAIL.png OUT.jpg
import sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter
W, H = 1600, 712
R = __file__.rsplit('/', 3)[0] + '/' if '/' in __file__ else '../../'
B = R + 'assets/fonts/LiberationSans-Bold.ttf'
N = R + 'assets/fonts/LiberationSans-Regular.ttf'
F = lambda s, b=True: ImageFont.truetype(B if b else N, s)
icon = Image.open(R + 'res/drawable-xxxhdpi/ic_launcher.png').convert('RGBA')
lang, prefix, trailfile, out = sys.argv[1:5]
TEXT = {'ro': ('Mai mult decât\nvremea.', ('Avertizări și cutremure', 'Jurnal pentru culturi', 'Navigare fără internet', 'Gratuit, fără reclame'), 'Exemplu'),
        'en': ('More than\nthe weather.', ('Warnings and earthquakes', 'A crop diary', 'Navigation without internet', 'Free, no ads'), 'Sample')}[lang]


def load(f):
    im = Image.open(f).convert('RGBA')
    bg = Image.new('RGBA', im.size, (255, 255, 255, 255))
    bg.alpha_composite(im)
    return bg.convert('RGB')


main, parcels, trail = load(prefix + '-main.png'), load(prefix + '-parcels.png'), load(trailfile)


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
p=Image.new('RGBA',(W,H),(238,240,244,255)); d=ImageDraw.Draw(p)
mark(p,60,60,56,(12,12,14))
d.text((60,205),TEXT[0],font=F(70),fill=(12,12,14),spacing=10)
for i,t in enumerate(TEXT[1]):
    y=420+i*58; d.ellipse((62,y+12,78,y+28),fill=(214,120,20)); d.text((98,y),t,font=F(36,False),fill=(40,44,52))
card(p,parcels,690,120,330,715,0,36,10); card(p,trail,1200,120,330,715,0,36,-10); card(p,main,935,70,350,758,0,38)
d = ImageDraw.Draw(p)
d.rounded_rectangle((W-142,H-50,W-14,H-12),19,fill=(12,12,14)); d.text((W-78,H-31),TEXT[2],font=F(24),fill=(255,255,255),anchor='mm')
p.convert('RGB').save(out, quality=88)

