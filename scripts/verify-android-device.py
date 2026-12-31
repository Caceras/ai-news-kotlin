#!/usr/bin/env python3
"""Smoke-test the real native reader through Android accessibility semantics."""
import json
import hashlib
import os
from pathlib import Path
import re
import subprocess
import struct
import time
import zipfile
import xml.etree.ElementTree as ET

PACKAGE = 'com.caceras.aibrief'
OUT = Path('device-evidence')
OUT.mkdir(exist_ok=True)
OUT.joinpath('result.json').unlink(missing_ok=True)
for prior_screen in OUT.glob('*.png'):
    prior_screen.unlink()
checks = []
dark_mode_verified = False
ADB_TIMEOUT = int(os.environ.get('AIBRIEF_DEVICE_TIMEOUT', '45'))


def adb(*args, binary=False):
    return subprocess.check_output(['adb', *args], text=not binary, timeout=ADB_TIMEOUT)


def hierarchy():
    adb('shell', 'uiautomator', 'dump', '/sdcard/aibrief-window.xml')
    raw = adb('shell', 'cat', '/sdcard/aibrief-window.xml')
    OUT.joinpath('last-window.xml').write_text(raw)
    return ET.fromstring(raw)


def plain(text):
    """A headline's words. A logo between them reads as a space and a no-break space."""
    return ' '.join(text.split())


def visible(needle, root=None):
    root = hierarchy() if root is None else root
    return [node for node in root.iter('node')
            if needle in plain(node.get('text', '')) + ' ' + node.get('content-desc', '')
            and node.get('bounds', '[0,0][0,0]') != '[0,0][0,0]']


def require_text(needle):
    for _ in range(6):
        if visible(needle):
            checks.append('Visible: ' + needle)
            return
        time.sleep(1)
    raise AssertionError('Not visible: ' + needle)


def tap(needle):
    candidates = visible(needle)
    if not candidates:
        raise AssertionError('Cannot tap: ' + needle)
    # The exact words win over a longer text that contains them.
    exact = [n for n in candidates if needle in (plain(n.get('text', '')), n.get('content-desc'))]
    candidates = exact or candidates
    node = next((n for n in candidates if n.get('clickable') == 'true'), candidates[0])
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.get('bounds')))
    adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))
    time.sleep(1)


def tab(name):
    """The bottom bar is the lowest place a tab's name appears."""
    node = max(visible(name), key=lambda n: int(re.findall(r'\d+', n.get('bounds'))[1]))
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.get('bounds')))
    adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))
    time.sleep(1.5)


def back():
    adb('shell', 'input', 'keyevent', '4')
    time.sleep(1)


def write(index, words):
    """Types into the nth text field on screen and puts the keyboard away."""
    node = [n for n in hierarchy().iter('node') if n.get('class') == 'android.widget.EditText'][index]
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.get('bounds')))
    adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))
    time.sleep(1)
    adb('shell', 'input', 'text', words.replace(' ', '%s'))
    time.sleep(.5)


