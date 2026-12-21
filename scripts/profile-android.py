#!/usr/bin/env python3
"""Profile the installed release on an isolated 1080 x 2340 test emulator.

Use the bundled edition with networking disabled. Each run resets app data
on that emulator. Timings are device-specific. Keep every raw gfxinfo dump.
"""
import json
import os
from pathlib import Path
import re
import statistics
import subprocess
import sys
import time

PACKAGE = 'com.caceras.aibrief'


def adb(*args, binary=False):
    return subprocess.check_output(['adb', *args], text=not binary, timeout=60)


def shell(*args):
    return adb('shell', *args)


def stats(name):
    raw = shell('dumpsys', 'gfxinfo', PACKAGE, 'framestats')
    (out / (name + '.txt')).write_text(raw)

    def number(field):
        return int(re.search('^' + field + r': (\d+)', raw, re.M)[1])

    return dict(frames=number('Total frames rendered'), late=number('Janky frames'),
                slow_ui=number('Number Slow UI thread'), upload=number('Number Slow bitmap uploads'),
                p50=number('50th percentile'), p95=number('95th percentile'))


def capture(name):
    (out / (name + '.png')).write_bytes(adb('exec-out', 'screencap', '-p', binary=True))


def launch(index):
    shell('am', 'force-stop', PACKAGE)
    time.sleep(1.7)
    result = shell('am', 'start', '-W', '-n', PACKAGE + '/.MainActivity')
    assert 'LaunchState: COLD' in result, result
    time.sleep(2)
    log = adb('logcat', '-d', '-s', 'ActivityTaskManager:I')
    draws = re.findall(r'Fully drawn com\.caceras\.aibrief/\.MainActivity: \+(?:(\d+)s)?(\d+)ms', log)
    assert len(draws) > index, log[-500:]
    sec, ms = draws[-1]
    return dict(first=int(re.search(r'TotalTime: (\d+)', result)[1]),
                drawn=int(sec or 0) * 1000 + int(ms), **stats('launch-' + str(index)))


def phase(name, commands):
    shell('dumpsys', 'gfxinfo', PACKAGE, 'reset')
    shell(commands)
    time.sleep(.9)
    timing = stats(name)
    assert timing['frames'] > 0, name
    print(name, timing, flush=True)
    capture(name)
    return timing


if __name__ == '__main__':
    if len(sys.argv) != 3 or sys.argv[2] != '--reset-emulator-app':
        sys.exit('Usage: profile-android.py OUTPUT_DIR --reset-emulator-app')
    if not os.getenv('ANDROID_SERIAL', '').startswith('emulator-') or shell('getprop', 'ro.kernel.qemu').strip() != '1':
        sys.exit('Select an isolated Android emulator via ANDROID_SERIAL first.')
    size = shell('wm', 'size')
    if '1080x2340' not in size or 'Override' in size:
        sys.exit('Requires a 1080 x 2340 test emulator with no display overrides.')
    if shell('settings', 'get', 'global', 'wifi_on').strip() == '1':
        sys.exit('Disable Wi-Fi and mobile data on the test emulator before starting.')
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    version = re.search(r'versionName=(\S+)', shell('dumpsys', 'package', PACKAGE))[1]
    print('Version', version, flush=True)
    shell('pm', 'clear', PACKAGE)
    adb('logcat', '-c')
    launches = []
    for i in range(6):
        result = launch(i)
        print('warmup' if not i else 'cold', result, flush=True)
        if i:
            launches.append(result)
    capture('home')
    service = 'AudioService' in shell('dumpsys', 'activity', 'services', PACKAGE)
    print('Startup medians', {k: statistics.median(v[k] for v in launches) for k in launches[0]},
          'audio service', service, flush=True)
    rows = []
    for i in range(3):
        prefix = str(i) + '-'
        rows.append({
            'feed': phase(prefix + 'feed', 'input swipe 530 1790 530 440 500; sleep .7; input swipe 530 1560 530 470 530'),
            'top': phase(prefix + 'top', 'input tap 260 2190'),
            'reader': phase(prefix + 'reader', 'input tap 540 630'),
            'article': phase(prefix + 'article', 'input swipe 540 1720 540 580 520'),
            'back': phase(prefix + 'back', 'input keyevent 4'),
            'tab': phase(prefix + 'tab', 'input tap 800 2190'),
            'models': phase(prefix + 'models', 'input swipe 540 1750 540 500 520; sleep .7; input swipe 540 1750 540 500 520'),
            'modelsTop': phase(prefix + 'modelsTop', 'input tap 800 2190'),
            'news': phase(prefix + 'news', 'input tap 260 2190'),
        })
    data = dict(version=version, launches=launches, audioServiceOnLaunch=service, journeys=rows)
    (out / 'timings.json').write_text(json.dumps(data, indent=2))
    totals = {k: sum(step[k] for row in rows for step in row.values())
              for k in ('frames', 'late', 'slow_ui', 'upload')}
    print('Totals', totals)
    print('Janky frame share: {:.1%}'.format(totals['late'] / totals['frames']))
