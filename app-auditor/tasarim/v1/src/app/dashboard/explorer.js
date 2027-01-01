function explorer(){
  const l=labels();
  return '<main class="kit"><div class="kit-wrap"><h1>'+(tab==='screens'?l.screens:l.scenarios)+'</h1>'+
    (tab==='scenarios'?'<p>'+l.recovery+'</p>':'')+'<div class="subtabs"><input type="search" id="exploreTerm" aria-label="'+l.search+'" placeholder="'+l.search+'" value="'+esc(explorerQuery)+'">'+
    '<select id="groups" aria-label="'+l.screens+'">'+['','archive','review','report'].map((id,i)=>'<option value="'+id+'" '+(id===groupFilter?'selected':'')+'>'+[l.all,l.groupArchive,l.groupReview,l.groupReport][i]+'</option>').join('')+'</select>'+
    studioButton('stars',l.favorite,'',onlyStars)+studioButton('grid',grid?l.list:l.grid,'layers')+
    '<a id="exportSelection" target="_blank" rel="noopener" href="?locale='+lang+'&ids='+[...chosenRows].join(',')+'#export">'+l.export+' · '+chosenRows.size+'</a></div><div id="results">'+results()+'</div></div></main>';
}
function results(){
  let count=0;
  const groups=registry.map(r=>{
    if(groupFilter&&groupFilter!==r.feature)return '';
    const hits=exportRows.filter(a=>a.screen===r.id&&(!onlyStars||favorites.has(a.id))&&
      (a.id+' '+r.label+' '+r.states[a.variant]+' '+a.action).toLocaleLowerCase(lang).includes(explorerQuery.trim().toLocaleLowerCase(lang)));
    count+=hits.length;
    if(!hits.length)return '';
    return '<details data-owner="'+r.id+'" open><summary>'+esc(r.label)+' · '+hits.length+'</summary><div class="'+(grid?'cards':'rows')+'">'+hits.map(a=>
      '<article><label><input type="checkbox" data-pick="'+a.id+'" '+(chosenRows.has(a.id)?'checked':'')+'>'+a.id+'</label>'+
      studioButton('sample:'+r.id+'/'+a.variant,r.states[a.variant],'arrow-up-right')+
      (tab==='scenarios'?'<p>'+esc(a.action)+' → '+esc(a.expectedState)+'</p>':'')+'</article>').join('')+'</div></details>';
  }).join('');
  return count?'<b>'+count+' / '+stateCount+'</b>'+groups:labels().empty;
}
