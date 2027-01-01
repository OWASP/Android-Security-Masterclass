import fs from 'node:fs';
import {execFileSync} from 'node:child_process';
import {homedir,tmpdir} from 'node:os';
const gate = process.env.STUDIO_AUDIT || homedir()+'/.codex/skills/product-design-studio/scripts/audit.py';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import {createHash} from 'node:crypto';
import assert from 'node:assert/strict';
process.chdir(fileURLToPath(new URL('./src/', import.meta.url)));
const read = (p) => fs.readFileSync(p, 'utf8'),
  json = (p) => JSON.parse(read(p));
const registry = json('app/screen-registry.json').screens,
  manifest = json('app/source-manifest.json');
for (const args of [...new Set(registry.map(r=>r.feature))].map(f=>['--feature',f]).concat([[]]))
  execFileSync('python3',['-B',gate,'..',...args],{stdio:'inherit'});
const asset = (p) => 'core/assets/' + p;
const palettes = json('core/palettes.json');
const mark = read(asset('mark.svg')),
  icons = json(asset('lucide.json'));
const locales = {};
const localeConfig = json('i18n/locales.json');
// Both products must expose the same language choices. Parse Android XML with its namespace.
const nativeCatalog = JSON.parse(execFileSync('python3',['-B','-c',`
from pathlib import Path
from xml.etree import ElementTree as xml
import json
root = Path('../../../src/main/res')
locales = [node.attrib['{http://schemas.android.com/apk/res/android}name']
           for node in xml.parse(root/'xml/locales_config.xml').findall('locale')]
keys = {}
for locale in locales:
    folder = root/('values' if locale == 'en' else 'values-'+locale)
    resources = xml.parse(folder/'audit_ui.xml').findall('string')
    keys[locale] = sorted(node.attrib['name'] for node in resources if (node.text or '').strip())
print(json.dumps(dict(locales=locales, keys=keys)))
`],{encoding:'utf8'}));
assert.deepEqual(nativeCatalog.locales, localeConfig.supported, 'Android and Studio language lists differ');
for (const keys of Object.values(nativeCatalog.keys)) {
  assert(keys.includes('audit_language') && keys.includes('audit_language_help'), 'Missing language selector copy');
  assert.deepEqual(keys, nativeCatalog.keys[localeConfig.default], 'Incomplete native UI catalog');
}

