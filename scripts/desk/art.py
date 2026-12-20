"""Deterministic cover art for the desk. No third-party story photography."""
import hashlib
import math
import random
import re
from PIL import Image, ImageDraw
from brands import FOLDER

PALETTES = [
    ('#F5BA86','#EF472D','#232032'), ('#ABC6FF','#2251E9','#111936'),
    ('#C4B7F9','#7D49D8','#1E184D'), ('#BBE4D4','#009785','#0E3535'),
    ('#FFE687','#EF962B','#2A1D20'), ('#F4B6CF','#EB416D','#421337'),
]
SYMBOLS = [('openai|chatgpt|gpt|codex|skydive','openai'),('microsoft|nadella','microsoft'),('google|gemini|deepmind','google'),
           ('anthropic|claude','anthropic'),('meta|instagram|facebook|llama','meta'),
           ('microsoft|copilot','microsoft'),('grok|xai','xai'),('apple|siri|iphone','apple'),
           ('nvidia|nemotron','nvidia'),('qwen','qwen'),('kimi','kimi'),('deepseek','deepseek'),
           ('hugging face','huggingface'),('mistral','mistral'),('openrouter','openrouter')]


def headline_mark(title):
    matches = {name for pattern,name in SYMBOLS if re.search(r'\b('+pattern+r')\b',title,re.I)}
    return next(iter(matches)) if len(matches) == 1 else None


def cinema(canvas):
    """Film reel over a landscape of paper cutouts."""
    canvas.rectangle((0,0,1600,1000),fill='#FCE2B4')
    canvas.ellipse((936,108,1360,532),fill='#F35B32')
    for i,(base,wave,offset,hue) in enumerate(((500,127,1,'#F9B567'),(630,118,4,'#ED8241'),
                (740,102,7,'#C45131'), (894,89,6,'#853B32'))):
        path=[(x,base+wave*math.sin(offset+x/340)+25*math.sin(x/90+i)) for x in range(0,1601,5)]
        canvas.polygon(path+[(1600,1000),(0,1000)],fill=hue)
    ink='#272335'
    canvas.ellipse((290,790,1190,862),fill=ink)
    canvas.polygon([(690,752),(1220,676),(1380,728),(860,832)],fill=ink)
    for i in range(15):
        x,y=880+32*i,760-5*i
        canvas.polygon([(x,y),(x+18,y-3),(x+39,y+6),(x+20,y+10)],fill='#FFCA83')
    for i in range(16):
        canvas.ellipse((375-i,202-i,1015-i,842-i), fill=ink if i<15 else '#FFF3D6',outline=ink,width=16)
    canvas.ellipse((392,219,968,795),outline=ink,width=6)
    for i in range(5):
        t=i*math.tau/5-1.42
        x,y=680+169*math.cos(t),507+169*math.sin(t)
        canvas.ellipse((x-86,y-86,x+86,y+86),fill=ink)
        canvas.arc((x-78,y-78,x+78,y+78),208,319,fill='#F5B977',width=6)
    canvas.ellipse((638,465,722,549),fill=ink)
    canvas.ellipse((665,492,695,522),fill='#FFF3D6')


def draw(post, file):
    seed = int(hashlib.sha256(post['id'].encode()).hexdigest()[:12],16)
    rng = random.Random(seed)
    bg, color, ink = rng.choice(PALETTES)
    im = Image.new("RGB",(1600,1000),bg)
    canvas = ImageDraw.Draw(im)
    motif = {'REVIEW': 2, 'RUMOUR': 3, 'RELEASE': 0}.get(post['format'], rng.randrange(4))
    for i in range(3):
        x,y = rng.choice((70,1480)),rng.choice((30,850))
        for a in range(9):
            for b in range(7):
                xx,yy=x+a*19-55,y+b*19
                canvas.ellipse((xx,yy,xx+4,yy+4),fill=ink)
    if post['format']=='BENCHMARK':
        for i in range(14):
            x = i*120
            y = int(830-i*54+90*math.sin(i))
            canvas.rounded_rectangle((x,y,x+94,1150),30,fill=ink if i%4==0 else color)
    elif motif==0:
        for i in reversed(range(36)):
            r=190+i*30
            canvas.ellipse((800-r,500-r,800+r,500+r),fill=color if i%2 else bg)
    elif motif==1:
        for i in range(25):
            x=i*68-50
            y=500+math.sin(i*.37)*140
            r=100+abs(math.sin(i*.53))*260
            canvas.rounded_rectangle((x,y-r,x+46,y+r),23,fill=ink if i%6==0 else color)
    elif motif==2:
        for i in range(30):
            t=i*math.pi/15
            def pt(a,r):
                return (800+math.cos(a)*r,500+math.sin(a)*r)
            canvas.polygon([pt(t,100),pt(t+.3,1100),pt(t+.42,1100)],fill=color if i%5 else ink)
    else:
        for i in range(30):
            y=70+i*28
            canvas.line([(x,y+int(135*math.sin(x/190+i*.09))) for x in range(-10,1610,4)],
                        fill=ink if i%8==0 else color,width=12)
    key = headline_mark(post['title'])
    if key:
        canvas.ellipse((564,264,1052,752),fill=ink)
        canvas.ellipse((556,250,1044,738),fill='white')
        mark = Image.open(FOLDER/(key+'.png')).convert('RGBA')
        mark.thumbnail((282,282),Image.Resampling.LANCZOS)
        im.paste(mark,(800-mark.width//2,494-mark.height//2),mark)
    else:
        for i in range(12):
            t=i*math.pi/6
            x,y=800+math.cos(t)*150,500+math.sin(t)*150
            canvas.ellipse((x-119,y-119,x+119,y+119),fill=ink)
        canvas.ellipse((725,425,875,575),fill=bg)
    if re.search(r'\b(film|movie|cinema|hollywood|filmmaker|dune)\b',post['title'],re.I) and not key:
        cinema(canvas)
    im.resize((1120,700),Image.Resampling.LANCZOS).save(file,quality=88)
