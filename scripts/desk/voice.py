"""Generate immutable, replayable English audio before releasing the edition."""
from datetime import datetime, timezone
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import subprocess as sp
import tempfile

EDITION = Path("content/posts.json")
PROFILE = "kokoro-1.0-heart-0.98-v1"
ROOT = "https://github.com/Caceras/ai-news-kotlin/releases/download/"


MONTH_DAY = re.compile(r'\b(January|February|March|April|May|June|July|August|September|October|November|December) ([1-9]|[12][0-9]|3[01])\b')
DAYS = ("_ first second third fourth fifth sixth seventh eighth ninth tenth eleventh twelfth "
        "thirteenth fourteenth fifteenth sixteenth seventeenth eighteenth nineteenth twentieth "
        "twenty-first twenty-second twenty-third twenty-fourth twenty-fifth twenty-sixth "
        "twenty-seventh twenty-eighth twenty-ninth thirtieth thirty-first").split()


def script(post):
    paragraphs = [post['title'], post['summary']]
    if post.get("format") == "RUMOUR":
        paragraphs.insert(0, "Unconfirmed report.")
    if post.get("sponsor"):
        paragraphs.insert(0, "Sponsored by " + post["sponsor"])
    for block in post['blocks']:
        if block['type'] in ('paragraph', 'quote', 'heading'):
            if block['type'] == 'heading' and block['text'].lower().startswith('sources'):
                continue
            paragraphs.append(block['text'])
            if block.get('attribution'):
                paragraphs.append(block['attribution'])
        elif block['type'] == 'bullets':
            paragraphs.extend(block['items'])
    for line in paragraphs:
        line = re.sub(r'https?://\S+', '', line).replace('**', '').replace('→', ' to ').replace('\u0336', '')
        # eSpeak weakens a standalone A to a schwa. Keep AI as one initialism.
        line = re.sub(r'\bOpenAI\b', 'Open AI', line)
        line = re.sub(r'\bOpenRouter\b', 'Open Router', line)
        line = re.sub(r'\bDenis Villeneuve\b', 'Dennee Veel-nuv', line)
        if post.get('id','') >= '2026-12-29':  # Older recordings keep the script they were made from.
            line = MONTH_DAY.sub(lambda m: m[1]+' '+DAYS[int(m[2])], line)
        line = re.sub(r'\bTimothée Chalamet\b', 'Timothy Shal-uh-may', line)
        line = re.sub(r'\bChalamet\b', 'Shal-uh-may', line)
        line = re.sub(r'\bVilleneuve\b', 'Veel-nuv', line)
        line = re.sub(r'\b(Chat)?(GPT|API|LLM|GPU|CPU|CEO|SNL|ASR|TTS|MIT|ML|URL)(s?)\b',
                      lambda m: (m[1] or '') + ' ' + '-'.join(m[2]) + m[3], line)
        line = re.sub(r'(?<=\d),(?=\d{3}\b)', '', line)
        line = re.sub(r'\s+', ' ', line).strip()
        if line:
            yield line if line[-1] in '.!?…”' else line + '.'


def digest(post):
    return sha256((PROFILE + '\n' + '\n'.join(script(post))).encode()).hexdigest()[:32]


def needed(post):
    return not post.get("audioUrl", "").endswith('/' + digest(post) + '.mp3')


def render(tts, post, path):
    import numpy as np
    import imageio_ffmpeg
    from num2words import num2words
    parts = []
    for line in script(post):
        line = re.sub(r'\$(\d+(?:\.\d+)?)', r'\1 dollars', line)
        line = re.sub(r'(?<!\w)\d{1,12}(?:\.\d+)?\b',
                      lambda m: num2words(m[0]).replace(' decimal ', ' point '), line)
        # Split at sentence boundaries and never send a paragraph beyond the context limit.
        for sentence in re.split(r'(?<=[.!?])\s+(?=[A-Z“])', line):
            import textwrap
            for phrase in textwrap.wrap(sentence, width=290):
                if not any(c.isalnum() for c in phrase):
                    continue
                audio, rate = tts.create(phrase, voice="af_heart", speed=0.98, lang="en-us")
                if rate != 24000 or not np.isfinite(audio).all() or len(audio) < 800:
                    raise ValueError("Invalid Kokoro output")
                parts.extend([audio, np.zeros(4800, dtype=np.float32)])
        parts.append(np.zeros(4200, dtype=np.float32))
    pcm = np.concatenate(parts).astype('<f4')
    if len(pcm) < 24000 or np.max(np.abs(pcm)) < 0.02:
        raise ValueError('Silent or truncated recording')
    sp.run([imageio_ffmpeg.get_ffmpeg_exe(), '-v', 'error', '-y', '-f', 'f32le',
            '-ar', '24000', '-ac', '1', '-i', '-', '-af', 'loudnorm=I=-16:TP=-1.5:LRA=9',
            '-ar', '24000', '-ac', '1', '-codec:a', 'libmp3lame', '-b:a', '96k', str(path)],
           input=pcm.tobytes(), check=True)
    return round(len(pcm)/24000)


def publish():
    from kokoro_onnx import Kokoro
    from delivery import verify_track
    folder = Path(os.environ["VOICE_DIR"])
    tts = Kokoro(str(folder/'kokoro-v1.0.onnx'), str(folder/'voices-v1.0.bin'))
    tag = datetime.now(timezone.utc).strftime('audio-%Y-%m')
    if sp.run(['gh', 'release', 'view', tag], stdout=sp.DEVNULL).returncode:
        sp.run(['gh','release','create',tag,'--prerelease','--latest=false',
                '--title','AI Brief audio '+tag[6:],'--notes','English narration · Kokoro-82M · af_heart'], check=True)
    data = json.loads(EDITION.read_text())
    available = {a['name']:a for a in json.loads(sp.check_output(
        ['gh','release','view',tag,'--json','assets']))['assets'] if a['size'] > 12000}
    with tempfile.TemporaryDirectory() as tmp:
        for post in data['posts']:
            if not needed(post):
                continue
            name = digest(post)+'.mp3'
            print('Narrating', post['id'], flush=True)
            file = Path(tmp)/name
            if name not in available:
                seconds = render(tts, post, file)
                sp.run(['gh','release','upload',tag,str(file)],check=True)
                print(name, seconds, 'seconds', flush=True)
            post['audioUrl'] = ROOT + tag + '/' + name
            verify_track(post, file)
    EDITION.write_text(json.dumps(data, ensure_ascii=False, indent=2)+'\n')


if __name__ == '__main__':
    publish()
