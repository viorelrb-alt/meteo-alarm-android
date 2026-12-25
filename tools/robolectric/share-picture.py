# Puts the top of three screens (PREFIX-main.png, -quakes.png, -trail-*.png) side by side in a wide picture
# (about 2.25:1, the shape of a chat's preview box, Viorel 25.12): share-picture.py PREFIX OUT.jpg
import glob
import sys

from PIL import Image, ImageDraw, ImageFont

prefix, out = sys.argv[1], sys.argv[2]
W, H, PW, PH, GAP, TOP = 1600, 712, 508, 580, 18, 114
page = Image.new("RGB", (W, H), (24, 52, 82))
d = ImageDraw.Draw(page)
font = ImageFont.truetype("../../assets/fonts/LiberationSans-Bold.ttf", 60)
icon = Image.open("../../res/drawable-xxxhdpi/ic_launcher.png").convert("RGBA").resize((82, 82), Image.LANCZOS)
tw = d.textlength("Meteo Alarm", font=font)
x = int((W - (82 + 20 + tw)) / 2)
page.paste(icon, (x, 16), icon)
d.text((x + 102, 58), "Meteo Alarm", font=font, fill=(255, 255, 255), anchor="lm")
x = (W - 3 * PW - 2 * GAP) // 2
# the part of each 1080 x 2340 screen that is shown: its first row (the height follows from the box's shape)
for f, top in ((prefix + "-main.png", 0), (prefix + "-quakes.png", 50), (glob.glob(prefix + "-trail-*.png")[0], 446)):
    shot = Image.new("RGB", (1080, 2340), (255, 255, 255))
    im = Image.open(f).convert("RGBA")
    shot.paste(im, (0, 0), im)
    shot = shot.crop((0, top, 1080, top + 1080 * PH // PW)).resize((PW, PH), Image.LANCZOS)
    mask = Image.new("L", (PW * 4, PH * 4), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, PW * 4 - 1, PH * 4 - 1), 28 * 4, fill=255)
    page.paste(shot, (x, TOP), mask.resize((PW, PH), Image.LANCZOS))
    x += PW + GAP
page.save(out, quality=88)
