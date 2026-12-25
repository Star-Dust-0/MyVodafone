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
SUBMIT = 'تسجيل الدخول'


def adb(*args, binary=False, timeout=40):
    return subprocess.check_output(['adb', *args], timeout=timeout, text=not binary)


def shell(*args):
    return adb('shell', *map(str, args))


def tree():
    shell('uiautomator', 'dump', '/sdcard/ui.xml')
    return ET.fromstring(adb('exec-out', 'cat', '/sdcard/ui.xml'))


def dismiss_system_dialogs():
    """A cold emulator sometimes puts an unrelated "isn't responding" dialog over everything.

    Only "Wait" is tapped: "Close app" would end the app this test is watching, which would turn a
    slow emulator into a false failure.
    """
    for label in ('Wait', 'انتظار'):
        try:
            nodes = [n for n in tree().iter('node') if n.get('text') == label]
        except Exception:
            return
        for node in nodes:
            bounds = [int(v) for v in re.findall(r'\d+', node.get('bounds'))]
            shell('input', 'tap', (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
            time.sleep(1)


def wait_for(label, *, attribute='text', timeout=15):
    started = time.monotonic()
    while time.monotonic() - started < timeout:
        try:
            if any(node.get(attribute) == label for node in tree().iter('node')):
                return True
        except (ET.ParseError, subprocess.SubprocessError):
            pass
        # A dialog that is not the app's sits above the window this test is looking for and hides it.
        dismiss_system_dialogs()
        time.sleep(0.3)
    return False


def find(label):
    for node in tree().iter('node'):
        if node.get('text') == label:
            return node
    return None


def tap(label):
    node = find(label)
    if node is None:
        raise AssertionError(f'No control labelled {label!r} on screen')
    bounds = [int(v) for v in re.findall(r'\d+', node.get('bounds'))]
    shell('input', 'tap', (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
    return True


def submit_enabled():
    """The 2.0.0 button says the same words as the heading, so pick the button, not the title.

    A live button is the clickable one; a dead button can report itself as not clickable, and then
    the last node carrying the words is the one under the fields.
    """
    nodes = [n for n in tree().iter('node') if n.get('text') == SUBMIT]
    clickable = [n for n in nodes if n.get('clickable') == 'true']
    chosen = clickable[0] if clickable else (nodes[-1] if nodes else None)
    if chosen is None:
        raise AssertionError('The sign-in button is not on screen')
    return chosen.get('enabled') == 'true'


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
            assert wait_for(SUBMIT), 'The sign-in screen did not appear'
            shot(f'{name}-01-signin')
            # A wrong number is refused on the phone, before anything is asked of the site: the button
            # stays dead with an entry that cannot be a mobile number, so no account screen can open.
            tap('رقم الموبايل')
            shell('input', 'text', '123')
            tap('كلمة المرور')
            shell('input', 'text', 'x')
            shell('input', 'keyevent', '4')
            time.sleep(1)
            assert not submit_enabled(), 'The sign-in button accepted a number that is not a mobile number'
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
