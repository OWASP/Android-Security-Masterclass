let imageFailure=[],imageRequests=[],imageNames=[],images=[],compareMode='side',zoom=1,opacity=50;
function comparison(){
  const l=labels();
  return '<main class="kit"><div class="kit-wrap"><h1>'+l.compare+'</h1><p>'+l.versionDelta+'</p><p>'+l.compareHint+'</p><div class="subtabs">'+
    [l.reference,l.implementation].map((name,i)=>'<label class="imagePicker">'+name+'<span>'+studioCopy.chooseImage+'</span><input type="file" aria-label="'+name+'" accept="image/png" data-image="'+i+'"><small>'+esc(imageNames[i]||studioCopy.noImage)+'</small></label>').join('')+'</div><div class="subtabs">'+
    ['side','overlay','split','diff'].map(id=>studioButton('compare:'+id,l[id],'',id===compareMode)).join('')+
    '<input '+(['split','overlay'].includes(compareMode)?'':'hidden')+' id="opacity" aria-label="'+l.overlay+'" type="range" value="'+opacity+'"><label>'+l.zoom+'<input type="range" min="20" max="300" id="zoom" value="'+zoom*100+'"></label></div>'+
    '<output id="difference"></output><div class="compareCanvas"><canvas hidden></canvas></div></div></main>';
}
function drawComparison(){
  if(!$('#difference'))return;
  const [a,b]=images,c=$('.compareCanvas canvas'),out=$('#difference');
  c.hidden=true;
  out.textContent=imageFailure.some(Boolean)?labels().failed:'';
  if(!a||!b)return;
  if(a.width!==b.width||a.height!==b.height){out.textContent=labels().mismatch;return}
  const w=a.width,h=a.height,side=compareMode==='side';
  c.width=side?2*w:w;c.height=h;c.hidden=false;
  c.style.width=(zoom*100)+'%';
  const ctx=c.getContext('2d');
  ctx.drawImage(a,0,0);
  if(compareMode==='diff')ctx.globalCompositeOperation='difference';
  if(compareMode==='overlay')ctx.globalAlpha=opacity/100;
  if(compareMode==='split'){ctx.beginPath();ctx.rect(0,0,w*opacity/100,h);ctx.clip()}
  ctx.drawImage(b,side?w:0,0);
  out.textContent=w+' × '+h+' · '+Math.round(zoom*100)+'%';
}