def capture(name):
    OUT.joinpath(name + '.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))


def scroll_until(needle, reverse=False):
    for _ in range(30):
        if visible(needle):
            checks.append('Readable after scrolling: ' + needle)
            return
        start, end = ('650', '1550') if reverse else ('1550', '650')
        adb('shell', 'input', 'swipe', '540', start, '540', end, '350')
        time.sleep(.6)
    raise AssertionError('Cannot read: ' + needle)


try:
    candidate = Path(os.environ.get('AIBRIEF_DEVICE_APK',
                                    'app/build/outputs/apk/internalSharing/app-internalSharing.apk'))
    if os.environ.get('AIBRIEF_SKIP_INSTALL') == '1':
        paths = adb('shell', 'pm', 'path', PACKAGE).splitlines()
        base = next((p.removeprefix('package:') for p in paths if p.endswith('/base.apk')), None)
        if not base:
            raise AssertionError('No installed APK to verify')
        installed = adb('exec-out', 'cat', base, binary=True)
        if hashlib.sha256(installed).digest() != hashlib.sha256(candidate.read_bytes()).digest():
            raise AssertionError('Installed APK differs from the exact candidate')
        checks.append('Installed APK bytes match the exact candidate')
    else:
        adb('install', '--no-streaming', '-r', str(candidate))
    adb('shell', 'wm', 'size', '1080x1920')
    adb('shell', 'settings', 'put', 'secure', 'show_ime_with_hard_keyboard', '1')
    adb('shell', 'svc', 'wifi', 'disable')
    adb('shell', 'svc', 'data', 'disable')
    adb('shell', 'pm', 'clear', PACKAGE)
    adb('logcat', '-c')
    adb('shell', 'am', 'start', '-W', '-n', PACKAGE + '/.MainActivity')
    time.sleep(10)  # allow the bounded first refresh to fail while offline
    # The feature can change with a listing or a breaking news revision.
    # The title is the first non-empty line after the lead metadata.
    texts = [n.get('text') for n in hierarchy().iter('node') if n.get('text')]
    if any('min read' in t for t in texts):
        raise AssertionError('Reading estimates must stay hidden')
    with zipfile.ZipFile(candidate) as apk:
        titles = {p['title'] for p in json.loads(apk.read('assets/posts.json'))['posts']}
    # A logo before the headline reads as a space.
    lead = next(plain(t) for t in texts if plain(t) in titles)
    require_text('AI Brief')
    scroll_until('Offline edition')
    scroll_until(lead, reverse=True)
    require_text(lead)
    capture('01-feed')
    tap(lead)
    require_text('Back')
    def assert_clean_reader():
        root = hierarchy()
        for unwanted in ('Save article', 'Remove from saved', 'Change text size', 'Share article',
                         'Spotted an error', 'Back to stories', 'Published by AI Brief'):
            if visible(unwanted, root):
                raise AssertionError('Unexpected reader control: ' + unwanted)
    assert_clean_reader()
    checks.append('Only navigation and listening controls in the header')
    capture('02-reader')
    # A story gets its recording a little after it is published.
    if visible('Listen'):
        # The radio must not push the byline or story as its state changes.
        def reader_bounds():
            root = hierarchy()
            boxes = {}
            # Text under the floating player is partly hidden, which is not the same as moved.
            player = [int(re.findall(r'\d+', n.get('bounds'))[1]) for n in visible('Close player', root)]
            floor = min(player) - 40 if player else 10 ** 6
            for node in root.iter('node'):
                text = plain(node.get('text', ''))
                if not text or text in ('Listen', 'Retry', 'Pause', 'Play') or text == lead:
                    continue
                x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.get('bounds')))
                if y2 < floor:
                    boxes[text] = (x1, y1)
            return boxes

        before_audio = reader_bounds()
        tap('Listen')
        # Some emulators keep a mobile connection: then the recording plays instead of offering a retry.
        for _ in range(12):
            outcome = next((o for o in ('Retry audio', 'Pause narration') if visible(o)), None)
            if outcome:
                break
            time.sleep(1)
        else:
            raise AssertionError('Listening neither started nor offered a retry')
        checks.append('Listen: ' + outcome)
        after_audio = reader_bounds()
        common = before_audio.keys() & after_audio.keys()
        if not common or any(before_audio[k] != after_audio[k] for k in common):
            raise AssertionError('Visible reader text moved during audio startup')
        checks.append('Reader text stays in place on audio startup')
        capture('02-audio')
        tap('Close player')
    require_text('AI writer')
    for part in ('In this story', 'Comments', 'Up next'):
        scroll_until(part)
    adb('shell', 'input', 'swipe', '540', '1500', '540', '400', '300')
    time.sleep(.8)
    assert_clean_reader()
    checks.append('Clean end of story')
    capture('03-article-sources')
    adb('shell', 'input', 'keyevent', '4')
    time.sleep(1)
    require_text(lead)
    tap('Settings')
    if visible('Bookmark a story') or visible('Previously saved'):
        raise AssertionError('Empty bookmarks on a clean installation')
    checks.append('No empty bookmarks section')
    capture('04-settings')
    require_text('Privacy')
    adb('shell','input','keyevent','4')
    time.sleep(1)
    tab('Directory')
    capture('05-directory')
    tap('Models')
    require_text('Smartest')
    capture('05-models')
    for order in ('Our score', 'Most for the money', 'Cheapest', 'Fastest', 'Most used', 'Newest'):
        shown = next(o for o in ('Smartest', 'Our score', 'Most for the money', 'Cheapest', 'Fastest', 'Most used')
                     if visible(o))
        tap(shown)
        tap(order)
        require_text(order)
    checks.append('Models can be ordered in every way')
    tap('Newest')
    tap('Smartest')
    tap('Text')
    tap('Images')
    capture('05-images')
    tap('Companies')
    scroll_until('Anthropic')
    tap('Anthropic')
    require_text('Founded')
    capture('05-company')
    scroll_until('Related')
    scroll_until('Dario Amodei')
    tap('Dario Amodei')
    require_text('Chief executive')
    back()
    require_text('Related')
    checks.append('Back returns to the company at the same place')
    back()
    require_text('Companies')

    # The forum needs the network. Whatever is written here is deleted again below.
    tab('Forum')
    # Some emulators keep a mobile connection, so being offline is not certain here.
    time.sleep(3)
    offline = bool(visible("Couldn't reach the forum"))
    adb('shell', 'svc', 'wifi', 'enable')
    adb('shell', 'svc', 'data', 'enable')
    time.sleep(12)
    if offline:
        checks.append('The forum explains itself offline')
        tap('Try again')
        time.sleep(4)
    if visible("Couldn't reach the forum"):
        raise AssertionError('No answer from the forum')
    capture('06-forum')
    tap('New thread')
    write(0, 'Automatic check')
    write(1, 'Deleted in a moment')
    capture('06-compose')
    tap('Send')
    require_text('What should we call you?')
    name = 'Check ' + str(int(time.time()))[-6:]
    write(-1, name)
    capture('06-name')
    tap('Agree and post')
    time.sleep(4)
    require_text(name)
    write(-1, 'And a reply')
    tap('Send')
    time.sleep(4)
    require_text('And a reply')
    capture('06-discussion')
    for _ in range(3):
        if visible('New thread'):
            break
        back()
    require_text('Automatic check')
    capture('06-forum-list')
    tab('Latest')
    tap('Settings')
    capture('06-settings')
    tap('Delete my forum posts')
    tap('Delete')
    time.sleep(4)
    tab('Forum')
    time.sleep(3)
    if visible('Automatic check'):
        raise AssertionError('Deleted posts are still in the forum')
    tab('Latest')
    # Back from a non-home tab returns to the edition.
    require_text('AI Brief')
    tap('Search articles')
    inputs = [n for n in hierarchy().iter('node') if n.get('class') == 'android.widget.EditText']
    if not inputs:
        raise AssertionError('Search input missing')
    node = inputs[0]
    x1,y1,x2,y2=map(int,re.findall(r'\d+',node.get('bounds')))
    adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
    adb('shell','input','text','scores%slie')
    adb('shell','input','keyevent','4')
    time.sleep(1)
    scroll_until('Scores lie')
    capture('06-search')
    tap('Clear search')
    scroll_until('Close search', reverse=True)
    tap('Close search')
    adb('shell','settings','put','system','font_scale','2.0')
    adb('shell','am','force-stop',PACKAGE)
    adb('shell','am','start','-W','-n',PACKAGE+'/.MainActivity')
    time.sleep(2)
    require_text('AI Brief')
    capture('07-large-text')
    adb('shell','settings','put','system','font_scale','1.0')
    checks.append('Large text at 200 percent renders')
    night_status = adb('shell','cmd','uimode','night','yes').strip()
    if 'Night mode: yes' in night_status:
        adb('shell','am','force-stop',PACKAGE)
        adb('shell','am','start','-W','-n',PACKAGE+'/.MainActivity')
        time.sleep(2)
        require_text('AI Brief')
        raw = adb('exec-out', 'screencap', binary=True)
        width, height, pixel_format = struct.unpack_from('<III', raw)
        if pixel_format != 1:
            raise AssertionError('Cannot verify dark-mode pixels in format ' + str(pixel_format))
        offset = len(raw) - width * height * 4
        pixel = raw[offset + (100 * width + 12) * 4:][:3]
        if max(pixel) >= 64:
            raise AssertionError('Dark mode did not render a dark page background')
        capture('08-dark-feed')
        dark_mode_verified = True
        checks.append('Dark mode renders a verified dark background')
    else:
        checks.append('Dark mode not exercised: emulator OS refused night mode (' + night_status + ')')
    log = adb('logcat','-d','-s','AndroidRuntime:E')
    if 'Process: '+PACKAGE in log:
        raise AssertionError('App crash in logcat')
    checks.append('No AI Brief crash in logcat')
    OUT.joinpath('result.json').write_text(json.dumps({'passed': True,'checks':checks,
        'source_sha':subprocess.check_output(['git','rev-parse','HEAD'],text=True).strip(),
        'app_source_sha':os.environ.get('AIBRIEF_APP_SOURCE_SHA') or subprocess.check_output(['git','rev-parse','HEAD'],text=True).strip(),
        'android_sdk':adb('shell','getprop','ro.build.version.sdk').strip(),
        'page_size':adb('shell','getconf','PAGESIZE').strip(),
        'dark_mode_verified': dark_mode_verified},indent=2)+'\n')
except Exception:
    capture('failure')
    raise
finally:
    OUT.joinpath('android-runtime.log').write_text(adb('logcat','-d','-s','AndroidRuntime:E'))
    if not OUT.joinpath('result.json').exists():
        OUT.joinpath('result.json').write_text(json.dumps({'passed':False,'checks':checks},indent=2)+'\n')
