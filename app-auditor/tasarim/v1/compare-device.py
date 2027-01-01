"""Compare original, unmasked Compose captures with the approved v1.3 design PNGs."""
from pathlib import Path
from hashlib import sha256
from zipfile import ZipFile
from io import BytesIO
from PIL import Image, ImageChops, ImageStat, ImageDraw
import argparse, json, re, shutil
from html import escape

base = Path(__file__).resolve().parent
args = argparse.ArgumentParser()
args.add_argument('captures', type=Path)
args.add_argument('out', type=Path)
args.add_argument('--reference', type=Path, default=base.parent/'exports/v1.3/MASWE-Auditor/MASWE-v1.3-packages.zip')
opts = args.parse_args()
out = opts.out
out.mkdir(exist_ok=True, parents=True)
for key in ['reference','implementation','diff','side-by-side','reports']:
    (out/key).mkdir(exist_ok=True)
paths = {}
for f in sorted(opts.captures.glob('S*.png')):
    sid = f.stem.split('-')[0]
    # Keep the historic empty-state probe separately. S14 in the design has three resolved topics.
    if f.name == 'S14-active-dashboard.png' and (opts.captures/'S14-atlas.png').exists():
        continue
    if sid in paths:
        raise ValueError(f'Duplicate capture {sid}: {paths[sid]} vs {f}')
    paths[sid] = f
expected = json.loads((base/'mobile-reference-v1.3.json').read_text())
assert set(paths) <= set(expected)
reports = {}
test_source=(base.parent.parent/'src/androidTest/java/com/hasantuncay/mobsec/auditor/AuditDeviceTest.kt').read_text()

