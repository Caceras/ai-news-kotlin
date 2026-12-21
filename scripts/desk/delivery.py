"""Check the exact files the Android reader will request, without a GitHub token."""
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time
from urllib.request import urlopen

from voice import EDITION, ROOT, digest

PUBLIC = 'https://raw.githubusercontent.com/Caceras/ai-news-kotlin/main/content/'
FEED_LIMIT = 2 * 1024 * 1024


def read_public(url, limit):
    with urlopen(url, timeout=25) as response:
        data = response.read(limit + 1)
    if not data or len(data) > limit:
        raise ValueError('Unexpected public asset size')
    return data


def verify_track(post, rendered):
    """Check release propagation, upload integrity and decodability before publishing."""
    import imageio_ffmpeg
    url = post['audioUrl']
    if not re.fullmatch(re.escape(ROOT) + r'audio-\d{4}-\d{2}/' + digest(post) + r'\.mp3', url):
        raise ValueError('Recording does not match article')
    for delay in (0, 3, 10, 25):
        time.sleep(delay)
        try:
            mp3 = read_public(url, 48 * 1024 * 1024)
            if rendered.exists() and rendered.read_bytes() != mp3:
                raise ValueError('Recording changed in transit')
            break
        except (OSError,ValueError):
            if delay == 25:
                raise
    pcm = subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), '-v','error','-xerror','-i','pipe:0',
                          '-ac','1','-ar','8000','-f','s16le','pipe:1'],input=mp3,
                         stdout=subprocess.PIPE,timeout=90,check=True).stdout
    if len(pcm)<16000 or not any(pcm):
        raise ValueError('Empty or truncated public recording')
    print('Verified public MP3',post['id'],round(len(pcm)/16000),'seconds',flush=True)


def changed_posts(previous, current):
    prior = {p['id']:p for p in previous['posts']}
    return [p for p in current['posts'] if p['id'].startswith('desk-') and p != prior.get(p['id'])]


def cover(post):
    from PIL import Image
    path = Path('content/media') / (post['id']+'.webp')
    if post.get('imageUrl') != PUBLIC+'media/'+path.name:
        raise ValueError('Unexpected illustration URL')
    with Image.open(path) as im:
        im.load()
        if im.format != 'WEBP' or im.size != (1120,700):
            raise ValueError('Invalid generated cover')
    return path.read_bytes()


def verify_public(posts, expected=None):
    # The unmodified app URL can be cached for several minutes after a push.
    public = json.loads(read_public(PUBLIC+'posts.json',FEED_LIMIT))
    # A correction on main can leave the lead unchanged. Compare the full feed
    # even when this particular run did not create an additional commit.
    if expected is not None and public != expected:
        raise ValueError('Waiting for current edition')
    live = {p['id']:p for p in public['posts']}
    for post in posts:
        if live.get(post['id']) != post:
            raise ValueError('Waiting for current edition')
        local = cover(post)
        if read_public(post['imageUrl'], len(local)) != local:
            raise ValueError('Public cover differs from generated file')


def main():
    before = json.loads(Path(sys.argv[2]).read_bytes())
    raw = EDITION.read_bytes()
    if len(raw)>FEED_LIMIT:
        raise ValueError('Edition exceeds the Android download limit')
    edition = json.loads(raw)
    changed = changed_posts(before,edition)
    if sys.argv[1] == 'prepare':
        for post in changed:
            cover(post)
            if not post.get('audioUrl','').endswith('/'+digest(post)+'.mp3'):
                raise ValueError('Missing or outdated narration')
        print('New or revised reports ready for delivery',len(changed))
        return
    # A retry following a failed post-push check may have no further changes.
    recent = sorted((p for p in edition['posts'] if p['id'].startswith('desk-')),
                    key=lambda p:p.get('updatedAt') or p['publishedAt'], reverse=True)[:2]
    targets = changed or recent
    for attempt in range(24):
        try:
            verify_public(targets,edition)
            break
        except (OSError,ValueError,KeyError) as err:
            if attempt == 23:
                raise
            print('Checking feed propagation',attempt+1,type(err).__name__,flush=True)
            time.sleep(20)
    print('Public edition matches',len(edition['posts']),'posts',flush=True)
    lines = [f'### {len(changed)} new or revised automated stories']
    if not changed:
        lines.append('No new automated reports in this cycle.')
    for post in changed:
        lines.append(f"- `{post['id']}` · [Cover]({post['imageUrl']}) · [Kokoro]({post['audioUrl']})")
    print('\n'.join(lines))
    if os.environ.get('GITHUB_STEP_SUMMARY'):
        with open(os.environ['GITHUB_STEP_SUMMARY'],'a') as summary:
            print('\n'.join(lines),file=summary)


if __name__ == '__main__':
    main()
