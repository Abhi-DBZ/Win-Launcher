"""Takes the README screenshots on a running emulator: shoot.py <apk folder> <output folder>"""
import glob, json, os, re, subprocess, sys, time, traceback
import xml.etree.ElementTree as ET
from xml.sax.saxutils import escape

APKS, OUT = sys.argv[1], sys.argv[2]
os.makedirs(OUT + '/debug', exist_ok=True)
PKG = 'com.winlauncher.app'
W, H = 1080, 2340

def adb(*a, check=False, timeout=90, binary=False):
    try: r = subprocess.run(['adb', *a], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=timeout)
    except subprocess.TimeoutExpired: print('TIMEOUT', a[:5]); return b'' if binary else ''
    if check and r.returncode: print('FAILED', a, r.stdout[-400:])
    return r.stdout if binary else r.stdout.decode('utf-8', 'replace')
def sh(cmd, **k): return adb('shell', cmd, **k)
def shot(name):
    p = f'{OUT}/{name}.png'
    with open(p, 'wb') as f: subprocess.run(['adb', 'exec-out', 'screencap', '-p'], stdout=f, timeout=60)
    print('shot', name, os.path.getsize(p))

def nodes(tries=3):
    for _ in range(tries):
        sh('rm -f /sdcard/ui.xml'); sh('uiautomator dump /sdcard/ui.xml', timeout=40)
        x = adb('exec-out', 'cat', '/sdcard/ui.xml')
        if '<hierarchy' in x:
            try: return [n.attrib for n in ET.fromstring(x[x.index('<'):]).iter('node')]
            except ET.ParseError: pass
        time.sleep(1)
    return []
