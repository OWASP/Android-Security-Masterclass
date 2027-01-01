const assert=require('node:assert/strict'),fs=require('node:fs'),{chromium}=require('playwright');
(async()=>{
 const b=await chromium.launch(process.env.CHROME_BIN ? {executablePath: process.env.CHROME_BIN} : {channel:"chrome"});
 try{
 const p=await b.newPage({viewport:{width:1440,height:1024}});
 const errors=[];p.on('pageerror',e=>errors.push(e.message));
 const versions = require('../versions.json');
 const version = process.argv[2] || versions.at(-1);
 assert(versions.includes(version));
 const dir=__dirname+'/../evidence/v'+version+'/android/';
 const url=require('node:url').pathToFileURL(dir+'index.html').href;
 await p.goto(url);
 assert.equal(await p.locator('option').count(),92);
 const rows=JSON.parse(fs.readFileSync(dir+'report.json','utf8'));
 assert.equal(Object.keys(rows).length,92);
 for(const [id,record] of Object.entries(rows)){
  assert(record.trigger && record.expected && record.route.startsWith('#'));
  assert.equal(record.id,id);
  assert.equal(record.implementationSize.join('x'),'1179x2556');
  await p.selectOption('#state',id);
  assert.equal(await p.locator('img').count(),3);
  await p.evaluate(async()=>Promise.all([...document.images].map(i=>i.decode())));
  assert.equal(await p.evaluate(()=>[...document.images].every(i=>i.naturalWidth===1179&&i.naturalHeight===2556)),true);
  assert.equal(await p.locator('#prototype').getAttribute('href'),'../../../MASWE-Auditor.html'+record.route);
  assert.equal(await p.locator('#scenario').textContent(),record.trigger+' → '+record.expected);
  if(['S14','S10','S88','S92','S77','S04'].includes(id))await p.screenshot({path:dir+id+'-comparison.png',fullPage:true})
 }
 await p.click('#next');assert.equal(await p.inputValue('#state'),'S01');
 await p.click('#prev');assert.equal(await p.inputValue('#state'),'S92');
 await p.setViewportSize({width:390,height:844});
 assert(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1));
 assert.deepEqual(errors,[]);
 fs.writeFileSync(dir+'viewer-test.json',JSON.stringify({version,passed:true,pairs:92,images:276,errors},null,2));
 console.log('92 pairs, difference maps, scenario details, navigation, mobile layout OK');
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
