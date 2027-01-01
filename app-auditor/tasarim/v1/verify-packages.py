from pathlib import Path
from PIL import Image,ImageDraw,ImageChops,ImageStat
from io import BytesIO
from zipfile import ZipFile
import json,hashlib
base=Path(__file__).parent
version=json.loads((base.parent/'versions.json').read_text())[-1]
dst=base.parent/f'exports/v{version}/MASWE-Auditor'
out=base.parent/f'evidence/v{version}'
out.mkdir(exist_ok=True)
legacy=json.loads((base/'android-state-matrix.json').read_text())['states']
allrows=legacy+json.loads((base/'src/app/additional-scenarios.json').read_text())
source={r['id']:r for r in allrows}
def render(im,w):
 return im.resize((w,round(im.height*w/im.width)),Image.Resampling.LANCZOS)
thumbs=Image.new('RGB',(1300,13*291),'#dae1e2')
ink=ImageDraw.Draw(thumbs)
seen={}
pairs=[]
samples=['S14','S10','S53','S88','S70','S91']
preview=Image.new('RGB',(1227,1758),'#dae1e2')
with ZipFile(dst/f'MASWE-v{version}-packages.zip') as outer:
 assert not outer.testzip()
 for path in outer.namelist():
  with ZipFile(BytesIO(outer.read(path))) as z:
   assert not z.testzip()
   for f in ['scenarios.json','tokens.css','comparison-instructions.md']:assert z.read(f).strip()
   meta=json.loads(z.read('manifest.json'))
   assert 1<=len(meta)<=10 and len({r['feature'] for r in meta})==1
   Image.open(BytesIO(z.read('contact-sheet.png'))).verify()
   for r in meta:
    id=r['id']
    assert id not in seen and id in z.read('screen-index.md').decode()
    assert r['prototypeRoute']==source[id]['prototypeRoute'] and r['locale']=='tr' and r['version']==version
    data=z.read(r['file'])
    assert hashlib.sha256(data).hexdigest()==r['sha256']
    im=Image.open(BytesIO(data))
    assert im.size==(1179,2556) and im.getextrema()[0][0]!=im.getextrema()[0][1]
    if 'A' in im.getbands():assert im.getextrema()[3][0]==255
    im=im.convert('RGB')
    seen[id]=r
    i=int(id[1:])-1
    xy=(i%10*130,i//10*291)
    thumbs.paste(render(im,125),xy);ink.text((xy[0]+4,xy[1]+272),id,fill='black')
    if id in samples:
     j=samples.index(id)
     preview.paste(render(im,393),(8+j%3*409,8+j//3*877))
assert set(seen)==set(source)
for mode,n in [('feature',20),('single',1)]:
 with ZipFile(next(dst.glob('v'+version+'-'+mode+'*.zip'))) as z:
  assert not z.testzip()
  m=json.loads(z.read('manifest.json'))
  assert len(m)==n
  if n==1:
   assert m[0]['locale']=='en' and m[0]['platform']=='ios'
   render(Image.open(BytesIO(z.read(m[0]['file']))),360).save(out/'S88-ios-en.png')
(out/'exports.json').write_text(json.dumps(seen,ensure_ascii=False,indent=2))

thumbs.crop((0,0,1300,2910)).save(out/'index.png')
preview.save(out/'preview.png')
print(len(seen),'PNGs',len({r['sha256'] for r in seen.values()}),'distinct',len(pairs),'native')

en=json.loads((base/'src/i18n/studio-en.json').read_text())
titles={}
for f in (base/'src/i18n/catalogs/en').glob('*.json'):
 titles.update(json.loads(f.read_text()))
translated={}
with ZipFile(dst.parent/'English'/f'MASWE-v{version}-packages.zip') as archive:
 assert not archive.testzip() and len(archive.namelist())==10
 for file in archive.namelist():
  with ZipFile(BytesIO(archive.read(file))) as z:
   assert not z.testzip()
   assert z.read('comparison-instructions.md').decode().startswith('# Comparing')
   scenarios={x['id']:x for x in json.loads(z.read('scenarios.json'))}
   for r in json.loads(z.read('manifest.json')):
    key=r['id']
    assert key not in translated and r['locale']==r['lang']=='en' and r['version']==version
    assert r['screenName']==titles[r['feature']+'.title.'+r['screen']]
    assert r['stateName']==en[key+'.label']
    assert scenarios[key]['action']==r['expectedUserAction']==en[key+'.action']
    assert scenarios[key]['expected']==r['expectedUiBehavior']==en[key+'.expectedState']
    assert '?locale=en#' in r['prototypeUrl']
    data=z.read(r['file'])
    assert hashlib.sha256(data).hexdigest()==r['sha256']!=seen[key]['sha256']
    im=Image.open(BytesIO(data))
    assert im.size==(1179,2556)
    im.verify()
    if key=='S77': (out/'S77-android-en.png').write_bytes(data)
    translated[key]=r
assert set(translated)==set(source)
(out/'exports-en.json').write_text(json.dumps(translated,ensure_ascii=False,indent=2))
print(len(translated),'English PNGs, matching action, scenario, title, state and locale')
