const buildVersion=require('../versions.json').at(-1);
const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path');
const {supported,names}=require('./src/i18n/locales.json');
const url=require('node:url').pathToFileURL(path.resolve(__dirname,'../MASWE-Auditor.html')).href;
const root=path.resolve(__dirname,'../evidence/v'+buildVersion+'/language');
fs.mkdirSync(root,{recursive:true});
const log=[],errors=[];
(async()=>{
 const browser=await chromium.launch(process.env.CHROME_BIN ? {executablePath:process.env.CHROME_BIN} : {channel:'chrome'});
 try{
 for(const width of [320,1440]){
 const p=await browser.newPage({viewport:{width,height:width===320?740:980},reducedMotion:'reduce'});
 p.setDefaultTimeout(6000);
 p.on('pageerror',e=>errors.push(e.message));
 const capture=async name=>p.screenshot({path:path.join(root,width+'-'+name+'.png')});
 const ui=key=>p.locator('[data-ui="'+key+'"]').first().click();
 const tap=key=>p.locator('[data-do="'+key+'"]').first().click();
 const check=async (mode,lang,selector='.studioHeader #previewLocale')=>{
   const field=p.locator(selector);
   await field.waitFor();
   assert.equal(await field.inputValue(),lang);
   assert.deepEqual(await field.locator('option').allTextContents(),supported.map(id=>names[id]));
   const label=require('./src/i18n/catalogs/'+lang+'/common.json')['common.previewLanguage'];
   assert.equal(await field.getAttribute('aria-label'),label);
   const {x,y,width:w,height:h}=await field.boundingBox();
   assert(x>=0&&x+w<=width+1&&y>=0&&y+h<110&&w>=60,JSON.stringify({mode,x,y,w,h,width}));
   assert(await field.evaluate(f=>{const r=f.getBoundingClientRect();return document.elementFromPoint(r.x+r.width/2,r.y+r.height/2)===f}));
   if(await p.locator('.studioHeader').isVisible())assert(await p.locator('.studioHeader').evaluate(el=>el.scrollWidth<=el.clientWidth+1));
   log.push({mode,width,lang,label,x,y,w,h});
 };
 const change=async (mode,lang)=>{
   const before=p.url();
   await p.selectOption('#previewLocale',lang);assert.equal(p.url(),before);
   await check(mode,lang);
 };
 await p.goto(url+'#create/0');await p.evaluate(()=>document.fonts.ready);
 await check('form','tr');
 let reached=false;
 for(let i=0;i<25;i++){
   await p.keyboard.press('Tab');
   if(await p.locator('#previewLocale:focus').count()){reached=true;break}
 }
 assert(reached,'keyboard');
 await p.keyboard.press('e');
 await check('keyboard','en');
 await p.fill('#target','A-13 · 7.1');await p.fill('#reviewer','E. Kaya');
 for(const lang of ['tr','en','tr']){
   await change('form',lang);assert.equal(await p.inputValue('#target'),'A-13 · 7.1');assert.equal(await p.inputValue('#reviewer'),'E. Kaya');
   assert.equal(await p.locator('.display').getAttribute('lang'),lang);
   assert.equal(await p.innerText('.bar h1'),lang==='tr'?'Yeni denetim':'New audit');
   await capture('form-'+lang);
 }
 await tap('back');
 for(const lang of ['en','tr']){
   await change('sheet',lang);assert(await p.locator('.sheet').isVisible());assert.equal(await p.inputValue('#target'),'A-13 · 7.1');
   await capture('sheet-'+lang);
 }
 await tap('cancel');
 
 await ui('platform:ios');
 await ui('focus');
 for(const lang of ['en','tr']){await change('focus',lang);assert(await p.locator('.display.ios').isVisible());await capture('focus-'+lang)}
 await ui('focus');
 for(const tab of ['flows','screens','scenarios','design-system','compare']){
   await ui('tab:'+tab);
   if(tab==='flows')await p.fill('#flowQuery','S92');
   for(const lang of ['en','tr']){
     await change(tab,lang);
     if(tab==='flows')assert.equal(await p.inputValue('#flowQuery'),'S92');
     await capture(tab+'-'+lang);
   }
 }
 await ui('tab:prototype');assert.equal(await p.inputValue('#target'),'A-13 · 7.1');
 await tap('back');await tap('keep');await p.waitForSelector('[data-do="returnForm:0"]');
 await tap('language');await capture('mobile-tr');await tap('locale:en');await check('archive','en');
 await tap('returnForm:0');assert.equal(await p.inputValue('#target'),'A-13 · 7.1');
 await tap('start');await p.locator('.hero').waitFor();await tap('language');await capture('mobile-en');
 await tap('locale:tr');await check('dashboard','tr');assert.match(await p.innerText('.hero'),/A-13/);
 await p.goto(url+'?locale=en#export');await check('export','en','#center #locale');
 await p.selectOption('#center #locale','tr');await check('export','tr','#center #locale');
 await p.goto(url+'?locale=tr#print');await p.waitForSelector('#printLocale',{timeout:12000});await check('print','tr','#printLocale');
 await p.selectOption('#printLocale','en');await p.waitForSelector('#book .display[lang=en]',{timeout:12000});await check('print','en','#printLocale');
 await p.close();
 }
 assert.deepEqual(errors,[]);fs.writeFileSync(path.join(root,'checks.json'),JSON.stringify(log,null,2));console.log(log.length,'selector checks passed');
 }finally{await browser.close()}
})().catch(err=>{console.error(err,log.at(-1),errors);process.exitCode=1});
