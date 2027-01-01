const buildVersion=require('../versions.json').at(-1);
const { chromium } = require('playwright');
const path = require('node:path'), fs = require('node:fs'), assert = require('node:assert/strict');
const url = require('node:url').pathToFileURL(path.resolve(__dirname,'../MASWE-Auditor.html')).href;
const output = path.resolve(__dirname,'../evidence/v'+buildVersion+'');
const rows = Object.values(require(output+'/exports.json')).sort((a,b)=>a.id.localeCompare(b.id));
const save = (file,data)=>fs.writeFileSync(path.join(output,file+'.json'), JSON.stringify(data,null,2));
const screens=require('./src/app/screen-registry.json').screens.map(({id,feature})=>({id,feature}));
const roles=['reviewer'];
const scope = {
  archive:'Kayıt seçimi',create:'Form ve taslak',dashboard:'İlerleme',topics:'Konu filtresi',
  search:'Konu bulma',planned:'Katalog bilgisi',scope:'Kapsam',control:'Karar ve kanıt',
  severity:'Önem seçimi',result:'Yanıt inceleme',report:'Rapor',delete:'Silme',reset:'Sıfırlama',scale:'Tam katalog örneği'
};
// One isolated action per fixture. A destination denotes the observed surface at the
// exit of that action, not another fixture with potentially different audit data.
function surface(r) {
  const id=+r.id.slice(1);
  if(id===92)return 'archive-language';
  if([11,81].includes(id))return 'create-leave';
  if([42,86].includes(id))return 'control-leave';
  if([33,85].includes(id))return 'scope-scopeChange';
  if(id===52)return 'control-cancelChanges';
  if(id===17)return 'dashboard-about';
  if(id===56)return 'control-severity';
  if(id===57)return 'control';
  if([62,64].includes(id))return 'result-copy';
  if([66,68,70,89].includes(id))return 'dashboard-report';
  if([74,75,91].includes(id))return 'dashboard-delete';
  if([67,69,76].includes(id))return 'dashboard';
  if([71,72].includes(id))return 'result-reset';
  if(id===73)return 'result';
  if(id===90)return 'control-reset';
  return r.screen;
}
function target(r,event) {
  const [action,value]=event.split(':'), n=+r.id.slice(1), before=surface(r), base=before.split('-')[0];
  const fixed={language:base+'-language',locale:base,create:'create',returnForm:'create',open:'dashboard',reload:'archive',editInfo:'create',
    about:'dashboard-about',domain:'topics',search:'search',report:'dashboard-report',delete:'dashboard-delete',
    filters:'topics-filters',copy:'result-copy',removeRecord:'archive',clearSection:'scope',replaceScope:'result',
    abandonEdit:'result',recheck:'control',level:'control',simulate:base,reset:base+'-reset',file:base+'-file',
    keep:base==='create'?'archive':'topics',discard:base==='create'?'archive':'topics',cancel:base};
  if (action in fixed)return fixed[action];
  if(event==='system.ready')return base;
  if(action==='start')return [7,10].includes(n)?'create':'dashboard';
  if(action==='edit')return +value?'control':'scope';
  if(action==='previous')return [47,58,59,60,63,65,73,88].includes(n)?'control':'scope';
  if(event==='answer:no')return 'control-severity';
  if(action==='commit')return [31,45,53].includes(n)?'result':'control';
  if(action==='section')return +value>6?'planned':n===15||n===18||+value===6?'scope':+value===5?'control':'result';
  if(action==='back'||action==='cancelEdit'){
    if(base==='create')return [7,10].includes(n)?'archive':n===12?'dashboard':'create-leave';
    if(base==='dashboard')return 'archive';
    if(['scale','topics','search'].includes(base))return 'dashboard';
    if(n===44)return 'result';
    if([45,53].includes(n))return 'control-cancelChanges';
    if([31,36,37,39,40,41,43,49,50,51,54,55,57,87].includes(n))return base+'-leave';
    return 'topics';
  }
  return before;
}
const graph={version:buildVersion,screens,roles,requirements:Object.values(scope),operations:[],states:[],flows:[],transitions:[]};
const events={version:buildVersion,controls:{},traces:[]};
const uniq = items=>[...new Set(items)];
const edgeId = (state,event)=>state+'-'+event;
const outcome = name=>'END-'+name.toUpperCase();
const destinations=new Set();
for(const r of rows){
  const enabled=uniq(r.enabled),disabled=uniq(r.disabled).filter(k=>!enabled.includes(k));
  graph.states.push({id:r.id,screen:r.screen,roles,name:r.label,description:r.action,fixture:r.id,preconditions:r.prototypeRoute,route:r.prototypeRoute,
    expectedUI:r.expectedState,back:'Başlangıç örneğinin çağıran ekranı',recovery:'Örneği yeniden aç',feedback:r.feedback?[r.feedback]:[],persist:[],enabled,disabled});
  const actions=enabled.length?enabled:['system.ready'];
  const edges=actions.map(event=>({id:edgeId(r.id,event),from:r.id,event,to:outcome(target(r,event)),
    guard:r.prototypeRoute,test:'trace-studio.cjs',effect:target(r,event)}));
  graph.transitions.push(...edges);
  const exits=uniq(edges.map(e=>e.to));
  graph.flows.push({id:'probe-'+r.id,entry:r.id,role:roles[0],requirements:[scope[r.screen]],states:[r.id,...exits],transitions:edges.map(e=>e.id),exits});
  for(const edge of edges)destinations.add(edge.effect);
}
for (const name of destinations){
  graph.states.push({id:outcome(name),screen:name.split('-')[0],roles,name,description:'Tek eylem ölçümünün çıkışı',preconditions:'Eylem tamamlandı',fixture:name,route:'exit/'+name,expectedUI:name,
    back:'Ölçüm sonu',recovery:'Başlangıç kaydına dön',feedback:[],persist:[],enabled:[],disabled:[]});
}
save('contract',graph);
(async()=>{
 const browser=await chromium.launch(process.env.CHROME_BIN ? {executablePath:process.env.CHROME_BIN} : {channel:'chrome'});
 try{
 const page=await browser.newPage({viewport:{width:1440,height:970},reducedMotion:'reduce'});
 const errors=[];
 page.on('pageerror',e=>errors.push(e.message));
 await page.goto(url);
 await page.evaluate(()=>document.fonts.ready);
 const result=await page.evaluate(async rows=>{
   const q=s=>document.querySelector(s);
   const draw=r=>{
     q('[data-ui="jump:'+r.screen+'"]').click();
     const select=q('#variant');
     select.value=String(r.variant);
     select.dispatchEvent(new Event('change',{bubbles:true}));
   };
   const surface=()=>[q('.display').dataset.screen,q('.display').dataset.overlay].filter(Boolean).join('-');
   const controls=()=>[...document.querySelectorAll('.display button,.display input,.display textarea,.display a')].map(node=>({
     key:node.dataset.do||node.id||'reference',disabled:!!(node.disabled||node.closest('[inert]')),node
   }));
   const results=[];
   for(const r of rows){
     draw(r);
     const before=surface(),all=controls(),actions=all.filter(a=>!a.disabled);
     const state={id:r.id,before,enabled:actions.map(a=>a.key),disabled:all.filter(a=>a.disabled).map(a=>a.key),observations:[]};
     if(!actions.length)actions.push({key:'system.ready'});
     for(let i=0;i<actions.length;i++){
       draw(r);
       const key=actions[i].key,node=controls().filter(a=>!a.disabled)[i]?.node;
       if(key==='reference'){
         if(!node.href.startsWith('https://mas.owasp.org/')||node.target!=='_blank')throw Error(node.href);
         node.addEventListener('click',e=>e.preventDefault(),{once:true});
       }
       if(node?.matches('input,textarea')){
         node.focus();node.value=key==='query'?'0078':'UX 13';
         node.dispatchEvent(new Event('input',{bubbles:true}));
       }else node?.click();
       const end=performance.now()+4000;
       while(q('.busy')&&performance.now()<end)await new Promise(resolve=>setTimeout(resolve,40));
       if(q('.busy'))throw Error('busy '+r.id);
       state.observations.push({key,after:surface(),topic:q('.display').dataset.topic,
         title:q('.sheet h2,.bar h1')?.textContent,feedback:q('.notice,.alert')?.textContent,
         focus:document.activeElement.id||document.activeElement.dataset.do||null,
         selected:q('.decision[aria-pressed=true]')?.dataset.do});
     }
     results.push(state);
   }
   return results;
 },rows.map(({id,variant,screen})=>({id,variant,screen})));
 save('raw',result);
 const differences=[];
 for(const [i,state] of result.entries()){
  const row=rows[i];
  if(state.before!==surface(row))differences.push([state.id,state.before,surface(row)]);
  events.controls[state.id]={enabled:uniq(state.enabled),disabled:uniq(state.disabled).filter(x=>!state.enabled.includes(x))};
  for(const [j,obs] of state.observations.entries()){
    const {after,key}=obs;
    const ok=after===target(row,key)&&(!key.startsWith('section:')||+obs.topic===+key.split(':')[1])&&
      (key!=='focusNote'||obs.focus==='note')&&(key!=='focusChoice'||obs.focus?.startsWith('answer:'));
    if(!ok)differences.push([state.id,key,target(row,key),obs]);
    events.traces.push({id:edgeId(state.id,key),from:state.id,event:key,to:outcome(after),result:ok?'PASS':'FAIL',evidence:'raw.json#/'+i+'/observations/'+j});
    events.controls[outcome(after)]={enabled:[],disabled:[]};
  }
 }
 save('events',events);
 console.log(rows.length,graph.transitions.length,events.traces.length,JSON.stringify(differences.slice(0,12)),errors.slice(0,5));
 assert.equal(differences.length+errors.length,0);
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
