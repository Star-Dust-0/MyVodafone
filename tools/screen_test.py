"""Drive the actual APK with the Android UI and collect full emulator screenshots."""
from pathlib import Path
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

APP = 'io.github.stardust.myvodafone'
EVIDENCE = Path('evidence')
EVIDENCE.mkdir(exist_ok=True)
APK = os.environ.get('APK_PATH', 'app/build/outputs/apk/debug/app-debug.apk')


def adb(*args, binary=False, timeout=40):
    return subprocess.check_output(['adb', *args], timeout=timeout, text=not binary)


def shell(*args):
    return adb('shell', *map(str, args))


def tree():
    shell('uiautomator', 'dump', '/sdcard/ui.xml')
    return ET.fromstring(adb('exec-out', 'cat', '/sdcard/ui.xml'))


def wait_for(label, *, attribute='text', timeout=15, choice=None):
    started = time.monotonic()
    while time.monotonic() - started < timeout:
        try:
            matches = [node for node in tree().iter('node') if node.get(attribute) == label]
        except (ET.ParseError, subprocess.SubprocessError):
            time.sleep(0.3)
            continue
        if choice:
            matches = [node for node in matches if choice(node)]
        if matches:
            return matches[-1]
        time.sleep(0.3)
    dump = tree()
    (EVIDENCE / 'failure-ui.xml').write_bytes(ET.tostring(dump, encoding='utf-8'))
    raise AssertionError(f'Could not find {attribute}={label!r}')


def tap(label, *, attribute='text', choice=None):
    node = wait_for(label, attribute=attribute, choice=choice)
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.get('bounds')))
    shell('input', 'tap', (x1+x2)//2, (y1+y2)//2)
    time.sleep(0.3)


def shot(name, expected, pause=0.1):
    wait_for(expected)
    time.sleep(pause)
    focus = shell('dumpsys', 'window')
    assert re.search(r'mCurrentFocus=.*' + re.escape(APP), focus), 'App is not foreground'
    data = adb('exec-out', 'screencap', '-p', binary=True)
    assert data[:8] == b'\x89PNG\r\n\x1a\n' and len(data) > 10000, 'Invalid screenshot'
    (EVIDENCE / f'{name}.png').write_bytes(data)
    print(f'Captured {name}: {expected}', flush=True)


def tab(label):
    tap(label, attribute='content-desc')


def swipe(x1, y1, x2, y2, duration=370):
    shell('input', 'swipe', x1, y1, x2, y2, duration)
    time.sleep(0.4)


def back():
    shell('input', 'keyevent', 'KEYCODE_BACK')
    time.sleep(0.35)


def mode(name, night):
    shell('am', 'force-stop', APP)
    shell('cmd', 'uimode', 'night', 'yes' if night else 'no')
    shell('am', 'start', '-W', '-n', f'{APP}/.MainActivity')
    shot(f'{name}-01-signin', 'تسجيل الدخول')
    tap('الدخول التجريبي')
    shot(f'{name}-03-home', 'الباقة الحالية')
    tab('الباقة')
    shot(f'{name}-04-plan', 'الوحدات المتبقية')
    tap('DSL')
    wait_for('مافيش بيانات للقسم ده في العرض التجريبي.')
    tap('فليكس')
    wait_for('الوحدات المتبقية')
    tab('التقارير')
    shot(f'{name}-05-reports', 'محمية بكود تحقق')
    tap('تفاصيل المكالمات')
    shot(f'{name}-02-otp', 'كود التحقق')
    if not night:
        tap('تأكيد')
        wait_for('راجع الكود التجريبي المكتوب فوق.')
        tap('كود التحقق التجريبي، 8 أرقام من اليسار إلى اليمين', attribute='content-desc')
        shell('input', 'text', '13572468')
        back()  # first Back closes the keyboard, not the verification screen
        tap('تأكيد')
        wait_for('التقارير التفصيلية مش متاحة في العرض التجريبي. مافيش بيانات حساب حقيقية هنا.')
        tap('حسنًا')
    else:
        back()
    wait_for('محمية بكود تحقق')
    tab('المزيد')
    shot(f'{name}-06-more', 'الشحن والدفع')
    tap('الخيارات', attribute='content-desc')
    wait_for('الإعدادات')
    tap('الإعدادات')
    shot(f'{name}-07-settings', 'مظهر التطبيق')
    back()
    wait_for('الشحن والدفع')
    back()
    wait_for('الباقة الحالية')


def exercise_gestures():
    shell('dumpsys', 'gfxinfo', APP, 'reset')
    swipe(220, 620, 630, 620)
    wait_for('الوحدات المتبقية')
    swipe(630, 620, 220, 620)
    wait_for('الباقة الحالية')
    tab('التقارير')
    tap('تفاصيل المكالمات')
    wait_for('كود التحقق')
    # Gestural navigation is enabled, so an edge swipe invokes the platform back callback.
    swipe(822, 755, 425, 760)
    wait_for('محمية بكود تحقق')
    (EVIDENCE / 'gesture-frame-stats.txt').write_text(shell('dumpsys', 'gfxinfo', APP))


def main():
    shell('wm', 'size', '824x1784')
    shell('wm', 'density', '320')
    shell('settings', 'put', 'system', 'font_scale', '1.0')
    shell('settings', 'put', 'system', 'screen_off_timeout', '1800000')
    shell('input', 'keyevent', '82')
    shell('cmd', 'overlay', 'enable', 'com.android.internal.systemui.navbar.gestural')
    # Fixed system display clock. This changes the test emulator only.
    shell('settings', 'put', 'global', 'sysui_demo_allowed', '1')
    shell('am', 'broadcast', '-a', 'com.android.systemui.demo', '-e', 'command', 'clock', '-e', 'hhmm', '2051')
    adb('logcat', '-c')
    adb('install', '-r', APK)
    try:
        mode('light', False)
        mode('dark', True)
        exercise_gestures()
    except Exception:
        (EVIDENCE / 'failure-screen.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))
        raise
    finally:
        crash = adb('logcat', '-d', '-b', 'crash')
        (EVIDENCE / 'crash.log').write_text(crash)
        if 'FATAL EXCEPTION' in crash:
            raise AssertionError('Android crash buffer is not empty')


if __name__ == '__main__':
    main()
