"""Builds the demo apps for the README screenshots with the plain SDK tools (no Gradle): build_demo.py <output folder>"""
import glob, os, shutil, subprocess, sys, urllib.request, datetime, random
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.abspath(sys.argv[1])
WORK = os.path.abspath('out/demo')
SDK = os.environ.get('ANDROID_HOME') or os.environ['ANDROID_SDK_ROOT']
vkey = lambda p: [int(x) if x.isdigit() else 0 for x in os.path.basename(p).replace('android-', '').split('.')]
BT = sorted((d for d in glob.glob(SDK + '/build-tools/*') if '-' not in os.path.basename(d)), key=vkey)[-1]
JAR = sorted((d for d in glob.glob(SDK + '/platforms/android-*') if d.split('android-')[-1].isdigit()), key=vkey)[-1] + '/android.jar'
print(BT, JAR)

def run(*a):
    r = subprocess.run(a, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    if r.returncode:
        print(' '.join(a[:6]), '\n', r.stdout); sys.exit(1)

# package, name, colour, icon (24x24 path), kind
APPS = [
    ('demo.tunes', 'Tunes', '#E3008C', 'M9 3v10.6A4 4 0 1 0 11 17V7h6V3z', 'audio'),
    ('demo.stardrift', 'Star Drift', '#1B1464', 'M12 2l2.6 6.6L21 9.3l-5 4.4L17.6 21 12 17.2 6.4 21 8 13.7 3 9.3l6.4-.7z', 'game'),
    ('demo.blockcity', 'Block City', '#D35400', 'M4 13h7v7H4z M13 13h7v7h-7z M8.5 4h7v7h-7z', 'game'),
    ('demo.tinygolf', 'Tiny Golf', '#2E8B57', 'M9 2l9 4.5L11 10v8h-2z M5 19h12v2H5z', 'game'),
    ('demo.wordgarden', 'Word Garden', '#6A3FB5', 'M12 3c3 3 3 6 0 9-3-3-3-6 0-9z M5 9c4 0 6 2 6 6-4 0-6-2-6-6z M19 9c0 4-2 6-6 6 0-4 2-6 6-6z M11 15h2v6h-2z', 'game'),
    ('demo.chatter', 'Chatter', '#00A37A', 'M4 4h16v12H10l-5 4v-4H4z', 'app'),
    ('demo.postbox', 'Postbox', '#2B6CB0', 'M3 6h18v1.5l-9 5.5-9-5.5z M3 9.8l9 5.5 9-5.5V18H3z', 'app'),
    ('demo.seed', 'Demo data', '#555555', 'M4 4h16v16H4z', 'seed'),
]
PHOTOS = [  # Lorem Picsum ids, album, days ago, hour
    (1015, 'Camera', 0, 8), (1016, 'Camera', 0, 8), (237, 'Camera', 0, 7), (1043, 'Camera', 0, 7), (1018, 'Camera', 0, 7),
    (1036, 'Camera', 1, 17), (1039, 'Camera', 1, 16), (1040, 'Camera', 1, 15), (1003, 'Camera', 1, 12), (1069, 'Camera', 1, 11), (1080, 'Camera', 1, 10),
    (10, 'Summer trip', 3, 18), (15, 'Summer trip', 3, 17), (16, 'Summer trip', 3, 16), (28, 'Summer trip', 3, 15), (29, 'Summer trip', 3, 14), (37, 'Summer trip', 3, 12), (49, 'Summer trip', 3, 11),
    (57, 'City', 5, 19), (58, 'City', 5, 18), (74, 'City', 5, 17), (76, 'City', 5, 16), (88, 'City', 5, 14),
    (102, 'Food', 20, 13), (292, 'Food', 20, 12), (312, 'Food', 21, 11), (429, 'Food', 22, 11), (1025, 'Camera', 23, 10), (1074, 'Camera', 24, 10), (1084, 'Camera', 25, 10),
]

# Contact number -> Lorem Picsum id
FACES = {0: 1025, 1: 1039, 2: 237, 3: 152, 5: 1062, 6: 433, 8: 582, 9: 106, 11: 1074, 12: 1015, 14: 593, 16: 429}

def icon_xml(path, color, tint):
    # 24x24 glyph in the middle of the 108dp adaptive icon layer
    return f'''<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
<group android:translateX="32" android:translateY="32" android:scaleX="1.83" android:scaleY="1.83"><path android:fillColor="{tint}" android:pathData="{path}"/></group></vector>'''

def cover(i, path):
    """An abstract album cover: soft circles over two colours."""
    r = random.Random(i * 7 + 3)
    pal = [('#0B486B', '#F56217'), ('#41295A', '#F07C82'), ('#134E5E', '#F2C14E'), ('#1F1C2C', '#9D8DF1'), ('#CB2D3E', '#FFD3A5'), ('#00416A', '#7DE2D1')][i % 6]
    c = [tuple(int(h[j:j + 2], 16) for j in (1, 3, 5)) for h in pal]
    im = Image.new('RGB', (640, 640))
    for y in range(640):
        t = y / 639
        ImageDraw.Draw(im).line([(0, y), (640, y)], fill=tuple(int(c[0][k] * (1 - t) + c[1][k] * t * 0.8) for k in range(3)))
    lay = Image.new('RGBA', im.size, (0, 0, 0, 0)); d = ImageDraw.Draw(lay)
    for _ in range(5):
        x, y, s = r.randint(40, 600), r.randint(40, 600), r.randint(60, 230)
        d.ellipse([x - s, y - s, x + s, y + s], fill=c[r.randint(0, 1)] + (90,))
    d.ellipse([220, 150, 420, 350], fill=(255, 255, 255, 210))
    lay = lay.filter(ImageFilter.GaussianBlur(1.2))
    im.paste(lay, (0, 0), lay)
    im.save(path, quality=88)

def build(pkg, name, color, path, kind, dex):
    d = f'{WORK}/{pkg}'; shutil.rmtree(d, ignore_errors=True)
    for s in ('res/drawable', 'res/drawable-nodpi', 'res/mipmap-anydpi-v26', 'res/values', 'assets'): os.makedirs(f'{d}/{s}')
    w = lambda p, t: open(f'{d}/{p}', 'w', encoding='utf-8').write(t)
    w('res/drawable/fg.xml', icon_xml(path, color, '#FFFFFF'))
    w('res/values/v.xml', f'<resources><string name="n">{name}</string><color name="bg">{color}</color></resources>')
    w('res/mipmap-anydpi-v26/ic.xml', '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@color/bg"/><foreground android:drawable="@drawable/fg"/><monochrome android:drawable="@drawable/fg"/></adaptive-icon>')
    perms, extra, cat = '', '', ''
    if kind == 'game': cat = 'android:appCategory="game"'
    if kind == 'audio':
        cat = 'android:appCategory="audio"'
        for i in range(6): cover(i, f'{d}/res/drawable-nodpi/cover{i}.jpg')
        perms = '<uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>'
        extra = '<service android:name="demo.TunesService" android:exported="true" android:foregroundServiceType="mediaPlayback"><intent-filter><action android:name="android.media.browse.MediaBrowserService"/></intent-filter></service>'
    if kind == 'seed':
        perms = ''.join(f'<uses-permission android:name="android.permission.{p}"/>' for p in
                        ('READ_CONTACTS', 'WRITE_CONTACTS', 'READ_CALENDAR', 'WRITE_CALENDAR', 'READ_CALL_LOG', 'WRITE_CALL_LOG', 'READ_SMS', 'SEND_SMS', 'READ_MEDIA_IMAGES'))
        os.makedirs(f'{d}/assets/photos')
        today = datetime.datetime.now().replace(minute=0, second=0, microsecond=0)
        n = 0
        for pid, album, ago, hour in reversed(PHOTOS):
            try:
                req = urllib.request.Request(f'https://picsum.photos/id/{pid}/1600/1200.jpg', headers={'User-Agent': 'demo-screenshots'})
                raw = f'{WORK}/p.jpg'; open(raw, 'wb').write(urllib.request.urlopen(req, timeout=40).read())
                im = Image.open(raw).convert('RGB')
            except Exception as e:
                print('photo', pid, e); continue
            ex = Image.Exif(); t = (today - datetime.timedelta(days=ago)).replace(hour=hour, minute=n % 60)
            ex[0x0132] = t.strftime('%Y:%m:%d %H:%M:%S'); ex.get_ifd(0x8769).update({0x9003: ex[0x0132], 0x9011: '+00:00'})
            im.save(f'{d}/assets/photos/{n:02d}_{album}.jpg', quality=90, exif=ex); n += 1
        print(n, 'photos')
        # Contact pictures: animals and places, never real people
        os.makedirs(f'{d}/assets/faces')
        for i, pid in FACES.items():
            try:
                req = urllib.request.Request(f'https://picsum.photos/id/{pid}/600/600.jpg', headers={'User-Agent': 'demo-screenshots'})
                open(f'{d}/assets/faces/{i}.jpg', 'wb').write(urllib.request.urlopen(req, timeout=40).read())
            except Exception as e: print('face', pid, e)
    launcher = '' if kind == 'seed' else '<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>'
    act = 'demo.SeedActivity' if kind == 'seed' else 'demo.DemoActivity'
    w('AndroidManifest.xml', f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{pkg}" android:versionCode="1" android:versionName="1">
<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="30"/><uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>{perms}
<application android:label="@string/n" android:icon="@mipmap/ic" {cat} android:theme="@android:style/Theme.Material.NoActionBar">
<activity android:name="{act}" android:exported="true">{launcher}</activity>{extra}</application></manifest>''')
    run(f'{BT}/aapt2', 'compile', '--dir', f'{d}/res', '-o', f'{d}/res.zip')
    run(f'{BT}/aapt2', 'link', '-o', f'{d}/u.apk', '-I', JAR, '--manifest', f'{d}/AndroidManifest.xml', '-A', f'{d}/assets', f'{d}/res.zip')
    subprocess.check_call(['zip', '-q', '-j', f'{d}/u.apk', dex])
    run(f'{BT}/zipalign', '-f', '4', f'{d}/u.apk', f'{d}/a.apk')
    run(f'{BT}/apksigner', 'sign', '--ks', f'{WORK}/k.jks', '--ks-pass', 'pass:demo123', '--out', f'{OUT}/{pkg}.apk', f'{d}/a.apk')
    print(pkg, os.path.getsize(f'{OUT}/{pkg}.apk') // 1024, 'KB')

os.makedirs(WORK, exist_ok=True); os.makedirs(OUT, exist_ok=True)
run('keytool', '-genkeypair', '-keystore', f'{WORK}/k.jks', '-storepass', 'demo123', '-keypass', 'demo123', '-alias', 'demo', '-keyalg', 'RSA', '-dname', 'CN=Demo', '-validity', '1000')
run('javac', '-source', '11', '-target', '11', '-encoding', 'UTF-8', '-cp', JAR, '-d', f'{WORK}/classes', *glob.glob(HERE + '/java/demo/*.java'))
os.makedirs(f'{WORK}/dex', exist_ok=True)
run(f'{BT}/d8', '--min-api', '26', '--lib', JAR, '--output', f'{WORK}/dex', *glob.glob(f'{WORK}/classes/**/*.class', recursive=True))
for a in APPS: build(*a, f'{WORK}/dex/classes.dex')
