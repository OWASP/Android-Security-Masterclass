let studioCopy;
function studioCount(n, key) {
  const suffix = new Intl.PluralRules(lang).select(n)==='one' ? 'One' : '';
  return n.toLocaleString(lang)+' '+studioCopy[key+suffix];
}
function setLocale(value) {
  if (!localeConfig.supported.includes(value)) throw Error('Unsupported locale: ' + value);
  lang = value;
  studioCopy = studioCatalogs[lang];
  document.documentElement.lang = lang;
  document.title = studioCopy.title;
  // Only presentation fields change. IDs, sample data, user input and selections stay in place.
  for (const row of exportRows) {
    for (const key of ['label','action','expectedState']) row[key] = studioCopy[row.id+'.'+key];
  }
  for (const item of registry) {
    item.label = resource(item.titleKey);
    for (const row of exportRows) if (row.screen===item.id) item.states[row.variant]=row.label;
  }
  for (const p of palettes) {
    p.title = studioCopy['palette.'+p.id+'.title'];
    p.note = studioCopy['palette.'+p.id+'.note'];
  }
}
function formatText(text,params) {
  return esc(text.replace(/\{(\w+)\}/g,(_,k)=>{
    if(!Object.hasOwn(params,k)) throw Error('Missing parameter '+k);
    return typeof params[k] === 'number' ? params[k].toLocaleString(lang) : params[k];
  }));
}
// Android XML resource IDs and decision codes share the same local key.
function resource(k) {
  const id = Object.hasOwn(aliases,k) ? aliases[k] : k;
  const key = id.slice(id.indexOf('.')+1);
  const value = locales[lang][key] ?? locales[localeConfig.fallback][key];
  if (value === undefined) throw Error('Missing resource '+k);
  return value;
}
function message(key,params={}) { return formatText(resource(key),params); }
const t = message;
function plural(key,params) {
  const forms = resource(key);
  return formatText(forms[new Intl.PluralRules(lang).select(params.count)] ?? forms.other, params);
}

const localeOptions = () => localeConfig.supported.map(code=>[code,localeConfig.names[code]]);
function previewLanguage(id = 'previewLocale') {
  if (localeConfig.supported.length < 2) return '';
  return '<label class="previewLanguage" lang="'+lang+'">'+icon('languages',18)+
    '<select '+(id==='previewLocale'?'data-studio="locale" ':'')+'id="'+id+'" aria-label="'+t('common.previewLanguage')+'" title="'+t('common.previewLanguage')+'">'+
    localeOptions().map(([code,name])=>'<option lang="'+code+'" value="'+code+'" '+
       (lang===code?'selected':'')+'>'+esc(name)+'</option>').join('')+'</select></label>';
}
