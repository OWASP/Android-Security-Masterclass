const {chromium}=require('playwright'),assert=require('node:assert/strict'),fs=require('node:fs');
const version=require('../versions.json').at(-1);
const url=require('node:url').pathToFileURL(__dirname+'/../MASWE-Auditor.html').href;
const out='../evidence/v'+version+'/';
(async()=>{
 const b=await chromium.launch(process.env.CHROME_BIN ? {executablePath:process.env.CHROME_BIN} : {channel:'chrome'});
 try{
 const p=await b.newPage({viewport:{width:1440,height:900},reducedMotion:'reduce'});
 const errors=[];
 p.on('pageerror',e=>errors.push(e.message));
 p.setDefaultTimeout(4000);
 const loc=k=>p.locator('[data-studio="'+k+'"]'),click=k=>loc(k).click(),attr=k=>loc('phone').getAttribute(k);
 await p.goto(url);
 await loc('search').fill('S92');assert.equal(await loc('count').innerText(),'1');
 await p.locator('.leafRow:visible').click();assert.equal(await attr('data-state'),'S92');
 await click('favorite');assert.equal(await loc('favorite').getAttribute('aria-pressed'),'true');
 await click('screens');await p.click('[data-ui=stars]');assert.equal(await p.locator('#results article').count(),1);
 await p.locator('[data-pick=S92]').check();
 const popup=p.waitForEvent('popup');await p.click('#exportSelection');const ep=await popup;
 assert.match(await ep.innerText('#totals'),/1 PNG/);await ep.close();
 await click('prototype');await click('favorite');
 await loc('state').selectOption('0');assert.equal(await attr('data-state'),'S01');
 await click('narrow');assert.equal(await p.locator('.display').evaluate(el=>el.clientWidth),320);
 await click('wide');assert.equal(await p.locator('.display').evaluate(el=>el.clientWidth),430);
 await click('font200');assert.equal(await p.locator('.display').evaluate(el=>getComputedStyle(el).fontSize),'32px');
 await click('theme');await click('ios');await click('fullscreen');assert(!await loc('index').isVisible());
 await click('fullscreen');

 p.on('dialog',async d=>{await d.accept()});
 await click('link');const link=p.url();
 assert(link.includes('platform=ios')&&link.includes('size=2'));
 const linked=await b.newPage();await linked.goto(link);
 assert.equal(await linked.locator('.phone').getAttribute('data-state'),'S01');
 assert.equal(await linked.locator('.phone').getAttribute('data-platform'),'ios');await linked.close();
 await click('versions');await p.click('[data-ui=saveLocal]');
 await p.locator('[data-ui^="restore:"]').first().click();await p.waitForLoadState('load');
 assert.equal(await attr('data-platform'),'ios');assert.equal(await p.locator('.display').getAttribute('data-theme'),'dark');
 await click('reset');assert.equal(await attr('data-state'),'S14');
 await click('versions');
 const prior=p.waitForEvent('popup');await p.locator('.versions a').first().click();const old=await prior;await old.waitForSelector('.display');await old.close();
 await click('compare');
 for(const i of [0,1])await p.locator('[data-image="'+i+'"]').setInputFiles(out+'screenshots/1440.png');
 await p.waitForSelector('canvas:visible');await p.click('[data-ui="compare:diff"]');
 assert(await p.locator('canvas').evaluate(c=>c.getContext('2d').getImageData(0,0,c.width,c.height).data.every((v,i)=>i%4===3||!v)));
 await p.setViewportSize({width:390,height:844});await click('prototype');
 for(const key of ['index','inspector']){
   await click('open-'+key);await p.keyboard.press('Escape');assert(await loc('open-'+key).evaluate(el=>document.activeElement===el));
 }
 assert.deepEqual(errors,[]);
 fs.writeFileSync(out+'dashboard-tests.json',JSON.stringify({version,passed:true,errors},null,2));
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
