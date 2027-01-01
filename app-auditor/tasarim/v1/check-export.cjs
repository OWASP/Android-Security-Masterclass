const {chromium}=require('playwright'),path=require('node:path'),{pathToFileURL}=require('node:url');
(async()=>{
const version=require('../versions.json').at(-1);
const destination=path.resolve(__dirname,'../exports','v'+version);
const b=await chromium.launch(process.env.CHROME_BIN ? {executablePath:process.env.CHROME_BIN} : {channel:'chrome'});
try{
const p=await b.newPage({acceptDownloads:true});
p.on('pageerror',e=>console.error(e.message));
p.setDefaultTimeout(5000);
for(const file of ['MASWE-Auditor',...require('../versions.json').slice(0,-1).map(v=>'Export-v'+v)]){
await p.goto(pathToFileURL(path.resolve(__dirname,'../'+file+'.html')).href+'#export');
console.log(file,await p.locator('#totals').innerText());
const save=async (selector,folder=file)=>{
const wait=p.waitForEvent('download',{timeout:60000});
await p.locator(selector).click();
await p.locator('#cancel').waitFor({state:'hidden',timeout:60000});
console.log(await p.locator('#msg').innerText());
if((await p.locator('#msg').innerText()).includes('0 PNG üretildi · 1 hata'))throw Error('PNG');
const download=await wait;
await download.saveAs(path.join(destination,folder,download.suggestedFilename()));
};
await p.fill('#findState','S35');
await save('[data-png="S35"]');
if(file==='MASWE-Auditor'){
await p.fill('#findState','');
await p.selectOption('#batch','feature');
await p.click('#clear');
await p.locator('#tree > details > summary input').first().check();
await save('#start');
await p.click('#all');
await p.selectOption('#batch','ten');
await save('#start');
await p.click('#clear');
await p.fill('#findState','S88');
await p.locator('.leaf input').first().check();
await p.selectOption('#locale','en');
await p.fill('#findState','');
await p.click('#all');
await p.selectOption('#batch','ten');
await save('#start','English');
await p.click('#clear');
await p.fill('#findState','S88');
await p.locator('.leaf input').first().check();
await p.selectOption('#os','ios');
await p.selectOption('#mode','dark');
await p.selectOption('#scaleText','big');
await p.selectOption('#dimensions','360x800');
await p.selectOption('#batch','single');
await save('#start');
await p.fill('#findState','');
await p.click('#all');
await p.click('#start');
await p.click('#cancel');
await p.locator('#cancel').waitFor({state:'hidden'});
console.log(await p.locator('#msg').innerText());
}
}
}finally{await b.close()}
})()
