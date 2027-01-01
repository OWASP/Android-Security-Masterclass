function openCenter(version) {
  document.addEventListener('keydown',e=>e.stopPropagation(),true);
  const originalCSS = $('style').textContent;
  const params=new URLSearchParams(location.search);
  const pick=params.get('state'),picks=params.get('ids')?.split(',');
  const selected=new Set(exportRows.filter(r=>picks ? picks.includes(r.id) : !pick || r.prototypeRoute==='#'+pick).map(r=>r.id));
  const center=document.createElement('main');
  center.id='center';
  document.body.append(center);
  const urls=[];
  function mount(previous) {
  const groups = {archive:studioCopy.archive,review:studioCopy.review,report:studioCopy.report};
  const rows = exportRows.map(r => {
    const item = registry.find(s=>s.id===r.screen);
    return {...r,feature:item.feature,title:item.label};
  });
  const source = (version===studioVersions.at(-1) && !location.pathname.endsWith('v'+version+'.html')?'MASWE-Auditor.html':'MASWE-Auditor-v'+version+'.html')+'?locale='+lang;
  const initial = rows.find(r=>r.prototypeRoute==='#'+pick);
  document.title=studioCopy.exportName+version;
  const select = (id,label,options)=>'<label>'+label+'<select id="'+id+'">'+Object.entries(options).map(([k,v])=>'<option value="'+k+'">'+v+'</option>').join('')+'</select></label>';
  const values = {
    ...studioCopy, lang,
    summary:[studioCount(Object.keys(groups).length,'featureCount'),studioCount(registry.length,'screenCount'),studioCount(rows.length,'stateCount')].join(' · '),
    versions:studioVersions.map(v=>v===version?'<b>'+studioCopy.versionMark+v+'</b>':'<a href="'+(v===studioVersions.at(-1)?'MASWE-Auditor.html':'Export-v'+v+'.html')+'?locale='+lang+'#export">'+studioCopy.versionMark+v+'</a>').join(' '),
    source:source,
    latest:studioVersions.at(-1),
    platform:select('os','Platform',{android:'Android',ios:'iOS'}),
    theme:select('mode',studioCopy.theme,{light:studioCopy.light,dark:studioCopy.dark}),
    language:previewLanguage('locale'),
    textScale:select('scaleText',studioCopy.text,{normal:(1).toLocaleString(lang,{style:'percent'}),big:(1.5).toLocaleString(lang,{style:'percent'})}),
    size:select('dimensions',studioCopy.size,['393x852','360x800','390x844','430x932','768x1024'].reduce((a,k)=>({...a,[k]:k}),{})),
    density:select('density',studioCopy.density,{a:'3×',b:'2×',c:'1×'}),
    palette:select('colors',studioCopy.palette,Object.fromEntries([palette,...palettes].map(p=>[p.id,p.title]))),
    batches:select('batch',studioCopy.batches,{single:studioCopy.single,feature:studioCopy.feature,screen:studioCopy.screen,five:studioCount(5,'stateCount'),ten:studioCount(10,'stateCount'),twenty:studioCount(20,'stateCount'),custom:studioCopy.custom}),
    limit:rows.length
  };
  center.innerHTML = exportTemplate.replace(/\{\{(\w+)\}\}/g,(_,key)=>values[key]);
  const el=id=>document.getElementById(id);
  const value=id=>el(id).value;
  const settings=['findState','batch','count','os','mode','scaleText','dimensions','density','colors'];
  el('locale').onchange=()=>{
    const snapshot={
      fields:Object.fromEntries(settings.map(id=>[id,value(id)])),
      open:new Set([...center.querySelectorAll('details[open]')].map(d=>d.dataset.group)),
      expanded, scroll:el('tree').scrollTop, position:window.scrollY, links:el('links'),
      failed:failedIds, result:lastResult
    };
    setLocale(value('locale'));
    mount(snapshot);
  };
  el('batch').value='ten';
  if(previous)for(const [id,v] of Object.entries(previous.fields))el(id).value=v;
  const unique=(items,k)=>[...new Set(items.map(r=>r[k]))];
  const split=(items,k)=>unique(items,k).map(key=>items.filter(r=>r[k]===key));
  function batches(items){
    const mode=value('batch');
    if(mode==='single') return items.length?[items]:[];
    if(mode==='screen'||mode==='feature') return split(items,mode);
    const n=({five:5,ten:10,twenty:20})[mode]||Math.min(rows.length,Math.max(1,Math.floor(+value('count'))||10));
    return split(items,'feature').flatMap(g=>Array.from({length:Math.ceil(g.length/n)},(_,i)=>g.slice(i*n,i*n+n)));
  }
  let shown=rows,expanded=previous?.expanded??false;
  const chosen=()=>rows.filter(r=>selected.has(r.id));
  function refresh(){
    const set=chosen();
    el('customSize').hidden=value('batch')!=='custom';
    el('totals').textContent=studioCount(unique(set,'feature').length,'featureCount')+' · '+studioCount(unique(set,'screen').length,'screenCount')+' · '+set.length+studioCopy.images+batches(set).length+studioCopy.packages;
    el('start').disabled=!set.length;
    for(const box of el('tree').querySelectorAll('input')){
      const ids=box.value.split(',');
      const n=ids.filter(id=>selected.has(id)).length;
      box.checked=n===ids.length; box.indeterminate=n>0&&n<ids.length;
    }
  }
  function tree(){
    const q=value('findState').trim().toLocaleLowerCase(lang);
    shown=rows.filter(r=>[r.id,r.title,r.label,r.screen,groups[r.feature]].join(' ').toLocaleLowerCase(lang).includes(q));
    const box=g=>studioCopy.checkLabel+g[0].id+'" value="'+g.map(r=>r.id).join(',')+'">';
    const group=(g,id,name,inside)=>'<details data-group="'+id+'" '+(expanded||q||g.includes(initial)?'open':'')+'><summary>'+box(g)+name+' · '+studioCount(g.length,'stateCount')+'</summary>'+inside+'</details>';
    el('tree').innerHTML=split(shown,'feature').map(g=>group(g,'feature-'+g[0].feature,groups[g[0].feature]+' · '+studioCount(unique(g,'screen').length,'screenCount'),
      split(g,'screen').map(h=>group(h,h[0].screen,h[0].title,h.map(r=>'<div class="leaf"><label>'+box([r])+r.id+' · '+esc(r.label)+'</label><a target="_blank" href="'+source+r.prototypeRoute+studioCopy.leafLink+r.id+studioCopy.leafEnd).join(''))).join(''))).join('')||studioCopy.noStates;
    refresh();
  }
  el('tree').onchange=e=>{for(const id of e.target.value.split(',')) e.target.checked?selected.add(id):selected.delete(id); refresh()};
  el('tree').onclick=e=>{if(e.target.dataset.png) runExport([[rows.find(r=>r.id===e.target.dataset.png)]],true)};
  el('findState').oninput=tree;
  el('expand').onclick=e=>{expanded=!expanded;e.target.textContent=expanded?studioCopy.closeGroups:studioCopy.openGroups;for(const d of el('tree').querySelectorAll('details'))d.open=expanded};
  el('clear').onclick=()=>{selected.clear();refresh()};
  el('all').onclick=()=>{shown.forEach(r=>selected.add(r.id));refresh()};
  el('settings').oninput=refresh;
  tree();
  let stop=false;
  el('cancel').onclick=()=>stop=true;
  el('start').onclick=()=>runExport(batches(chosen()),false);
  const bytes=async canvas=>new Uint8Array(await (await new Promise(resolve=>canvas.toBlob(resolve))).arrayBuffer());
  const encode=s=>new TextEncoder().encode(s);
  const digest=async data=>Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',data)),n=>n.toString(16).padStart(2,'0')).join('');
  let failedIds=previous?.failed??[],lastResult=previous?.result;
  function showResult(){
    if (!lastResult)return;
    const {cancelled,done,failures}=lastResult;
    el('msg').textContent=(cancelled?studioCopy.exportCancelled:'')+done+studioCopy.generated+studioCount(failures.length,'errorCount')+'. '+failures.join(' · ');
    el('again').hidden=!failedIds.length;
    el('again').onclick=()=>runExport(batches(rows.filter(r=>failedIds.includes(r.id))),false);
  }
  if (previous) {
    for (const d of center.querySelectorAll('details'))d.open=previous.open.has(d.dataset.group);
    el('tree').scrollTop=previous.scroll;
    el('expand').textContent=expanded?studioCopy.closeGroups:studioCopy.openGroups;
    el('links').replaceWith(previous.links);
    showResult();
    window.scrollTo(0,previous.position);
    el('locale').focus({preventScroll:true});
  }
  function offer(blob,name){
    const link=document.createElement('a');
    link.href=URL.createObjectURL(blob);urls.push(link.href);
    link.download=name;link.textContent=name;link.style.display='block';
    el('links').append(link);
    return link;
  }
  async function runExport(parts,single){
    stop=false;
    const failed=[],packs=[];
    const rules=document.createElement('style');
    const total=parts.flat().length;
    let done=0;
    if(el('locale').disabled)return;
    el('locale').disabled=el('settings').disabled=el('choices').disabled=true;
    el('again').hidden=true;
    el('cancel').hidden=el('meter').hidden=false;
    el('meter').max=total;el('meter').value=0;
    urls.splice(0).forEach(url=>URL.revokeObjectURL(url));
    el('links').replaceChildren();
    const [w,h]=value('dimensions').split('x').map(Number);
    const density={a:3,b:2,c:1}[value('density')];
    platform=value('os');theme=value('mode');
    if (lang !== value('locale')) throw Error('Export language is out of sync');
    big=value('scaleText')==='big';
    palette=palettes.find(p=>p.id===value('colors'));
    const config={version,designVersion:version,studioVersion:version,schemaVersion:1,locale:lang,platform,theme,lang,palette:palette.id,fontScale:big?1.5:1,width:w,height:h,density,widthPx:w*density,heightPx:h*density};
    const css=originalCSS.replaceAll('@media (max-width: 720px)', '@media (max-width: 0px)')+'\nforeignObject .imageRoot{font:14px/1.5 var(--text);-webkit-font-smoothing:antialiased}.display{width:'+w+'px!important;height:'+h+'px!important;border-radius:0!important}.display .status,.display .bottom{display:none!important}*{transition:none!important;animation:none!important}';
    const canvas=document.createElement('canvas');
    canvas.width=w*density;canvas.height=h*density;
    const ctx=canvas.getContext('2d',{willReadFrequently:true});
    try{

      const previewStyles='#studio .phone{zoom:1!important;border:0;padding:0;width:'+w+'px;height:'+h+'px}#studio .status,#studio .bottom{display:none!important}';
      rules.textContent = String(previewStyles);
      el('studio').before(rules);
      for(const [index,part] of parts.entries()){
        const entries=[],metadata=[];
        const sheet=document.createElement('canvas');
        sheet.width=Math.min(4,part.length)*240;sheet.height=Math.ceil(part.length/4)*520;
        const c=sheet.getContext('2d');c.fillStyle='#edf2f3';c.fillRect(0,0,sheet.width,sheet.height);
        for(const r of part){
          if(stop)break;
          el('msg').textContent=done+' / '+total+' · '+r.id+' · '+r.title+' — '+r.label;
          try{
            jump(r.screen,r.variant);clearTimeout(timeout);
            await document.fonts.ready;
            const display=$('#studio .display');
            const copy=display.cloneNode(true);
            for(const node of copy.querySelectorAll('.content,.sheet')){
              const y=display.querySelector('.'+node.classList[0])?.scrollTop||0;
              if(y) for(const child of node.children) child.style.translate='0 -'+y+'px';
            }
            const markup=new XMLSerializer().serializeToString(copy);
            const svg='<svg xmlns="http://www.w3.org/2000/svg" width="'+canvas.width+'" height="'+canvas.height+'" viewBox="0 0 '+w+' '+h+'"><foreignObject width="'+w+'" height="'+h+'"><div xmlns="http://www.w3.org/1999/xhtml" class="imageRoot"><style><![CDATA['+css+']]></style>'+markup+'</div></foreignObject></svg>';
            const img=new Image();
            img.src='data:image/svg+xml;charset=utf-8,'+encodeURIComponent(svg);
            await img.decode();
            ctx.clearRect(0,0,canvas.width,canvas.height);ctx.drawImage(img,0,0);
            if(!ctx.getImageData(4,4,1,1).data[3])throw Error(studioCopy.emptyImage);
            const data=await bytes(canvas);
            const file=r.feature+'/'+r.screen+'/'+r.file;
            const controls=[...display.querySelectorAll('button,input,textarea,a')];
            const ids=disabled=>controls.filter(n=>!!(n.disabled||n.closest('[inert]'))===disabled).map(n=>n.dataset.do||n.id||'reference');
            metadata.push({...r,...config,file,prototype:source+r.prototypeRoute,sha256:await digest(data),
              stateId:r.id,screenName:r.title,stateName:r.label,expectedUserAction:r.action,expectedUiBehavior:r.expectedState,
              profileId:[platform,lang,theme,w,h,density,config.fontScale,palette.id].join('-'),viewport:[w,h],
              feedback:display.querySelector('[role=alert],.notice,.busy')?.textContent||null,
              enabled:ids(false),disabled:ids(true),scroll:display.querySelector('.content').scrollTop,
              fixtureId:r.prototypeRoute,prototypeUrl:source+r.prototypeRoute,pngFilename:file,
              description:r.title+' · '+r.label,trigger:r.action,preconditions:r.prototypeRoute,
              fixtureHash:await digest(encode(JSON.stringify({screen:r.screen,variant:r.variant,records,section,draft,form,overlay,error,notice}))),
              sdkVersion:null,implementationScreenshot:null,
              back:display.querySelector('[role=dialog]')?'cancel':ids(false).includes('back')?'back':null,
              recovery:r.expectedState,persist:[],previous:null,next:null,
              contextNote:studioCopy.contextNote,
              comparisonStatus: +r.id.slice(1)>79 ? 'MISSING_IMPLEMENTATION' : 'REVIEW_REQUIRED'});
            entries.push([file,data]);
            const n=metadata.length-1,x=(n%4)*240+10,y=Math.floor(n/4)*520+10;
            const k=Math.min(220/w,450/h);
            c.drawImage(canvas,x,y,w*k,h*k);
            c.fillStyle='#152531';c.font='bold 14px sans-serif';c.fillText(r.id+' · '+r.title,x,y+470,220);
            c.font='14px sans-serif';c.fillText(r.label,x,y+490,220);
            if(single)offer(new Blob([data],{type:'image/png'}),r.file).click();
          }catch(err){failed.push({r,error:err.message})}
          el('meter').value=++done;
        }
        if(stop)break;
        if(!entries.length||single)continue;
        entries.push(['manifest.json',encode(JSON.stringify(metadata,null,2))],
          ['comparison-instructions.md',encode(comparisonGuides[lang])],
          ['tokens.css',encode(originalCSS.slice(originalCSS.indexOf(':root {'),originalCSS.indexOf('* {',originalCSS.indexOf(':root {'))))],
          ['scenarios.json',encode(JSON.stringify(metadata.map(r=>({id:r.id,route:r.prototypeRoute,action:r.action,expected:r.expectedState})),null,2))],
          ['screen-index.md',encode(metadata.map(r=>'- ['+r.id+' · '+r.title+' — '+r.label+']('+r.file+')').join('\n'))],
          ['contact-sheet.png',await bytes(sheet)]);
        const name='v'+version+'-'+value('batch')+'-'+String(index+1).padStart(2,'0')+'-'+(unique(part,'feature').length===1?part[0].feature:'all')+'-'+part[0].id+'.zip';
        const zip=packScreens(entries);
        packs.push([name,new Uint8Array(await zip.arrayBuffer())]);
        offer(zip,name);
      }

      if(!stop&&packs.length>1)offer(packScreens(packs),'MASWE-v'+version+'-packages.zip').click();
      else if(!stop&&packs.length===1)el('links').firstChild.click();
      failedIds=failed.map(f=>f.r.id);
      lastResult={cancelled:stop,done:done-failed.length,failures:failedIds};
      showResult();
    }catch(e){el('msg').textContent=studioCopy.packageError+e.message}
    finally{
      rules.remove();
      el('locale').disabled=el('settings').disabled=el('choices').disabled=false;
      el('cancel').hidden=true;
    }
  }
  }
  mount();
}
