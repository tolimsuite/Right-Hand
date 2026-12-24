from pathlib import Path
import math, struct, subprocess, wave
from PIL import Image, ImageDraw, imageio_ffmpeg

ROOT = Path(__file__).resolve().parents[2]
out = ROOT / '.right-hand-local' / 'p17-fixtures'
out.mkdir(parents=True, exist_ok=True)

def img(name, bg, fg, marker):
    im = Image.new('RGB', (640, 360), bg)
    d = ImageDraw.Draw(im)
    d.rectangle((40, 40, 600, 320), outline=fg, width=12)
    d.ellipse((220, 100, 420, 260), fill=fg)
    d.text((60, 70), marker, fill=fg)
    im.save(out / name, 'PNG')

img('first-frame.png', (30, 90, 150), (240, 210, 70), 'FIRST FRAME 17')
img('last-frame.png', (130, 40, 90), (80, 230, 210), 'LAST FRAME 17')
img('reference-image.png', (50, 120, 70), (230, 150, 60), 'REF IMAGE 17')
with wave.open(str(out / 'reference-audio.wav'), 'wb') as w:
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000)
    frames = bytearray()
    for i in range(16000 * 4):
        frames.extend(struct.pack('<h', int(5000 * math.sin(2 * math.pi * 440 * i / 16000))))
    w.writeframes(frames)
ff = imageio_ffmpeg.get_ffmpeg_exe()
subprocess.run([ff, '-y', '-f', 'lavfi', '-i', 'color=c=0x1e6091:s=1280x720:r=24:d=4.2', '-an', '-c:v', 'libx264', '-preset', 'ultrafast', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', str(out / 'reference-video.mp4')], check=True, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
for p in sorted(out.iterdir()):
    print(p.name, p.stat().st_size)
