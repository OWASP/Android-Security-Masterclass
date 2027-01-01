const {chromium}=require('playwright');
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const version=require('../versions.json').at(-1);
const url=require('node:url').pathToFileURL(path.resolve(__dirname,'../MASWE-Auditor.html')).href;
const output=path.resolve(__dirname,'../evidence/v'+version+'/localization');
const screens=require('./src/app/screen-registry.json').screens;
const rows=[...require('./android-state-matrix.json').states,...require('./src/app/additional-scenarios.json')];
const palettes=require('./src/core/palettes.json');
const config=require('./src/i18n/locales.json');
const results={version,locales:{},errors:[]};
(async()=>{
 fs.mkdirSync(output,{recursive:true});
 const b=await chromium.launch(process.env.CHROME_BIN ? {executablePath:process.env.CHROME_BIN} : {channel:'chrome'});
 try {
 const p=await b.newPage({viewport:{width:1440,height:1055},reducedMotion:'reduce'});
 p.on('pageerror',e=>results.errors.push(e.message));
 p.setDefaultTimeout(6500);
 const shot=name=>p.screenshot({path:path.join(output,name+'.png')});
 const ui=key=>p.click('[data-ui="'+key+'"]');
 const select=language=>p.selectOption('#previewLocale',language);
 const tap=key=>p.click('[data-do="'+key+'"]');
 const checkLanguage=async (lang,scope='body')=>{
   assert.equal(await p.getAttribute('html','lang'),lang);
   const texts=await p.locator(scope).evaluate(el=>[el.innerText,...[...el.querySelectorAll('option,[aria-label],[title],[placeholder]')].map(n=>[n.title,n.getAttribute('aria-label'),n.placeholder,n.tagName==='OPTION'?n.textContent:''].join(' '))].join('\n'));
   assert.doesNotMatch(texts,/\bundefined\b|\[object Object\]|\{\{\w+\}\}/);
   if(lang==='en') assert.doesNotMatch(texts.replaceAll('Türkçe',''),/[çğıİşüöÇĞŞÜÖ]|\b(?:Konu|Denetim|Yerel denetimler|Yeniden dene|Kanıt|Bulgu|Taslak|Dolu form|Raporu|Palet|Tema|Petrol ve nane)\b/);
 };
 for(const lang of config.supported){
   const catalog=require('./src/i18n/studio-'+lang+'.json');
   const titles=Object.assign({},...['archive','review','report'].map(n=>require('./src/i18n/catalogs/'+lang+'/'+n+'.json')));
   await p.goto(url+'?locale='+lang+'#scale/0');
   await p.waitForSelector('#variant');
   await p.evaluate(()=>document.fonts.ready);
   assert.deepEqual(await p.locator('.branch > button:first-child').evaluateAll(ns=>Object.fromEntries(ns.map(n=>[n.dataset.ui,n.textContent]))),Object.fromEntries(screens.map(r=>['jump:'+r.id,titles[r.titleKey]])));
   assert.deepEqual(await p.locator('#palette option').allTextContents(),palettes.map(x=>catalog['palette.'+x.id+'.title']));
   if(lang==='en'){
     assert.equal(await p.textContent('#variant option:checked'),'Full coverage sample');
     assert.equal(await p.textContent('#palette option:checked'),'Teal and mint');
     assert.equal(await p.textContent('[data-ui="jump:archive"]'),'Local audits');
   }
   await checkLanguage(lang);await shot('S77-'+lang);
   const checked=await p.evaluate(({rows,catalog,lang})=>{
     const q=s=>document.querySelector(s);
     const ids=[];
     for(const r of rows){
       q('[data-ui="sample:'+r.screen+'/'+r.variant+'"]').click();
       const id=r.id;
       const note=catalog[id+'.action']+' → '+catalog[id+'.expectedState'];
       const label=catalog[id+'.label'];
       if(q('.phone').dataset.state!==id||q('#variant option:checked').textContent!==label||
         q('.explanation p').textContent!==note||q('.leafRow[aria-pressed=true]').textContent!==id+' · '+label)
         throw Error(id+' '+q('.explanation p').textContent);
       const visible=q('.display').innerText.replaceAll('Türkçe','');
       if(lang==='en'&&/[çğıİşüöÇĞŞÜÖ]/.test(visible))throw Error(id+' '+visible);
       ids.push(id);
     }
     return ids;
   },{rows,catalog,lang});
   assert.equal(new Set(checked).size,92);
   for(const tab of ['screens','flows','scenarios','design-system','compare']){
     await ui('tab:'+tab);await checkLanguage(lang);
     if(tab==='flows')assert.equal(await p.locator('.journey button').count(),92);
     if(tab==='scenarios'){
       const cards=await p.locator('#results article').evaluateAll(nodes=>Object.fromEntries(nodes.map(el=>[el.querySelector('input').dataset.pick,el.querySelector('p').textContent])));
       for(const {id} of rows)assert.equal(cards[id],catalog[id+'.action']+' → '+catalog[id+'.expectedState']);
     }
     await shot(tab+'-'+lang);
     if(tab==='design-system'){await ui('kit:components');await checkLanguage(lang)}
   }
   await p.goto(url.replace('MASWE-Auditor.html','Paletler.html')+'?locale='+lang);
   await p.waitForSelector('.mini');await checkLanguage(lang);
   assert.equal(await p.locator('.mini').count(),7);
   await p.goto(url+'?locale='+lang+'#export');
   await p.click('#expand');await checkLanguage(lang,'#center');await shot('export-'+lang);
   assert.equal(await p.locator('.leaf').count(),92);
   const labels=await p.locator('.leaf label').allTextContents();
   for(const r of rows)assert(labels.includes(r.id+' · '+catalog[r.id+'.label']),r.id);
   results.locales[lang]={screens:screens.length,states:checked,palettes:palettes.length,exportRows:labels.length,scenarioNotes:92};
 }
 await p.click('#clear');await p.fill('#findState','S77');await p.check('.leaf input');
 for(const [key,val] of Object.entries({batch:'custom',os:'ios',mode:'dark',scaleText:'big',dimensions:'360x800',colors:'rose'}))await p.selectOption('#'+key,val);
 await p.fill('#count','7');
 for(const language of ['tr','en']){
   await p.selectOption('#locale',language);
   for(const [id,v] of Object.entries({findState:'S77',batch:'custom',count:'7',os:'ios',mode:'dark',scaleText:'big',dimensions:'360x800',colors:'rose'}))assert.equal(await p.inputValue('#'+id),v);
   assert(await p.isChecked('.leaf input'));await checkLanguage(language,'#center');
 }
 await p.goto(url+'#flows');
 await p.fill('#flowQuery','S87');await p.selectOption('#flowGroup','3');await ui('guide:control/22');
 await select('en');await checkLanguage('en');
 await p.fill('#note','Kullanıcının notu <EV-78>');
 await tap('back');assert(await p.locator('.sheet').isVisible());
 for(const language of ['tr','en']){
   await select(language);assert.equal(await p.inputValue('#note'),'Kullanıcının notu <EV-78>');
   assert(await p.locator('.sheet').isVisible());await shot('modal-'+language);
 }
 await p.keyboard.press('Escape');assert.equal(await p.locator('.sheet').count(),0);
 assert.equal(await p.inputValue('#note'),'Kullanıcının notu <EV-78>');
 await p.click('.guideBox button');
 assert.equal(await p.inputValue('#flowQuery'),'S87');assert.equal(await p.inputValue('#flowGroup'),'3');
 await ui('tab:prototype');assert.equal(await p.inputValue('#note'),'Kullanıcının notu <EV-78>');
 await p.goto(url+'?locale=tr#control/9');await select('en');
 assert.equal(await p.inputValue('#note'),require('./src/i18n/catalogs/en/common.json')['common.finding_note']);
 await p.goto(url+'?locale=en#scale/0');await p.setViewportSize({width:390,height:844});
 for(const side of ['index','inspector']){
   await p.click('[data-studio=open-'+side+']');
   for(const language of ['tr','en']){
     await select(language);
     assert(await p.locator('#previewLocale').evaluate(el=>{const b=el.getBoundingClientRect();return document.elementFromPoint(b.x+10,b.y+10)===el}));
     await checkLanguage(language,'[data-studio="'+side+'"]');
     await shot('narrow-'+side+'-'+language);
   }
   await p.keyboard.press('Escape');
 }
 await p.click('[data-studio=open-index]');await p.mouse.click(385,400);
 assert.equal(await p.locator('.drawerShade').count(),0);
 await p.click('[data-studio=open-inspector]');
 await p.setViewportSize({width:1440,height:900});
 await p.waitForSelector('.drawerShade',{state:'detached'});
 assert.equal(await p.locator('[data-studio=center]').evaluate(el=>el.inert),false);
 await ui('tab:compare');
 await p.locator('[data-image="0"]').setInputFiles({name:'invalid.png',mimeType:'image/png',buffer:Buffer.from('bad')});
 await p.waitForFunction(()=>document.querySelector('#difference').textContent.length>0);
 await select('tr');assert.equal(await p.textContent('#difference'),require('./src/i18n/catalogs/tr/common.json')['common.studio_failed']);
 await select('en');
 await p.locator('[data-image="0"]').setInputFiles(path.join(output,'S77-en.png'));
 await p.locator('[data-image="1"]').setInputFiles(path.join(output,'narrow-index-en.png'));
 await p.waitForFunction(t=>document.querySelector('#difference').textContent===t,require('./src/i18n/catalogs/en/common.json')['common.studio_mismatch']);
 await select('tr');assert.equal(await p.textContent('#difference'),require('./src/i18n/catalogs/tr/common.json')['common.studio_mismatch']);
 results.behavior=['guided flow return','modal + typed note','unchanged edit','drawer overlay and resize','invalid image and profile mismatch','export selection and options'];
 assert.deepEqual(results.errors,[]);
 results.passed=true;
 console.log('Localized 14 screens, 92 states, 7 palettes and exports in both languages');
 }finally{
   fs.writeFileSync(path.join(output,'checks.json'),JSON.stringify(results,null,2));
   await b.close();
 }
})().catch(e=>{console.error(e,results.errors);process.exitCode=1});
