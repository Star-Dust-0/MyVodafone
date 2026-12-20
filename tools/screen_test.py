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


def fill(index, value):
    nodes = [n for n in tree().iter('node') if n.get('class') == 'android.widget.EditText']
    bounds = [int(v) for v in re.findall(r'\d+', nodes[index].get('bounds'))]
    shell('input', 'tap', (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
    shell('input', 'text', value)


def swipe(x1, y1, x2, y2, duration=370):
    shell('input', 'swipe', x1, y1, x2, y2, duration)
    time.sleep(0.4)


def back():
    shell('input', 'keyevent', 'KEYCODE_BACK')
    time.sleep(0.35)


def dismiss_system_dialogs():
    """A cold emulator sometimes puts an unrelated "isn't responding" dialog over everything."""
    for label in ('Wait', 'Close app', 'انتظار', 'إغلاق التطبيق'):
        try:
            nodes = [n for n in tree().iter('node') if n.get('text') == label]
        except Exception:
            return
        for node in nodes:
            bounds = [int(v) for v in re.findall(r'\d+', node.get('bounds'))]
            shell('input', 'tap', (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
            time.sleep(1)


def launch():
    shell('am', 'force-stop', APP)
    time.sleep(1)
    shell('am', 'start', '-W', '-n', f'{APP}/.MainActivity')
    time.sleep(1)


def open_sign_in(name):
    """Starts the app and retries once if the system, not the app, was in the way."""
    launch()
    try:
        shot(f'{name}-01-signin', 'تسجيل الدخول')
    except AssertionError:
        dismiss_system_dialogs()
        launch()
        shot(f'{name}-01-signin', 'تسجيل الدخول')


def mode(name, night):
    shell('am', 'force-stop', APP)
    shell('cmd', 'uimode', 'night', 'yes' if night else 'no')
    time.sleep(2)
    dismiss_system_dialogs()
    open_sign_in(name)
    fill(0, '01012345678')
    fill(1, 'demo1234')
    shell('input', 'keyevent', '111')
    time.sleep(0.4)
    tap('دخول')
    shot(f'{name}-03-home', 'الباقة الحالية')
    tab('الباقة')
    shot(f'{name}-04-plan', 'نظام الحساب')
    # The button sits under the allowance cards, so the page has to scroll to reach it.
    swipe(412, 1200, 412, 500)
    time.sleep(0.6)
    tap('إدارة الباقة على موقع ڤودافون')
    time.sleep(14)
    shot(f'{name}-04b-manage-plan', 'إدارة الباقة')
    tap('رجوع', attribute='content-desc')
    wait_for('نظام الحساب')
    tab('الخدمات')
    shot(f'{name}-05-services', 'خدمات خطك')
    # The site-only entries sit under the service cards, so the page scrolls to them.
    swipe(412, 1200, 412, 600)
    time.sleep(0.6)
    tap('شحن الرصيد')
    time.sleep(16)
    shot(f'{name}-05b-site-recharge', 'شحن الرصيد')
    tap('رجوع', attribute='content-desc')
    wait_for('شحن الرصيد')
    swipe(412, 1200, 412, 600)
    time.sleep(0.6)
    tap('تحويل الرصيد')
    time.sleep(16)
    shot(f'{name}-05c-site-transfer', 'تحويل الرصيد')
    tap('رجوع', attribute='content-desc')
    wait_for('شحن الرصيد')
    tab('المزيد')
    shot(f'{name}-06-more', 'إدارة الحساب')
    tap('مظهر التطبيق')
    wait_for('حسب النظام')
    shot(f'{name}-07-appearance', 'حسب النظام')
    back()
    wait_for('إدارة الحساب')
    tap('تسجيل الخروج')
    question = 'هل تريد تسجيل الخروج؟ هتحتاج تدخل رقمك وكلمة المرور تاني.'
    wait_for(question)
    shot(f'{name}-08-signout', question)
    tap('إلغاء')
    wait_for('إدارة الحساب')
    back()
    wait_for('الباقة الحالية')


def capture_plan_variant(name, variant):
    """The plan tab with the other fixture: the same line, without the counters it does not carry."""
    shell('am', 'force-stop', APP)
    shell('am', 'start', '-W', '-n', f'{APP}/.MainActivity', '--es', 'demo_variant', variant)
    wait_for('تسجيل الدخول')
    fill(0, '01012345678')
    fill(1, 'demo1234')
    shell('input', 'keyevent', '111')
    time.sleep(0.4)
    tap('دخول')
    wait_for('الباقة الحالية')
    tab('الباقة')
    shot(f'{name}-09-plan-{variant}', 'نظام الحساب')


def exercise_gestures():
    shell('dumpsys', 'gfxinfo', APP, 'reset')
    swipe(220, 620, 630, 620)
    wait_for('نظام الحساب')
    swipe(630, 620, 220, 620)
    wait_for('الباقة الحالية')
    tab('المزيد')
    wait_for('إدارة الحساب')
    # Gestural navigation is enabled, so an edge swipe invokes the platform back callback.
    swipe(822, 755, 425, 760)
    wait_for('الباقة الحالية')
    (EVIDENCE / 'gesture-frame-stats.txt').write_text(shell('dumpsys', 'gfxinfo', APP))


def scroll_window(package):
    """One identical vertical scroll gesture, measured on its own."""
    shell('dumpsys', 'gfxinfo', package, 'reset')
    swipe(412, 1000, 412, 560)
    time.sleep(0.9)
    swipe(412, 560, 412, 1000)
    time.sleep(0.9)
    return shell('dumpsys', 'gfxinfo', package)


def baseline():
    """Measure the same scroll gesture on a stock system app in this same emulator."""
    shell('am', 'start', '-a', 'android.settings.SETTINGS')
    time.sleep(4)
    text = scroll_window('com.android.settings')
    (EVIDENCE / 'system-baseline-frame-stats.txt').write_text(text)
    shell('am', 'force-stop', 'com.android.settings')
    return text


def performance_report(app_text, app_scroll_text, system_text):
    lines = ['Rendering comparison from the same Android 35 emulator session.', '',
             'A. Full flow (tab slide, tap, dialog open, edge-back gesture):', '']
    for label, text in (('MyVodafone', app_text),):
        total = re.search(r'Total frames rendered: (\d+)', text)
        janky = re.search(r'Janky frames: (\d+) \((\d+\.\d+)%\)', text)
        median = re.search(r'50th percentile: (\d+)ms', text)
        gpu = re.search(r'50th gpu percentile: (\d+)ms', text)
        lines.append(f'{label}: frames {total.group(1) if total else "n/a"}, '
                     f'janky {janky.group(1) + " (" + janky.group(2) + "%)" if janky else "n/a"}, '
                     f'median {median.group(1) + "ms" if median else "n/a"}, '
                     f'median GPU {gpu.group(1) + "ms" if gpu else "n/a"}')
    lines += ['', 'B. One identical vertical scroll gesture on the heaviest screen:', '']
    for label, text in (('MyVodafone home', app_scroll_text), ('Stock system Settings', system_text)):
        total = re.search(r'Total frames rendered: (\d+)', text)
        janky = re.search(r'Janky frames: (\d+) \((\d+\.\d+)%\)', text)
        median = re.search(r'50th percentile: (\d+)ms', text)
        gpu = re.search(r'50th gpu percentile: (\d+)ms', text)
        lines.append(f'{label}: frames {total.group(1) if total else "n/a"}, '
                     f'janky {janky.group(1) + " (" + janky.group(2) + "%)" if janky else "n/a"}, '
                     f'median {median.group(1) + "ms" if median else "n/a"}, '
                     f'median GPU {gpu.group(1) + "ms" if gpu else "n/a"}')
    scroll_frames = re.search(r'Total frames rendered: (\d+)', app_scroll_text)
    if not scroll_frames or int(scroll_frames.group(1)) < 15:
        lines += ['', 'Caveat: the home screen recorded very few frames in the scroll window, '
                      'so it may not have scrolled; treat section B as inconclusive.']
    lines += ['', 'The system app is the reference for this emulator: it renders with no app code of ours involved.']
    (EVIDENCE / 'performance-comparison.txt').write_text('\n'.join(lines) + '\n')
    print('\n'.join(lines))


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
    shell('input', 'keyevent', '3')
    time.sleep(5)
    dismiss_system_dialogs()
    try:
        mode('light', False)
        capture_plan_variant('light', 'subscribed')
        mode('dark', True)
        exercise_gestures()
        tab('الرئيسية')
        time.sleep(1)
        app_scroll_text = scroll_window(APP)
        (EVIDENCE / 'scroll-frame-stats.txt').write_text(app_scroll_text)
        system_text = baseline()
        performance_report((EVIDENCE / 'gesture-frame-stats.txt').read_text(), app_scroll_text, system_text)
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