def find(text, exact=True, last=False):
    t = text.lower(); hit = []
    for n in nodes():
        for v in (n.get('text', ''), n.get('content-desc', '')):
            if v.lower() == t or (not exact and t in v.lower()):
                a = list(map(int, re.findall(r'\d+', n['bounds'])))
                if a[2] > a[0] and a[3] > a[1]: hit.append(((a[0] + a[2]) // 2, (a[1] + a[3]) // 2))
    return (hit[-1] if last else hit[0]) if hit else None
def tap(text, exact=True, last=False, hold=False):
    p = find(text, exact, last)
    if not p:
        print('NOT FOUND', text, [n.get('text') or n.get('content-desc') for n in nodes() if n.get('text') or n.get('content-desc')][:60]); return False
    x, y = p
    sh(f'input swipe {x} {y} {x} {y} 900' if hold else f'input tap {x} {y}'); time.sleep(2.2); return True
def swipe(x1, y1, x2, y2, ms=250): sh(f'input swipe {x1} {y1} {x2} {y2} {ms}'); time.sleep(1.6)
def next_page(): swipe(950, 1500, 130, 1500)

# ---------------------------------------------------------------- Win Launcher's saved settings

def prefs(name, values):
    o = ["<?xml version='1.0' encoding='utf-8' standalone='yes' ?>", '<map>']
    for k, v in values.items():
        if isinstance(v, bool): o.append(f'<boolean name="{k}" value="{str(v).lower()}" />')
        elif isinstance(v, int): o.append(f'<{"int" if -2**31 <= v < 2**31 else "long"} name="{k}" value="{v}" />')
        elif isinstance(v, (set, list)): o.append(f'<set name="{k}">' + ''.join(f'<string>{escape(x)}</string>' for x in v) + '</set>')
        else: o.append(f'<string name="{k}">' + escape(v, {'\n': '&#10;', '\t': '&#9;'}) + '</string>')
    open('/tmp/p.xml', 'w', encoding='utf-8').write('\n'.join(o + ['</map>']))
    d = f'/data/data/{PKG}/shared_prefs'
    adb('push', '/tmp/p.xml', '/data/local/tmp/p.xml')
    sh(f'mkdir -p {d}; cp /data/local/tmp/p.xml {d}/{name}.xml; U=$(stat -c %u /data/data/{PKG}); chown -R $U:$U {d}; chmod 771 {d}; chmod 660 {d}/{name}.xml; restorecon -R {d}')

def calm():
    """Closes "app isn't responding" boxes; a slow test phone shows them for its own apps"""
    for _ in range(3):
        p = find('Wait') or find('Close app')
        if not p: return
        print('closed a system box'); sh(f'input tap {p[0]} {p[1]}'); time.sleep(2)

def rgb(h): v = 0xFF000000 | int(h, 16); return v - 2**32
def start(values, settle=5, music=True):
    sh(f'am force-stop {PKG}'); prefs('win_launcher', values); sh(f'am force-stop {PKG}')
    if music: sh('am start-foreground-service demo.tunes/demo.TunesService')  # the song starts over
    else: sh('am force-stop demo.tunes')
    sh(f'am start -n {PKG}/.MainActivity'); time.sleep(settle); calm()

def keys():
    """package -> app key, as Win Launcher names them"""
    out = {}
    for l in sh('cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER').split():
        if '/' in l:
            p, c = l.split('/', 1); out.setdefault(p, f'{p}/{p + c if c.startswith(".") else c}#0')
    return out

def setup():
    adb('root'); time.sleep(4); adb('wait-for-device')
    sh('settings put global hide_error_dialogs 1; settings put secure anr_show_background 0')
    sh(f'wm size {W}x{H}; wm density 440'); time.sleep(20)
    sh('settings put global auto_time 0; settings put global auto_time_zone 0; cmd alarm set-timezone Europe/Lisbon; setprop persist.sys.timezone Europe/Lisbon')
    sh('settings put system time_12_24 24; settings put system screen_off_timeout 1800000; svc power stayon true; cmd uimode night yes')
    sh("date $(date +%m%d)1024$(date +%Y)")
    sh('cmd overlay enable com.android.internal.systemui.navbar.gestural; settings put secure show_ime_with_hard_keyboard 0')
    sh('dumpsys battery unplug; dumpsys battery set status 3; dumpsys battery set level 78')
    print('network', adb('emu', 'network', 'speed', 'lte'), adb('emu', 'gsm', 'data', 'home'))
    for a in sorted(glob.glob(APKS + '/*.apk')): print(os.path.basename(a), adb('install', '-r', '-g', a, timeout=240).strip()[-60:])
    sh('appops set demo.seed WRITE_SMS allow')
    for op in ('WRITE_SETTINGS', 'GET_USAGE_STATS'): sh(f'appops set {PKG} {op} allow')
    sh(f'cmd notification allow_listener {PKG}/{PKG}.service.WinNotificationListener')
    print(sh(f'cmd package set-home-activity {PKG}/.MainActivity'))
    sh('am start -n demo.seed/demo.SeedActivity')
    for _ in range(40):
        log = sh('logcat -d -s DemoSeed')
        if 'ALL DONE' in log: break
        time.sleep(2)
    print(log[-3500:])
    sh('am start -n demo.tunes/demo.DemoActivity'); time.sleep(3)
    for pkg, i, title, text in (('demo.chatter', 1, 'Maya Chen', 'See you at 12 by the boathouse!'), ('demo.postbox', 1, 'Nora Lind', 'Train tickets: 9:40, platform 3'),
                                ('demo.postbox', 2, 'Green Market', 'Your weekly box is on its way')):
        sh(f"am start -n {pkg}/demo.DemoActivity --ei id {i} --es title '{title}' --es text '{text}'"); time.sleep(1.5)
    # A few pictures for the photos tile, from the seeded ones
    d = f'/data/data/{PKG}/files/tile_photos'
    sh(f'mkdir -p {d}; n=0; for f in "/sdcard/Pictures/Summer trip/"*.jpg /sdcard/DCIM/Camera/IMG_2*.jpg; do cp "$f" {d}/p$n.jpg; n=$((n+1)); [ $n -ge 8 ] && break; done; U=$(stat -c %u /data/data/{PKG}); chown -R $U:$U /data/data/{PKG}/files; restorecon -R /data/data/{PKG}/files; ls {d}')
    prefs('win_weather', {'city': 'Lisbon', 'lat': '38.7223', 'lon': '-9.1393', 'use_location': False})
    prefs('photos', {'favourites': set(re.findall(r'_id=(\d+)', sh('content query --uri content://media/external/images/media --projection _id'))[::4])})

def main():
    setup()
    K = keys(); print(json.dumps(K, indent=0))
    people = [l.split('\t') for l in adb('exec-out', 'cat', '/data/data/demo.seed/files/people.tsv').splitlines() if '\t' in l]
    sh('pm uninstall demo.seed')
    g = lambda *ps: next((K[p] for p in ps if p in K), None)
    sms = g('com.google.android.apps.messaging', 'com.android.messaging', 'com.android.mms')
    phone, cal = g('com.google.android.dialer', 'com.android.dialer'), g('com.google.android.calendar', 'com.android.calendar')
    cam, maps, chrome = g('com.android.camera2', 'com.google.android.GoogleCamera'), g('com.google.android.apps.maps'), g('com.android.chrome')
    yt, files, clock = g('com.google.android.youtube'), g('com.google.android.documentsui', 'com.android.documentsui'), g('com.google.android.deskclock', 'com.android.deskclock')
    tiles = [('w:clock', 'Wide'), (sms, 'Medium'),
             ('w:people', 'Medium'), ('w:photos', 'Wide'),
             (phone, 'Small'), (cam, 'Small'), (cal, 'Medium'), ('w:weather', 'Medium'), (chrome, 'Small'), (maps, 'Small'),
             ('w:music', 'Wide'), ('w:games', 'Medium'),
             (K.get('demo.chatter'), 'Medium'), ('w:battery', 'Medium'), (K.get('demo.postbox'), 'Medium'),
             (yt, 'Small'), ('w:calc', 'Small'), ('w:notes', 'Medium'), ('w:storage', 'Medium'), (files, 'Small'), ('w:settings', 'Small')]
    now = int(time.time() * 1000)
    played = {'demo.stardrift': 1, 'demo.tinygolf': 20, 'demo.blockcity': 50, 'demo.wordgarden': 120}
    base = {
        'accent': rgb('0050EF'), 'columns': 6, 'tile_gap': 6, 'top_space': 8, 'onboarded': True, 'settings_tile_added': True, 'auto_update': False, 'win_status_bar': True,
        'messages_on': True, 'tile_art': True, 'haptics': 0, 'show_recents': False, 'tile_motion': 'flip', 'idle_tiles': False, 'music_library': 'demo.tunes',
        'tiles': json.dumps([{'id': i + 1, 'key': k, 'size': s} for i, (k, s) in enumerate(tiles) if k]),
        'people': json.dumps([{'lookup': a, 'name': b} for a, b in people[:12]]),
        'last_opened': '\n'.join(f'{K[p]}\t{now - h * 3600000}' for p, h in played.items() if p in K),
        'notes': json.dumps([{'id': 1, 'text': 'Picnic at the lake\nblanket, sandwiches, coffee, the blue frisbee', 'updated': now - 900000}]),
    }
    colours = dict(zip([k for k, _ in tiles], ['0050EF', '00A37A', 'E3008C', '0050EF', '008A00', '647687', 'D80073', '1BA1E2', 'FA6800', '60A917',
                                              '6A00FF', '107C10', '00ABA9', 'F0A30A', '2B6CB0', 'E51400', '76608A', 'F0A30A', '825A2C', '1BA1E2', '555555']))
    colourful = dict(base, customs=json.dumps({k: {'tileColor': rgb(v)} for k, v in colours.items() if k}))

    only = [x for x in os.environ.get('ONLY', '').replace(',', ' ').split() if x]
    def scene(name, go, values=base, music=True):
        if only and name not in only: return
        print('==', name)
        try:
            start(values, music=music)
            ok = go()
            if ok is False: shot('debug/' + name)
            else: shot(name)
        except Exception: traceback.print_exc()

    start(base, 12); shot('debug/first')  # weather loads, icons are drawn
    scene('start', lambda: time.sleep(6))
    scene('start-colours', lambda: time.sleep(3), colourful)
    def apps(): next_page(); time.sleep(1)
    scene('all-apps', apps, colourful)
    def letters(): apps(); return tap('c') or tap('b')
    scene('letters', letters)
    def menu(): apps(); return tap('Chatter', hold=True)
    scene('app-menu', menu)
    def pulled():
        for n, (y1, y2, ms) in enumerate(((900, 2000, 900), (1300, 2200, 1500), (600, 2200, 500))):
            swipe(540, y1, 540, y2, ms); shot(f'debug/pull{n}')
            if any(find(w, exact=False) for w in ('brightness', 'torch', 'all settings', 'clear all')):
                for _ in range(2):  # the test phone's own notices
                    q = find('Configure', exact=False)
                    if q: sh(f'input tap 980 {q[1] + 20}'); time.sleep(2)
                return True
            print('no action center', [x.get('text') or x.get('content-desc') for x in nodes() if x.get('text') or x.get('content-desc')][:50])
        return False
    scene('action-center', pulled, colourful)
    def opened(tile, *then):
        def go():
            if not tap(tile): return False
            time.sleep(2)
            for t in then:
                r = t()
                if r is False: return False
            time.sleep(1.5)
        return go
    scene('photos', opened('Photos'), colourful)
    scene('photos-albums', opened('Photos', next_page), colourful)
    def editor():
        # The big picture of the first day, then "edit" in the viewer's bar
        sh('input tap 320 900'); time.sleep(2.5); shot('debug/viewer')
        if not find('edit'): sh('input tap 540 1100'); time.sleep(1.5)
        return tap('edit')
    scene('photo-editor', opened('Photos', editor), colourful)
    scene('people', opened('People'), colourful)
    scene('contact-card', opened('People', lambda: tap('Ana Costa')), colourful)
    scene('games', opened('Games'), colourful)
    scene('music', opened('Music'), colourful)
    scene('music-library', opened('Music', next_page, next_page, lambda: time.sleep(2)), colourful)
    # The player is closed: its last song and queue should still show, and play should start it
    auto = {k: v for k, v in colourful.items() if k != 'music_library'}
    def texts(): return [x.get('text') or x.get('content-desc') for x in nodes() if x.get('text') or x.get('content-desc')]
    def closed():
        if opened('Music')() is False: return False
        shot('debug/music-closed-1'); print(texts())
        if not tap('Play'): return False
        time.sleep(3); shot('debug/music-closed-2'); print(texts())
        next_page(); print(texts()); next_page(); time.sleep(2); print(texts())
    scene('music-closed', closed, auto, music=False)
    name = 'Messages' if sms and 'google' in sms else 'Messaging'
    scene('messaging', opened(name), colourful)
    scene('conversation', opened(name, lambda: tap('Maya Chen')), colourful)
    scene('calendar', opened('Calendar'), colourful)
    def sizes():
        if not tap('Notes', hold=True): return False
        shot('debug/edit'); return tap('Change the size of', exact=False)
    scene('tile-sizes', sizes, colourful)
    scene('hold-menu', lambda: (swipe(540, 1500, 540, 1250, 600), sh('input swipe 300 2240 300 2240 900'), time.sleep(2))[0], colourful)
    open(OUT + '/debug/logcat.txt', 'w', encoding='utf-8').write(sh('logcat -d *:E')[-300000:])
    open(OUT + '/debug/crash.txt', 'w', encoding='utf-8').write(sh('logcat -b crash -d'))

main()
