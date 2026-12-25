"""Verify the signed release APK without ever contacting the site.

The release build has no fixtures and no stored credentials, so this checks exactly what can be
checked honestly on a machine that must not sign in: the app launches, renders the real sign-in
screen in both themes, validates a locally wrong entry, and refuses to show any account screen.
"""
from pathlib import Path
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

APP = 'io.github.stardust.myvodafone'
EVIDENCE = Path('evidence')
EVIDENCE.mkdir(exist_ok=True)
APK = os.environ.get('APK_PATH', 'app/build/outputs/apk/release/app-release-unsigned.apk')
NUMBER_ERROR = 'اكتب رقم موبايل صحيح من 11 رقم، زي 01012345678.'


def adb(*args, binary=False, timeout=40):
    return subprocess.check_output(['adb', *args], timeout=timeout, text=not binary)


def shell(*args):
    return adb('shell', *map(str, args))


def tree():
    shell('uiautomator', 'dump', '/sdcard/ui.xml')
    return ET.fromstring(adb('exec-out', 'cat', '/sdcard/ui.xml'))


def wait_for(label, *, attribute='text', timeout=15):
    started = time.monotonic()
    while time.monotonic() - started < timeout:
        try:
            if any(node.get(attribute) == label for node in tree().iter('node')):
                return True
        except (ET.ParseError, subprocess.SubprocessError):
            time.sleep(0.3)
            continue
        time.sleep(0.3)
    return False


def tap(label):
    for node in tree().iter('node'):
        if node.get('text') == label:
            bounds = [int(v) for v in re.findall(r'\d+', node.get('bounds'))]
            shell('input', 'tap', (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
            return True
    raise AssertionError(f'No control labelled {label!r} on screen')


def shot(name):
    (EVIDENCE / f'{name}.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))


def main():
    shell('wm', 'size', '824x1784')
    shell('wm', 'density', '320')
    shell('settings', 'put', 'system', 'font_scale', '1.0')
    shell('settings', 'put', 'system', 'screen_off_timeout', '1800000')
    shell('cmd', 'overlay', 'enable', 'com.android.internal.systemui.navbar.gestural')
    adb('logcat', '-c')
    adb('install', '-r', APK)
    # The app asks for notifications on first launch, and on Android 13+ that dialog takes the focus
    # away from the sign-in screen, so the screen underneath is never the one on top. A fresh install
    # here grants it the way a person would, once, before the app is started.
    shell('pm', 'grant', APP, 'android.permission.POST_NOTIFICATIONS')
    shell('cmd', 'appops', 'set', APP, 'POST_NOTIFICATION', 'allow')
    try:
        for name, night in (('light', False), ('dark', True)):
            shell('am', 'force-stop', APP)
            shell('cmd', 'uimode', 'night', 'yes' if night else 'no')
            shell('am', 'start', '-W', '-n', f'{APP}/.MainActivity')
            assert wait_for('تسجيل الدخول'), 'The sign-in screen did not appear'
            shot(f'{name}-01-signin')
            tap('دخول')
            assert wait_for(NUMBER_ERROR), 'An empty entry was not rejected with the number message'
            shot(f'{name}-02-validation')
            assert not wait_for('الباقة الحالية', timeout=2), 'The dashboard opened without a sign-in'
            assert not wait_for('بياناتك', timeout=2), 'An account screen opened without a sign-in'
    finally:
        # Whatever went wrong, leave the evidence behind: the crash buffer alone misses an exception
        # a coroutine swallowed, and a frame with nothing on it says nothing without the log beside it.
        crash = ''
        try:
            crash = adb('logcat', '-d', '-b', 'crash')
            (EVIDENCE / 'crash.log').write_text(crash)
            log = adb('logcat', '-d')
            (EVIDENCE / 'logcat.txt').write_text(log)
            (EVIDENCE / 'window.txt').write_text(shell('dumpsys', 'window'))
            (EVIDENCE / 'activities.txt').write_text(shell('dumpsys', 'activity', 'activities'))
            shot('last-frame')
            print('\n'.join(log.splitlines()[-200:]))
        except Exception as problem:  # never let a diagnostic hide the failure it describes
            print(f'diagnostics failed: {problem!r}')
        if 'FATAL EXCEPTION' in crash:
            raise AssertionError('Android crash buffer is not empty')


if __name__ == '__main__':
    main()
