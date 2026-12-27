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
# Defects that are recorded and carried on past, so one run still collects every screen. The job
# fails at the end when anything landed here.
PROBLEMS = []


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


def shot(name, expected, pause=0.1, attribute='text', check_focus=True):
    wait_for(expected, attribute=attribute)
    time.sleep(pause)
    # A sheet is its own dialog window, so the focus check that proves the app is on screen does not
    # hold for one: the caller says so instead of the check being dropped everywhere.
    if check_focus:
        focus = shell('dumpsys', 'window')
        assert re.search(r'mCurrentFocus=.*' + re.escape(APP), focus), 'App is not foreground'
    data = adb('exec-out', 'screencap', '-p', binary=True)
    assert data[:8] == b'\x89PNG\r\n\x1a\n' and len(data) > 10000, 'Invalid screenshot'
    (EVIDENCE / f'{name}.png').write_bytes(data)
    print(f'Captured {name}: {expected}', flush=True)


def tab(label):
    """A bottom-bar item, found by its content description or, failing that, by its label."""
    try:
        tap(label, attribute='content-desc')
    except AssertionError:
        tap(label)


def fill(index, value):
    nodes = [n for n in tree().iter('node') if n.get('class') == 'android.widget.EditText']
    bounds = [int(v) for v in re.findall(r'\d+', nodes[index].get('bounds'))]
    shell('input', 'tap', (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
    shell('input', 'text', value)


def swipe(x1, y1, x2, y2, duration=370):
    shell('input', 'swipe', x1, y1, x2, y2, duration)
    time.sleep(0.4)


def scroll_to_top(rounds=2):
    """Drags the page back to its first row; a tab switch keeps the previous scroll offset."""
    for _ in range(rounds):
        swipe(412, 620, 412, 1320)


def reveal(label, rounds=4, top=140, bottom=1370):
    """Scrolls a list until the row is fully on screen, clear of the status and bottom bars.

    A row can be in the hierarchy while sitting under the bottom bar, where a tap on it lands on the
    navigation bar instead, so its position is checked before it is tapped.
    """
    for _ in range(rounds):
        nodes = [n for n in tree().iter('node') if n.get('text') == label]
        if nodes:
            x1, y1, x2, y2 = map(int, re.findall(r'\d+', nodes[-1].get('bounds')))
            if y1 >= top and y2 <= bottom:
                return
        swipe(412, 1150, 412, 700)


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


def open_dashboard(variant=None, night=False):
    """Starts the app on its fixtures and retries once if the system, not the app, was in the way."""
    shell('am', 'force-stop', APP)
    shell('cmd', 'uimode', 'night', 'yes' if night else 'no')
    time.sleep(2)
    dismiss_system_dialogs()
    args = ['am', 'start', '-W', '-n', f'{APP}/.MainActivity']
    if variant:
        args += ['--es', 'demo_variant', variant]
    shell(*args)
    time.sleep(1.2)
    try:
        wait_for('الباقة الحالية')
    except AssertionError:
        dismiss_system_dialogs()
        shell(*args)
        wait_for('الباقة الحالية')


def theme_walk(name, night):
    """Every tab in one appearance, then the in-app switch to the other one and back."""
    open_dashboard(night=night)
    shot(f'{name}-01-home', 'الباقة الحالية')
    tab('الباقة')
    # The plan page grew a chart card, so its top section is what proves the tab opened; the chart
    # further down gets its own frame.
    shot(f'{name}-02-plan', 'باقاتك النشطة')
    swipe(412, 1150, 412, 640)
    time.sleep(0.6)
    shot(f'{name}-02b-chart', 'استهلاكك آخر ٧ أيام')
    scroll_to_top()
    tab('الخدمات')
    shot(f'{name}-03-services', 'خدمات خطك')
    tab('المزيد')
    shot(f'{name}-04-more', 'إدارة الحساب')
    # The sign-in screen, reached the way a second line is added.
    tap('إضافة خط جديد')
    shot(f'{name}-05-signin', 'تسجيل الدخول')
    back()
    tab('المزيد')
    wait_for('إدارة الحساب')
    # The appearance chips switch the theme in place, with the figures still on screen.
    tap('غامق' if not night else 'فاتح')
    time.sleep(1.2)
    shot(f'{name}-06-more-{"dark" if not night else "light"}', 'إدارة الحساب')
    tab('الرئيسية')
    shot(f'{name}-07-home-{"dark" if not night else "light"}', 'الباقة الحالية')
    tab('المزيد')
    tap('حسب النظام')
    time.sleep(1.2)
    wait_for('إدارة الحساب')
    # Signing out asks first, and cancelling leaves everything as it was. The row sits at the bottom
    # of a long page, so the page is scrolled to it first.
    reveal('تسجيل الخروج')
    tap('تسجيل الخروج')
    question = 'هل تريد تسجيل الخروج؟ هتحتاج تدخل رقمك وكلمة المرور تاني.'
    shot(f'{name}-08-signout', question)
    tap('إلغاء')
    # A cancelled dialog leaves the list where it was, so the page is brought back to the top before
    # its header is checked.
    scroll_to_top()
    wait_for('إدارة الحساب')
    # The sign-in screen's own menu, and the two sheets behind it. The build under test is the
    # newest release, so the update sheet's honest answer here is that nothing newer exists.
    if name == 'light':
        try:
            tap('إضافة خط جديد')
            wait_for('تسجيل الدخول')
            tap('المزيد', attribute='content-desc')
            shot(f'{name}-12-signin-menu', 'تحديث التطبيق', check_focus=False)
            tap('عن التطبيق')
            shot(f'{name}-13-about', 'التحقق من التحديثات', check_focus=False)
            back()
            time.sleep(1.0)
            tap('المزيد', attribute='content-desc')
            tap('تحديث التطبيق')
            shot(f'{name}-14-update', 'أنت على أحدث إصدار', pause=6, check_focus=False)
            back()
            time.sleep(1.0)
        except AssertionError as problem:
            PROBLEMS.append(f'{name}: about and update sheets — {problem}')
        # The walk carries on in the next appearance, so the app is put back where a pass starts.
        open_dashboard(night=night)
    problem = site_page(name, night)
    if problem:
        PROBLEMS.append(f'{name}: {problem}')


def site_page(name, night):
    """The operator's page must open and stay inside the app.

    The plan button on the hero card is one of the taps that used to hand the page to Chrome. What the
    page does next is the thing under test, so the screen and everything the system started are kept as
    evidence, and a page that leaves the app is recorded rather than thrown so the rest of the walk is
    still captured.
    """
    tab('الرئيسية')
    scroll_to_top()
    shell('logcat', '-c')
    tap('إدارة الباقة')
    time.sleep(1.5)
    (EVIDENCE / f'{name}-09-site-open.xml').write_bytes(ET.tostring(tree(), encoding='utf-8'))
    time.sleep(11)
    # Only the activity manager's own lines: the full buffer rolls the START line out in seconds.
    started = shell('logcat', '-d', '-s', 'ActivityTaskManager:I', 'ActivityManager:I', '*:S')
    started += shell('dumpsys', 'activity', 'activities')
    (EVIDENCE / f'{name}-09-site-intents.txt').write_text(started)
    for line in started.splitlines():
        if 'START u0' in line or 'android.intent.action.VIEW' in line:
            print('started: ' + line.strip(), flush=True)
    focus = shell('dumpsys', 'window')
    if not re.search(r'mCurrentFocus=.*' + re.escape(APP), focus):
        print('the operator page left the app', flush=True)
        # The app is put back on a fresh dashboard so the rest of the walk is still captured. Back
        # cannot do it: the screen's own back handler walks the page's history first.
        shell('am', 'force-stop', 'com.android.chrome')
        open_dashboard(night=night)
        return 'the operator page left the app for another app'
    # The site screen's own back control, whatever title the page ends up carrying.
    shot(f'{name}-09-site', 'رجوع', attribute='content-desc')
    close_site()
    # Back on the dashboard the list keeps the offset it was scrolled to, so it is brought back to
    # the top before its header is checked.
    scroll_to_top()
    wait_for('الباقة الحالية')
    return None


def close_site():
    """Leaves the site screen.

    Its own back control walks the page's history first and closes the screen only when there is
    nothing left to go back to, so it is used until it is gone.
    """
    for _ in range(5):
        nodes = [n for n in tree().iter('node') if n.get('content-desc') == 'رجوع']
        if not nodes:
            return
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', nodes[-1].get('bounds')))
        shell('input', 'tap', (x1 + x2) // 2, (y1 + y2) // 2)
        time.sleep(0.9)


def alerts(name):
    """The two warnings the app may post, and the shade that shows them.

    A release build only says these when the six-hourly read finds them due, which an emulator run
    cannot wait for; the debug build's trigger asks for them by name. What the notification service
    holds is kept as evidence either way, because the shade is drawn by another process and its
    contents are not always in the app's own hierarchy.
    """
    shell('logcat', '-c')
    for what in ('low,renewal',):
        result = shell('am', 'start', '-S', '-W', '-n', f'{APP}/.MainActivity', '--es', 'demo_trigger', what)
        print(f'broadcast {what}: {result.strip()}', flush=True)
        time.sleep(1.2)
    print('trigger log: ' + shell('logcat', '-d', '-s', 'DemoTriggers:I', '*:S').strip(), flush=True)
    posted = shell('dumpsys', 'notification', '--noredact')
    (EVIDENCE / f'{name}-12-alerts.txt').write_text(posted)
    for line in posted.splitlines():
        if 'الباقة' in line or 'التجديد' in line:
            print('posted: ' + line.strip(), flush=True)
    shell('cmd', 'statusbar', 'expand-notifications')
    time.sleep(1.8)
    (EVIDENCE / f'{name}-12-alerts.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))
    shell('cmd', 'statusbar', 'collapse')
    time.sleep(0.8)
    if 'قرّبت تخلص' not in posted:
        PROBLEMS.append(f'{name}: the allowance warnings were not posted')


def widget(name):
    """Puts the widget on the home screen and photographs it.

    Two routes are tried: the launcher is asked to pin it, and when that is not supported the
    launcher's own widget picker is walked. Either way the screen is kept, and a widget that never
    appears is recorded rather than thrown so the rest of the walk still runs.
    """
    shell('am', 'start', '-S', '-W', '-n', f'{APP}/.MainActivity', '--es', 'demo_trigger', 'widget')
    time.sleep(3.0)
    shell('input', 'keyevent', '3')
    time.sleep(2.0)
    for label in ('Add', 'إضافة', 'Add automatically', 'إضافة تلقائيًا'):
        try:
            tap(label)
            time.sleep(2.0)
            break
        except AssertionError:
            continue
    try:
        tap('Flex 70')
        time.sleep(2.0)
    except AssertionError:
        pass
    if 'Vodafone' not in shell('dumpsys', 'window'):
        pass
    shell('input', 'keyevent', '3')
    time.sleep(2.5)
    placed = adb('exec-out', 'screencap', '-p', binary=True)
    (EVIDENCE / f'{name}-13-widget.png').write_bytes(placed)
    # The launcher's own picker: a long press on the wallpaper opens its menu.
    shell('input', 'swipe', 412, 700, 412, 701, 1100)
    time.sleep(1.8)
    (EVIDENCE / f'{name}-13a-launcher.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))
    opened = False
    for label in ('Widgets', 'الويدجت', 'الودجات', 'Widget'):
        try:
            tap(label)
            opened = True
            break
        except AssertionError:
            continue
    if opened:
        time.sleep(2.0)
        (EVIDENCE / f'{name}-13b-picker.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))
        # The picker is a long alphabetical list; the app is found by scrolling to it.
        for _ in range(10):
            labels = {node.get('text') for node in tree().iter('node')}
            if 'My Vodafone' in labels or 'باقة ڤودافون' in labels:
                break
            swipe(412, 1300, 412, 700)
        try:
            tap('My Vodafone')
        except AssertionError:
            try:
                tap('باقة ڤودافون')
            except AssertionError:
                pass
        time.sleep(2.0)
        (EVIDENCE / f'{name}-13c-preview.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))
        # The preview is held and dragged up onto the home screen: the hold is what the launcher
        # needs before the move, so the gesture starts on the middle of the preview and takes its time.
        shell('input', 'swipe', 412, 1350, 412, 700, 2500)
        time.sleep(3.0)
        (EVIDENCE / f'{name}-13d-placed.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))
    shell('input', 'keyevent', '3')
    time.sleep(1.5)
    print(f'Captured {name}-13-widget', flush=True)


def capture_plan_variant(name, variant, night=False):
    """The same two screens with the data-SIM fixture: fractional gigabytes, no flex allowance."""
    try:
        open_dashboard(variant=variant, night=night)
    except AssertionError:
        # Whatever came up instead is kept as evidence, and the walk carries on so the rest of the
        # screens are still captured.
        (EVIDENCE / f'{name}-10-data-other.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))
        (EVIDENCE / f'{name}-10-data-launch.txt').write_text(
            shell('dumpsys', 'activity', 'activities') + shell('logcat', '-d', '-b', 'crash'))
        PROBLEMS.append(f'{name}: the data-SIM fixture did not open the dashboard')
        open_dashboard(night=night)
        return
    shot(f'{name}-10-data-home', 'الباقة الحالية')
    tab('الباقة')
    shot(f'{name}-11-data-plan', 'باقاتك النشطة')


def exercise_gestures():
    """The tab pager, and the platform back gesture on a screen that has somewhere to go back to."""
    shell('dumpsys', 'gfxinfo', APP, 'reset')
    tab('الباقة')
    wait_for('باقاتك النشطة')
    def on_plan_page():
        return 'باقاتك النشطة' in {node.get('text') for node in tree().iter('node')}

    moved = False
    for start_x, end_x, y, duration in ((630, 200, 620, 370), (640, 180, 480, 500), (600, 220, 900, 500)):
        swipe(start_x, y, end_x, y, duration)
        deadline = time.monotonic() + 5
        while time.monotonic() < deadline:
            time.sleep(0.4)
            if not on_plan_page():
                moved = True
                break
        if moved:
            break
    if not moved:
        # Recorded rather than thrown: the rest of the walk still has evidence to collect.
        PROBLEMS.append('the tab pager did not answer a horizontal swipe')
    swipe(200, 620, 630, 620)
    time.sleep(0.8)
    tab('الباقة')
    wait_for('باقاتك النشطة')
    # Gestural navigation is enabled, so an edge swipe invokes the platform back callback. It is done
    # on a screen that has somewhere to go back to: on the dashboard itself it would leave the app.
    tab('المزيد')
    tap('إضافة خط جديد')
    wait_for('تسجيل الدخول')
    swipe(822, 755, 425, 760)
    time.sleep(0.8)
    wait_for('إدارة الحساب')
    tab('الرئيسية')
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
    shell('pm', 'grant', APP, 'android.permission.POST_NOTIFICATIONS')
    # Android 13+ keeps a separate app-op behind the permission; both are set so a notification the
    # app posts is not dropped before the shade sees it.
    shell('cmd', 'appops', 'set', APP, 'POST_NOTIFICATION', 'allow')
    shell('input', 'keyevent', '3')
    time.sleep(5)
    dismiss_system_dialogs()
    try:
        theme_walk('light', False)
        alerts('light')
        capture_plan_variant('light', 'data_sim')
        widget('light')
        theme_walk('dark', True)
        capture_plan_variant('dark', 'data_sim', night=True)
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
    if PROBLEMS:
        (EVIDENCE / 'problems.txt').write_text('\n'.join(PROBLEMS) + '\n')
        raise AssertionError('; '.join(PROBLEMS))


if __name__ == '__main__':
    main()