# The app draws platform insets. No offsets, masks, crops or resizing in comparison.
# Identical pixels are required for pixel equality. With unmatched fixture content
# or system bars no automatic similarity score can establish acceptance.
with ZipFile(opts.reference) as outer:
    assert outer.testzip() is None
    for entry in outer.namelist():
        with ZipFile(BytesIO(outer.read(entry))) as group:
            for meta in json.loads(group.read('manifest.json')):
                sid = meta['id']
                ref = group.read(meta['file'])
                assert sid not in reports and sha256(ref).hexdigest()==expected[sid]
                (out/'reference'/f'{sid}.png').write_bytes(ref)
                report = reports[sid] = dict(id=sid, screen=meta['screen'], label=meta['label'],
                    route=meta['prototypeRoute'], trigger=meta['action'], expected=meta['expectedState'],
                    referenceSha256=expected[sid], design='1.3', dialogComposite=False, capture='Compose · API 36 · TR · 480 dpi',
                    status='MISSING_IMPLEMENTATION', equivalentFixture=False)
                if sid not in paths:
                    continue
                source = paths[sid]
                shutil.copyfile(source, out/'implementation'/f'{sid}.png')
                a = Image.open(BytesIO(ref)).convert('RGB')
                b = Image.open(source).convert('RGB')
                preceding = test_source.partition('"'+source.name+'"')[0]
                methods = re.findall(r'@Test\s+fun\s+(\w+)\(', preceding)
                report.update(test=methods[-1] if methods and len(preceding) < len(test_source) else None,
                    dialogComposite=('captureDialogContent("'+source.name+'"') in test_source,
                    nativeSha256=sha256(source.read_bytes()).hexdigest(), file=source.name,
                    implementationSize=b.size, referenceSize=a.size, status='PROFILE_MISMATCH')
                if a.size != b.size:
                    continue
                w,h = a.size
                diff = ImageChops.difference(a,b)
                diff.save(out/'diff'/f'{sid}.png',compress_level=1)
                pair = Image.new('RGB',(2*w,h))
                pair.paste(a);pair.paste(b,(w,0))
                pair.save(out/'side-by-side'/f'{sid}.png',compress_level=1)
                report.update(status='REVIEW_REQUIRED' if diff.getbbox() else 'MATCH',
                    pixelEqual=diff.getbbox() is None, meanAbsoluteRGB=ImageStat.Stat(diff).mean,
                    note='Native insets, typography and sample data may differ. Dialog captures composite Compose roots.')
                (out/'reports'/f'{sid}.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
assert set(reports)==set(expected)
cards=[]
for i,sid in enumerate(sorted(reports)):
    m=reports[sid]
    if i%16==0:
        sheet=Image.new('RGB',(4*356,4*414),'#e5ecec')
        pen=ImageDraw.Draw(sheet)
    x,y=(i%4)*356,((i%16)//4)*414
    pen.text((x+6,y+4),sid+'  '+m['screen'],fill='#073a40')
    pair=out/'side-by-side'/f'{sid}.png'
    if 'meanAbsoluteRGB' in m and pair.exists():
        with Image.open(pair) as image:
            image.thumbnail((348,384))
            sheet.paste(image,(x+4,y+21))
    if (i+1)%16==0 or i+1==len(reports):
        sheet.save(out/f'overview-{1+i//16}.png')
    title=escape(sid+' · '+m['label'])
    cards.append(f'<option value="{sid}">{title}</option>')
(out/'report.json').write_text(json.dumps(dict(sorted(reports.items())),indent=2,ensure_ascii=False))
(out/'index.html').write_text('''<!doctype html><html lang="tr"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>MASWE Auditor · Android karşılaştırması</title>
<style>
*{box-sizing:border-box}body{margin:0;font:15px/1.5 system-ui;background:#edf3f3;color:#10272c}
header{padding:14px 3vw;background:#073a40;color:white;display:flex;flex-wrap:wrap;align-items:center;gap:10px}
strong{margin-right:auto}select,button{font:inherit;max-width:100%;padding:9px;border:0;background:white;color:#084645;border-radius:9px}
button{cursor:pointer}main{padding:0 3vw 20px}section{display:flex;gap:14px;flex-wrap:wrap}article{flex:1;min-width:min(100%,270px);max-width:520px}
img{width:100%;display:block}h2{font-size:16px}a{color:inherit}p{max-width:1024px}
</style><header><strong>MASWE Auditor · Android</strong><button id="prev" aria-label="Önceki">←</button>
<select id="state" aria-label="Durum">'''+''.join(cards)+'''</select><button id="next" aria-label="Sonraki">→</button></header>
<main><p><a id="prototype">Prototipte aç</a> · <a id="detail">Durum raporu</a></p>
<p id="scenario"></p>
<div id="result"></div><section id="images"></section><p>Görüntüleri özgün boyutta açmak için üzerine dokunun. Sistem boşlukları, yazı çizimi ve örnek veriler karşılaştırmaya dahildir. Diyaloglarda Compose katmanları birleştirilmiştir.</p><a href="report.json">Tüm ölçümler</a></main>
<script>const rows='''+json.dumps(reports).replace('<',r'\u003c')+''';
const choose=document.querySelector('select');
function show(){
 const id=choose.value,m=rows[id];
 document.querySelector('#scenario').textContent=m.trigger+' → '+m.expected;
 document.querySelector('#prototype').href='../../../MASWE-Auditor.html'+m.route;
 document.querySelector('#detail').href='reports/'+id+'.json';
 document.querySelector('#detail').hidden=!m.meanAbsoluteRGB;
 const status={REVIEW_REQUIRED:'Görsel inceleme gerekli',MATCH:'Pikseller eşleşti',PROFILE_MISMATCH:'Boyutlar farklı',MISSING_IMPLEMENTATION:'Android görüntüsü eksik'};
 document.querySelector('#result').textContent=status[m.status]+(m.meanAbsoluteRGB?' · Ortalama mutlak RGB farkı '+m.meanAbsoluteRGB.map(x=>x.toFixed(2)).join(' / '):'');
 const photos=document.querySelector('#images');photos.replaceChildren();
 for(const [folder,title] of [['reference','Tasarım v1.3'],['implementation','Android · Compose'],['diff','Fark haritası']]){
  if(folder==='implementation'&&!m.file||folder==='diff'&&!m.meanAbsoluteRGB)continue;
  const node=document.createElement('article'),path=folder+'/'+id+'.png';
  node.innerHTML='<h2>'+title+'</h2><a href="'+path+'"><img alt="'+title+'" src="'+path+'"></a>';
  photos.append(node);
 }
 history.replaceState(null,'','#'+id);
}
choose.value=Object.hasOwn(rows,location.hash.slice(1))?location.hash.slice(1):'S14';
for(const [key,n] of [['prev',-1],['next',1]])document.getElementById(key).onclick=()=>{choose.selectedIndex=(choose.selectedIndex+n+choose.length)%choose.length;show()};
choose.onchange=show;show();</script></html>''')
print(len(paths), 'captures',sum('meanAbsoluteRGB' in m for m in reports.values()),'comparisons')
print('Missing',sorted(set(expected)-paths.keys()))
if any('meanAbsoluteRGB' not in m for m in reports.values()):
    raise SystemExit('Incomplete comparison')
