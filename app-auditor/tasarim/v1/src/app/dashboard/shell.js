function labels() { return {
  prototype:t('common.studio_prototype'),
  screens:t('common.studio_screens'),
  flows:t('common.studio_flows'),
  scenarios:t('common.studio_scenarios'),
  system:t('common.studio_system'),
  compare:t('common.studio_compare'),
  export:t('common.studio_export'),
  versions:t('common.studio_versions'),
  search:t('common.studio_search'),
  close:t('common.studio_close'),
  theme:t('common.studio_theme'),
  reset:t('common.studio_reset'),
  fullscreen:t('common.studio_fullscreen'),
  link:t('common.studio_link'),
  width:t('common.studio_width'),
  narrow:t('common.studio_narrow'),
  standard:t('common.studio_standard'),
  wide:t('common.studio_wide'),
  font:t('common.studio_font'),
  view:t('common.studio_view'),
  palette:t('common.studio_palette'),
  state:t('common.studio_state'),
  live:t('common.studio_live'),
  favorite:t('common.studio_favorite'),
  response:t('common.studio_response'),
  notes:t('common.studio_notes'),
  hint:t('common.studio_hint'),
  brand:t('common.studio_brand'),
  components:t('common.studio_components'),
  empty:t('common.studio_empty'),
  start:t('common.studio_start'),
  saved:t('common.studio_saved'),
  versionsHint:t('common.studio_versionsHint'),
  previous:t('common.studio_previous'),
  next:t('common.studio_next'),
  list:t('common.studio_list'),
  grid:t('common.studio_grid'),
  all:t('common.studio_all'),
  overlay:t('common.studio_overlay'),
  split:t('common.studio_split'),
  diff:t('common.studio_diff'),
  side:t('common.studio_side'),
  zoom:t('common.studio_zoom'),
  reference:t('common.studio_reference'),
  implementation:t('common.studio_implementation'),
  compareHint:t('common.studio_compareHint'),
  mismatch:t('common.studio_mismatch'),
  failed:t('common.studio_failed'),
  access:t('common.studio_access'),
  groupArchive:t('common.studio_groupArchive'),
  groupReview:t('common.studio_groupReview'),
  groupReport:t('common.studio_groupReport'),
  snapshot:t('common.studio_snapshot'),
  recovery:t('common.studio_recovery'),
  scope:t('common.studio_scope'),
  versionDelta:t('common.studio_versionDelta'),
}; }
function tool(id,cmd,label,glyph='',selected=null,cls=''){
  return studioButton(cmd,label,glyph,selected,cls).replace('<button','<button data-studio="'+id+'"');
}
function header(){
  const l=labels(), latest=studioVersions.at(-1);
  return '<header class="studioHeader" data-studio="header"><div class="identity" data-studio="brand">'+mark+
    studioCopy.studioBrand+
    modes.map(id=>tool(id,'tab:'+id,id==='design-system'?l.system:l[id]).replace('<button','<button role="tab" aria-selected="'+(tab===id)+'"')).join('')+
    '</nav><div class="utilities">'+previewLanguage()+
    '<details class="versions"><summary data-studio="versions" aria-label="'+l.versions+'">'+studioCopy.versionMark+latest+'</summary><div><strong>'+l.versions+'</strong>'+
    studioVersions.slice(0,-1).reverse().map(v=>'<a target="_blank" rel="noopener" href="MASWE-Auditor-v'+v+'.html">'+icon('external-link',16)+' v'+v+'</a>').join('')+
    '<p>'+l.versionDelta+'</p>'+studioButton('tab:compare',l.compare,'layers')+studioButton('saveLocal',l.saved,'plus')+'<small>'+l.versionsHint+'</small>'+
    savedList(versionsKey).map(entry=>'<button data-ui="restore:'+Number(entry.time)+'">'+esc(entry.id)+' · '+new Date(entry.time).toLocaleString(lang)+'</button>').join('')+
    '</div></details><a data-studio="export" aria-label="'+l.export+'" title="'+l.export+'" class="exportLink" target="_blank" rel="noopener" href="?locale='+lang+'#export">'+icon('download',18)+'<span>'+l.export+'</span></a></div></header>';
}
function rail(){
  const l=labels(),row=activeRow();
  return '<aside data-studio="index" class="rail"><div class="between"><h2>'+l.screens+'</h2><span class="count" data-studio="count">'+stateCount+'</span>'+
    tool('close-index','drawer:menu',l.close,'x',null,'square drawerButton')+'</div>'+
    '<input type="search" data-studio="search" aria-label="'+l.search+'" placeholder="'+l.search+'" value="'+esc(indexQuery)+'"><div data-studio="tree">'+
    ['archive','review','report'].map((f,i)=>'<section><h3>'+[l.groupArchive,l.groupReview,l.groupReport][i]+'</h3>'+
      registry.filter(r=>r.feature===f).map(r=>'<div class="branch">'+studioButton('jump:'+r.id,r.label,r.icon,current().id===r.id)+
        exportRows.filter(a=>a.screen===r.id).map(a=>studioButton('sample:'+a.screen+'/'+a.variant,a.id+' · '+r.states[a.variant],'',row.id===a.id,'leafRow')).join('')+'</div>').join('')+'</section>').join('')+
    '<p id="noIndex" hidden>'+l.empty+'</p></div></aside>';
}
function filterIndex(){
  const term=indexQuery.toLocaleLowerCase(lang).trim();
  let count=0;
  for(const branch of document.querySelectorAll('.branch')){
    const group=branch.firstElementChild, include=group.innerText.toLocaleLowerCase(lang).includes(term);
    let hits=0;
    for(const child of branch.querySelectorAll('.leafRow')){
      const match=include || child.textContent.toLocaleLowerCase(lang).includes(term);
      if(match)hits++;
      child.hidden=!match||(!term && group.getAttribute('aria-pressed')!=='true');
    }
    branch.hidden=!hits;count+=hits;
  }
  for(const section of document.querySelectorAll('.rail section'))section.hidden=!section.querySelector('.branch:not([hidden])');
  $('[data-studio=count]').textContent=String(count);
  $('#noIndex').hidden=!!count;
}
function toolbar(){
  const l=labels();
  return '<div data-studio="toolbar">'+tool('open-index','drawer:menu',l.screens,'panel-left',null,'square drawerButton')+
    '<div class="switch">'+['android','ios'].map((id,i)=>tool(id,'platform:'+id,['Android','iOS'][i],'',platform===id)).join('')+'</div>'+
    tool('theme','theme:'+(theme==='dark'?'light':'dark'),l.theme,theme==='dark'?'sun':'moon',theme==='dark','square')+
    tool('reset','restart',l.reset,'rotate-ccw',null,'square')+tool('fullscreen','focus',l.fullscreen,focusMode?'minimize-2':'maximize-2',focusMode,'square')+
    tool('link','link',l.link,'external-link',null,'square')+tool('open-inspector','drawer:settings',l.view,'settings-2',null,'square drawerButton')+'</div>';
}
function inspector(){
  const l=labels(),item=current(),row=activeRow();
  const segment=(label,buttons)=>'<div><p>'+label+'</p><div class="switch">'+buttons.join('')+'</div></div>';
  return '<aside data-studio="inspector" class="inspector"><div class="between"><h2>'+l.view+'</h2>'+tool('close-inspector','drawer:settings',l.close,'x',null,'square drawerButton')+'</div>'+
    (guide?'<div class="guideBox">'+esc(studioCopy[guide])+studioButton('tab:flows',l.flows,'arrow-left')+'</div>':'')+
    '<div data-studio="viewport">'+segment(l.width+' · '+widths[viewport],Object.keys(widths).map(k=>tool(k,'viewport:'+k,l[k],'',k===viewport)))+'</div>'+
    segment(l.font,[100,150,200].map((n,i)=>tool('font'+n,'size:'+i,n+'%','',Number(big)===i)))+
    '<label>'+l.palette+'<select id="palette">'+palettes.map(p=>'<option value="'+p.id+'" '+(p===palette?'selected':'')+'>'+p.title+'</option>').join('')+
    '</select><span class="paletteBar">'+[...palette[theme].slice(0,4),palette[theme][5]].map(c=>'<i style="background:'+c+'"></i>').join('')+'</span></label>'+
    '<label>'+l.state+' · '+row.id+'<select data-studio="state" id="variant">'+(variant<0?'<option value="-1" disabled selected>'+l.live+'</option>':'')+
    item.states.map((v,i)=>'<option value="'+i+'" '+(i===variant?'selected':'')+'>'+esc(v)+'</option>').join('')+'</select></label>'+
    '<div class="between">'+studioButton('step:-1',l.previous,'chevron-left',null,'square')+tool('favorite','favorite',l.favorite,'',favorites.has(row.id))+studioButton('step:1',l.next,'chevron-right',null,'square')+'</div>'+
    '<label class="fault"><input data-studio="response" type="checkbox" id="fault" '+(failNext?'checked':'')+'>'+l.response+'</label>'+
    tool('user-flows','toFlows',l.flows,'list-checks')+'<div class="explanation"><b>'+l.notes+'</b><p>'+esc(variant>=0?row.action+' → '+row.expectedState:studioCopy['note.'+item.id])+'</p><small>'+l.hint+'</small></div></aside>';
}
function panel(){
  const l=labels();
  let body;
  if(tab==='prototype')body='<main class="workspace" data-studio="workspace">'+(drawer?'<div class="drawerShade" aria-hidden="true"></div>':'')+rail()+'<section data-studio="center">'+toolbar()+
    '<div class="stage" data-studio="canvas">'+device()+'</div></section>'+inspector()+'</main>';
  else if(tab==='flows')body=journeys();
  else if(tab==='design-system')body='<div class="subtabs">'+studioButton('kit:brand',l.brand,'palette',kitTab==='brand')+studioButton('kit:components',l.components,'component',kitTab==='components')+'</div>'+kit();
  else if(tab==='compare')body=comparison();
  else body=explorer();
  return '<div class="panel" role="tabpanel" data-studio="panel-'+tab+'">'+body+'</div>';
}
