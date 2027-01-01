let viewport='standard', kitTab='brand', indexQuery='', explorerQuery='', groupFilter='', onlyStars=false, grid=true;
const chosenRows=new Set();
const widths={narrow:320,standard:393,wide:430};
const activeRow=()=>exportRows.find(r=>r.screen===scene&&r.variant===variant) ||
  exportRows.find(r=>r.screen===current().id && r.variant===0);
const versionsKey='maswe.studio.copies';
function savedList(key){
  try {
    const entries=JSON.parse(localStorage.getItem(key)||'[]');
    if(!Array.isArray(entries))return [];
    return entries.filter(x=>key===versionsKey ? x && Number.isFinite(x.time) && typeof x.url==='string' && exportRows.some(r=>r.id===x.id) : exportRows.some(r=>r.id===x));
  } catch {return []}
}
const favorites=new Set(savedList('maswe.studio.favorites'));
const modes=['prototype','screens','flows','scenarios','design-system','compare'];
function fit(){
  const phone=$('.phone'),stage=$('.stage');
  if(!phone||printingBook)return;
  const w=widths[viewport]+20,h=({narrow:720,standard:852,wide:932})[viewport]+20;
  phone.style.width=w+'px';phone.style.height=h+'px';
  phone.style.transform='scale('+Math.max(.05,Math.min(1.15,(stage.clientHeight-28)/h,(stage.clientWidth-24)/w))+')';
}
function drawerFocus(value){
  const id=(drawer?'close-':'open-')+(value==='menu'?'index':'inspector');
  $('[data-studio="'+id+'"]')?.focus({preventScroll:true});
}
function profileLink(){
  const url=new URL(location.href);
  url.search=new URLSearchParams({locale:lang,platform,theme,palette:palette.id,viewport,size:Number(big)});
  const row=activeRow();
  url.hash=row.screen+'/'+row.variant;
  return url.href;
}
function restoreProfile(){
  const params=new URLSearchParams(location.search);
  if(Object.hasOwn(widths,params.get('viewport')))viewport=params.get('viewport');
  if(['ios','android'].includes(params.get('platform')))platform=params.get('platform');
  if(['light','dark'].includes(params.get('theme')))theme=params.get('theme');
  big=[1,2].includes(+params.get('size'))?+params.get('size'):false;
}
document.addEventListener('input',e=>{
  const el=e.target;
  if(el.dataset.studio==='search'){indexQuery=el.value;filterIndex()}
  if(el.id==='exploreTerm'||el.id==='groups'){explorerQuery=$('#exploreTerm').value;groupFilter=$('#groups').value;$('#results').innerHTML=results()}
  if(el.id==='zoom'||el.id==='opacity'){zoom=$('#zoom').value/100;opacity=+$('#opacity').value;drawComparison()}
});
document.addEventListener('change',async e=>{
  const el=e.target;
  if(el.dataset.pick){
    const id=el.dataset.pick;
    if(el.checked)chosenRows.add(id);else chosenRows.delete(id);
    const link=$('#exportSelection');
    link.href='?locale='+lang+'&ids='+[...chosenRows].join(',')+'#export';
    link.textContent=labels().export+' · '+chosenRows.size;
  }
  if(el.dataset.image&&el.files[0]){
    const i=+el.dataset.image;
    images[i]?.close();images[i]=null;
    imageNames[i]=el.files[0].name;
    el.nextElementSibling.textContent=imageNames[i];
    const token=Symbol();
    imageRequests[i]=token;
    imageFailure[i]=false;
    drawComparison();
    try{
      const img=await createImageBitmap(el.files[0]);
      if(imageRequests[i]!==token){img.close();return}
      images[i]=img;
    }catch{if(imageRequests[i]===token)imageFailure[i]=true}
    drawComparison();
  }
});
function workAction(cmd,value,source){
  const row=activeRow();
  if(busy && variant<0 && ['step','toFlows'].includes(cmd))return true;
  if(cmd==='toFlows'){configure('tab','flows');return true}
  if(cmd==='step'){
    const next=exportRows[(exportRows.indexOf(row)+Number(value)+stateCount)%stateCount];
    jump(next.screen,next.variant);return true;
  }
  if(cmd==='link'){
    const url=profileLink();
    history.replaceState(null,'',url);
    const show=()=>window.prompt(labels().link,url);
    if(navigator.clipboard)navigator.clipboard.writeText(url).catch(show);else show();
    return true;
  }
  if(cmd==='saveLocal'){
    try {
      const list=savedList(versionsKey);
      list.unshift({time:Date.now(),id:row.id,url:profileLink()});
      localStorage.setItem(versionsKey,JSON.stringify(list.slice(0,12)));
      render();$('.versions').open=true;
    }catch{alert(labels().access)}
    return true;
  }
  if(cmd==='restore'){
    const entry=savedList(versionsKey).find(x=>x.time===+value);
    if(!entry || !URL.canParse(entry.url)){alert(labels().access);return true}
    const url=new URL(entry.url);
    if(url.protocol===location.protocol&&url.host===location.host&&url.pathname===location.pathname){
      history.replaceState(null,'',url.href);location.reload();
    }
    return true;
  }
  if(cmd==='viewport')viewport=value;
  else if(cmd==='kit')kitTab=value;
  else if(cmd==='compare')compareMode=value;
  else if(cmd==='stars')onlyStars=!onlyStars;
  else if(cmd==='grid')grid=!grid;
  else if(cmd==='favorite'){
    if(favorites.has(row.id))favorites.delete(row.id);else favorites.add(row.id);
    try{localStorage.setItem('maswe.studio.favorites',JSON.stringify([...favorites]))}catch{alert(labels().access)}
  }else return false;
  render();
  return true;
}