for (const code of localeConfig.supported) assert(localeConfig.names[code],code);
const aliases = Object.assign({}, ...manifest.sourceTextMaps.map(path=>json('../'+path)));
const comparisonGuide = read(process.env.STUDIO_COMPARISON_GUIDE || new URL('../assets/comparison-instructions.md','file://'+gate));
for (const lang of localeConfig.supported) {
  const xml = read('../../../src/main/res/values' + (lang === 'tr' ? '-tr' : '') + '/strings.xml');
  const strings = Object.fromEntries(
    [...xml.matchAll(/<string name="(\w+)">([^<]*)<\/string>/g)].map(([, key, value]) => [
      key,
      value.replaceAll('&amp;', '&').replaceAll("\\'", "'"),
    ]),
  );
  for (const path of manifest.semanticLocaleCatalogs[lang]) {
    for (const [key,value] of Object.entries(json('../'+path))) strings[key.split('.').slice(1).join('.')] = value;
  }
  for (const [id,alias] of Object.entries(aliases)) {
    assert.equal(id,alias.split('.')[1]);
    assert(strings[id],id);
  }
  locales[lang] = strings;
}
assert.deepEqual(Object.keys(locales.tr).sort(), Object.keys(locales.en).sort());
const trees = read(
  '../../../../core-auditor/src/commonMain/kotlin/com/hasantuncay/mobsec/core/auditor/data/StorageAuditorTrees.kt',
);
const sizes = [...trees.matchAll(/= checklist\((\d+), (\d+)\)/g)].map(([, id, count], i) => {
  assert.equal(+id, i + 1);
  for (let n = 1; n <= count; n++)
    for (const k of ['question', 'action', 'evidence'])
      assert(locales.tr['m' + id + '_c' + n + '_' + k]);
  return +count;
});
assert.equal(sizes.length, 6);
const common = '../../../../common/src/main/';
const raw = read(common + 'java/com/hasantuncay/mobsec/common/models/DashboardRegistry.kt');
const domains = raw
  .split(/titleRes = R.string.masvs_/)
  .slice(1)
  .map((part) => ({
    id: part.split(',')[0],
    ids: [...part.matchAll(/MasweScreenMeta\("MASWE-(\d+)"/g)].map((m) => +m[1]),
  }))
  .sort((a, b) => a.ids[0] - b.ids[0]);
for (const d of domains) assert(locales.tr[d.id],d.id);
const ids = domains.flatMap((d) => d.ids);
assert.equal(domains.length, 8);
assert.deepEqual(
  ids,
  Array.from({ length: 78 }, (_, i) => i + 1),
);
const values = common + 'res/values/';
const titles = Object.fromEntries(
  fs
    .readdirSync(values)
    .filter((p) => p.endsWith('.xml'))
    .flatMap((file) =>
      [...read(values + file).matchAll(/name="maswe_(\d+)_title">([^<]+)<\/string>/g)].map((m) => [
        +m[1],
        m[2],
      ]),
    ),
);
const translations = json('i18n/topics-tr.json');
assert.equal(translations.length, 72);
for (const id of ids.slice(6)) {
  assert(titles[id]);
  locales.tr['m' + id + '_title'] = translations[id - 7];
  locales.en['m' + id + '_title'] = titles[id];
}
const paths = registry.map(({ id, feature, icon }) => {
  const path = 'features/' + feature + '/screens/' + id + '/view.js';
  assert(icons[icon] && read(path).includes("registerScreen('" + id + "'"), id);
  return path;
});
assert.equal(new Set(registry.map((x) => x.id)).size, registry.length);
const scripts = manifest.scripts.filter(s=>s!=='src/app/palettes.js').map(s=>s.slice(4));
assert.equal(new Set(scripts).size, scripts.length);
const js = scripts.map(read).join('\n;\n');
for (const [, k] of js.matchAll(/\bmessage\(['"]([\w]+)['"]\)/g)) assert(locales.tr[k], k);
if (localeConfig.supported.length>1) {
  assert(read('app/dashboard/shell.js').includes('previewLanguage()'),'Missing preview selector');
  assert(read('features/archive/screens/archive/view.js').includes('languageButton()'),'Missing mobile preference');
}
const fonts = ['PlexSans', 'PlexMono', 'inter', 'manrope']
  .flatMap((f) =>
    ['latin-ext', 'latin'].map((sub) => {
      const src = fs.readFileSync(asset(f + '-' + sub + '.woff2')).toString('base64');
      return (
        '@font-face{font-family:' +
        f +
        ';font-weight:' +
        (f === 'PlexMono'
          ? '500'
          : f === 'PlexSans'
            ? '200 700'
            : f === 'inter'
              ? '200 900'
              : '200 800') +
        ';font-display:swap;src:url(data:font/woff2;base64,' +
        src +
        ') format("woff2");' +
        (sub === 'latin-ext'
          ? 'unicode-range:U+0100-024F;'
          : 'unicode-range:U+0000-00FF,U+2000-206F,U+20AC,U+2122,U+2190-2199,U+2212;') +
        '}'
      );
    }),
  )
  .join('\n');
const legacyRows = json('../android-state-matrix.json').states.map(
  ({id,screen,variant,label,prototypeRoute,action,expectedState,evidence}) =>
    ({id,screen,variant,label,prototypeRoute,action,expectedState,file:evidence.androidScreenshot.split('/').pop()}),
);
const exportRows = [...legacyRows,...json('app/additional-scenarios.json')];
assert.deepEqual(exportRows.map(r => r.screen+'/'+r.variant).sort(), registry.flatMap(r => r.states.map((_,i) => r.id+'/'+i)).sort());
assert.equal(new Set(exportRows.map(r=>r.id)).size,exportRows.length);
assert.equal(new Set(exportRows.map(r => r.file)).size, exportRows.length);
const studioVersions = json('../../versions.json');
const skill=fs.readFileSync(path.resolve(path.dirname(gate),'../SKILL.md'),'utf8').match(/version: *"([\d.]+)"/)?.[1];
assert(skill && skill.localeCompare('1.2.0','en',{numeric:true})>=0,'Product Design Studio >=1.2.0 required');
const next = process.argv.find(x=>x.startsWith('--next='))?.slice(7);
if(next){
  assert(/^\d+\.\d+(\.\d+)?$/.test(next)&&next.localeCompare(studioVersions.at(-1),'en',{numeric:true})>0);
  const frozen='../../MASWE-Auditor-v'+studioVersions.at(-1)+'.html';
  if(!fs.existsSync(frozen))fs.copyFileSync('../../MASWE-Auditor.html',frozen,fs.constants.COPYFILE_EXCL);
  assert(read(frozen)===read('../../MASWE-Auditor.html'));
  studioVersions.push(next);
}
const studioCatalogs = Object.fromEntries(localeConfig.supported.map(code => [
  code, json('../'+manifest.studioLocaleCatalogs[code])
]));
const studioKeys = Object.keys(studioCatalogs[localeConfig.default]).sort();
for (const [code,catalog] of Object.entries(studioCatalogs)) {
  assert.deepEqual(Object.keys(catalog).sort(),studioKeys,code+' studio catalog drift');
  for (const key of studioKeys) assert(typeof catalog[key]==='string' && catalog[key].trim(),code+' '+key);
  for (const item of registry) {
    assert(locales[code][item.titleKey.split('.').slice(1).join('.')],item.titleKey);
    assert(catalog['note.'+item.id],item.id);
  }
  for (const row of exportRows) for (const field of ['label','action','expectedState']) {
    const key=row.id+'.'+field;
    assert(catalog[key],key);
    if (code==='tr') assert.equal(catalog[key],row[field],key);
    else assert.notEqual(catalog[key],studioCatalogs.tr[key],key);
  }
  for(const p of palettes)for(const key of ['title','note']) assert(catalog['palette.'+p.id+'.'+key],p.id);
}
const studioResources = 'const '+Object.entries({
  studioCatalogs, comparisonGuides:{tr:comparisonGuide,en:read('i18n/comparison-en.md')},
  exportTemplate:read('app/export.tr.html')
}).map(([k,v])=>k+'='+JSON.stringify(v).replaceAll('<','\\u003c')).join(',')+';';
const data = studioResources +
  'const views={}, ' +
  Object.entries({ registry, studioVersions, exportRows, aliases, localeConfig, locales, icons, sizes, mark, domains, palettes })
    .map(([k, v]) => k + '=' + JSON.stringify(v).replaceAll('<', '\\u003c'))
    .join(',') +
  ';';
const html = read('app/frame.html')
  .replace('__ICON__', 'data:image/svg+xml;base64,' + Buffer.from(mark).toString('base64'))
  .replace('<title></title>','<title>MASWE Auditor · Tasarım stüdyosu</title>')
  .replace('STYLES', () => [fonts, ...manifest.styles.filter(p=>!p.endsWith('/palettes.css')).map(p=>read('../'+p))].join('\n'))
  .replace('PROTOTYPE', () => '(()=>{ "use strict";\n'+data+'\n'+js+'\n})();');
const licenses = ['PlexSans', 'PlexMono', 'inter', 'manrope', 'lucide']
  .map((n) => read(asset(n + '-LICENSE')))
  .join('\n')
  .replaceAll('--', '—');
const gallery = read('app/frame.html')
  .replace('<title></title>', '<title>MASWE Auditor · Renk seçenekleri</title>')
  .replace('__ICON__', 'data:image/svg+xml;base64,' + Buffer.from(mark).toString('base64'))
  .replace('STYLES', () =>
    [
      fonts,
      read('core/design-tokens.css'),
      read('core/styles/base.css'),
      read('core/styles/palettes.css'),
    ].join('\n'),
  )
  .replace('PROTOTYPE', () => '(()=>{ "use strict";'+
    'const registry=[],exportRows=[],localeConfig='+JSON.stringify(localeConfig)+
    ',locales='+JSON.stringify(locales).replaceAll('<','\\u003c')+',aliases={},studioCatalogs='+JSON.stringify(studioCatalogs).replaceAll('<','\\u003c')+
    ',palettes='+JSON.stringify(palettes)+',icons='+JSON.stringify(icons)+';let lang=localeConfig.default;const esc=s=>s;'+
    [read('i18n/index.js'),read('core/components.js').split('const actionButton =')[0],
      read('core/palette.js'),read('app/palettes.js')].join('\n')+'})();',
  );
function historicCenter(version) {
  // The first two versions use the pre-registry exporter. Keep those adapters frozen.
  if (['1.0','1.1'].includes(version))return read('../../Export-v'+version+'.html');
  const snapshot = read('../../MASWE-Auditor-v' + version + '.html');
  return snapshot.replace("const source = version===studioVersions.at(-1)?'MASWE-Auditor.html'", "const source = version===studioVersions.at(-1)?'MASWE-Auditor-v"+version+".html'");
}
const index = [
  '# Ekran dizini',
  '',
  '[Akışları aç](../MASWE-Auditor.html#flows) · Her bağlantı ayrı bir örnek başlatır.',
  '',
  '| Görünüm | Kaynak | Örnek durumlar |',
  '|---|---|---|',
  ...registry.map(
    (r, i) =>
      '| [' +
      r.label +
      '](../MASWE-Auditor.html#' +
      r.id +
      ') | [' +
      r.id +
      '](src/' +
      paths[i] +
      ') | ' +
      r.states
        .map((label, n) => '[' + label + '](../MASWE-Auditor.html#' + r.id + '/' + n + ')')
        .join(' · ') +
      ' |',
  ),
  '',
].join('\n');
const version=studioVersions.at(-1);
const stage=fs.mkdtempSync(path.join(tmpdir(),'maswe-studio-'));
const candidate=path.join(stage,'v1');
console.log('Candidate',candidate);
fs.mkdirSync(candidate);
fs.cpSync('.',path.join(candidate,'src'),{recursive:true});
for(const name of fs.readdirSync('..').filter(f=>/\.(cjs|py)$/.test(f)||f==='android-state-matrix.json'))
  fs.copyFileSync('../'+name,path.join(candidate,name));
for(const v of studioVersions.slice(0,-1)){
  const name='MASWE-Auditor-v'+v+'.html';
  fs.copyFileSync('../../'+name,path.join(stage,name));
}
const outputs=[
  ['MASWE-Auditor.html', html + '<!--\n' + licenses + '\n-->\n'],
  ...studioVersions.slice(0,-1).map(v=>['Export-v'+v+'.html',historicCenter(v)]),
  ['Paletler.html',gallery + '<!--\n' + licenses + '\n-->\n'],
  ['versions.json',JSON.stringify(studioVersions)+'\n'],
  ['v1/screen-index.md',index],
];
for(const [file,content] of outputs)fs.writeFileSync(path.join(stage,file),content);
fs.writeFileSync(path.join(candidate,'index.html'),outputs[0][1]);
const evidence=path.join(stage,'evidence','v'+version);
fs.mkdirSync(evidence,{recursive:true});
const digest=p=>createHash('sha256').update(fs.readFileSync(p)).digest('hex');
const run=(command,...args)=>{
  console.log('Checking',args[0]);
  execFileSync(command,args,{cwd:candidate,stdio:'inherit',timeout:300000});
};
function audit(script,name,...args){
  let report;
  try {report=execFileSync('python3',['-B',path.resolve(path.dirname(gate),script),candidate,...args],{encoding:'utf8'})}
  catch(e){console.error(e.stdout);throw e}
  fs.writeFileSync(path.join(evidence,name+'.json'),report);
  const data=JSON.parse(report);
  assert(data.passed);
  const images=data.screenshots || data.dashboard?.screenshots;
  if(images)fs.cpSync(images,path.join(evidence,name==='release'?'release-screenshots':'screenshots'),{recursive:true});
  return data;
}
const first=audit('audit_dashboard.py','dashboard-audit');
for(const name of ['verify-dashboard','verify-studio-copy','verify-language','verify-journeys','verify','check-export'])run(process.execPath,name+'.cjs');
run(process.env.PYTHON||'python3','verify-packages.py');
const rendered=json(path.join(evidence,'exports.json'));
const approved=json('../mobile-reference-v1.3.json');
const regression=Object.keys(approved).filter(id=>approved[id]!==rendered[id]?.sha256);
fs.writeFileSync(path.join(evidence,'visual-regression.json'),JSON.stringify({reference:'1.3',tested:Object.keys(approved).length,regression},null,2));
assert.deepEqual(regression,[], 'Unexpected mobile PNG changes');
run(process.execPath,'trace-studio.cjs');
const graph=['--contract',path.join(evidence,'contract.json'),'--observed',path.join(evidence,'events.json')];
run('python3','-B',path.resolve(path.dirname(gate),'check.py'),...graph.slice(1));
const release=audit('audit.py','release','--release',...graph,'--json');
assert.equal(first.sha256,digest(path.join(candidate,'index.html')));
assert.equal(first.sha256,digest(path.join(stage,outputs[0][0])));
for(const v of studioVersions.slice(0,-1)){
  const name='MASWE-Auditor-v'+v+'.html';
  assert.equal(digest('../../'+name),digest(path.join(stage,name)));
}
if(process.argv.includes('--check')){
  for(const [file,content] of outputs)assert(read('../../'+file)===content,'Outdated '+file);
  fs.cpSync(evidence,'../../../build/studio-evidence/v'+version,{recursive:true});
}else{
  const outputRoot='../../versions/'+version;
  if(fs.existsSync(outputRoot+'/index.html'))assert.equal(digest(outputRoot+'/index.html'),first.sha256,'Create a new version');
  else {
    fs.mkdirSync(outputRoot,{recursive:true});
    fs.cpSync(candidate,outputRoot,{recursive:true});
    fs.cpSync(evidence,'../../evidence/v'+version,{recursive:true});
    fs.cpSync(path.join(stage,'exports','v'+version),'../../exports/v'+version,{recursive:true});
    fs.writeFileSync(outputRoot+'/version.json',JSON.stringify({version,sha256:first.sha256,created:new Date().toISOString(),studio:skill,schema:1},null,2));
  }
  for(const [file] of [...outputs].reverse()){
    fs.copyFileSync(path.join(stage,file),'../../'+file+'.next');
    fs.renameSync('../../'+file+'.next','../../'+file);
  }
}
assert.equal(digest('../../MASWE-Auditor.html'),first.sha256);
console.log('PASS',version,first.sha256);
