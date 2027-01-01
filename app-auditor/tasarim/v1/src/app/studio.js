const printingBook = ['#print','#export'].includes(location.hash);
const stateCount = registry.reduce((sum, item) => sum + item.states.length, 0);
const studioButton = (cmd, label, glyph, selected, cls = '') =>
  '<button class="' +
  cls +
  '" data-ui="' +
  cmd +
  '" ' +
  (selected == null ? '' : 'aria-pressed="' + selected + '"') +
  ' aria-label="' +
  label +
  '" title="' +
  label +
  '">' +
  (glyph ? icon(glyph, 18) : '') +
  '<span>' +
  label +
  '</span></button>';
const current = () =>
  variant >= 0
    ? registry.find((x) => x.id === scene)
    : registry.find((x) => x.id === overlay) || registry.find((x) => x.id === screen);
function device() {
  return (
    '<div class="phone" data-studio="phone" data-state="' + activeRow().id + '" lang="' + lang + '" data-platform="' + platform + '"><div data-screen="' + screen + '" data-overlay="' + overlay + '" data-topic="' + section + '" class="display ' +
    platform +
    (big ? ' large-text' : '') + (big===2?' double-text':'') +
    '" style="' +
    paint(palette, theme) +
    '" data-theme="' +
    theme +
    '" lang="' +
    lang +
    '"><div class="status between" aria-hidden="true"><span>9:41</span><i class="lens"></i><div class="row">' +
    icon('signal', 16) +
    icon('wifi', 16) +
    icon('battery-full', 21) +
    '</div></div><div class="page" ' +
    (overlay || busy ? 'inert' : '') +
    '>' +
    views[screen]() +
    '</div>' +
    dialog() +
    (busy
      ? '<div class="busy" role="status"><div class="row">' +
        icon('refresh-cw') +
        message(busy) +
        '</div></div>'
      : '') +
    '<div class="bottom"><div class="gesture"></div></div></div></div>'
  );
}
let returnFocus = '';
function prependNotice(markup) { $('.page').insertAdjacentHTML('afterbegin',markup); }
function render(mode = '') {
  const y = mode === 'page' ? scroll : ($('.content')?.scrollTop ?? scroll);
  const rail = $('.rail')?.scrollTop || 0,
    inspectorY = $('.inspector')?.scrollTop || 0;
  const focused = document.activeElement;
  const ui = focused?.dataset.ui;
  const actionFocus = focused?.dataset.do;
  const sheetY = mode === 'modal' || mode === 'page' ? 0 : ($('.sheet')?.scrollTop ?? 0);
  if (mode === 'modal' && overlay && !focused?.closest('.sheet')) returnFocus = focused?.dataset.do || '';
  if ($('#flowQuery')) rememberJourneyFilters();
  const studio = $('#studio');
  studio.className =
    (focusMode && tab === 'prototype' ? 'focus ' : '') + (drawer ? 'drawer ' + drawer : '');
  studio.dataset.studio = 'shell';
  studio.innerHTML = header() + panel();
  if (tab !== 'prototype') {
    if (ui) $('[data-ui="' + ui + '"]')?.focus({ preventScroll: true });
    if (tab === 'compare') drawComparison();
    if (tab === 'flows') restoreJourneyFilters();
    return;
  }
  filterIndex();
  if (drawer) {
    $('[data-studio=center]').inert = true;
    const side = $(drawer==='menu'?'.rail':'.inspector');
    side.setAttribute('role','dialog');
    side.setAttribute('aria-label',side.querySelector('h2').textContent);
  }
  if (notice)
    prependNotice(
      '<div role="status" class="notice ' +
        (neutralNotices.includes(notice) ? 'neutral' : 'positive') +
        '">' +
        icon(neutralNotices.includes(notice) ? 'info' : 'circle-check', 18) +
        message(notice) +
        ib('dismiss', message('close'), 'x') +
        '</div>',
    );
  if (busy) {
    document.querySelectorAll('.display button').forEach((b) => (b.disabled = true));
    if (variant < 0) document.querySelectorAll('#variant,[data-ui^="tab:"],[data-ui^="jump:"],[data-ui="restart"],[data-ui="toFlows"],[data-ui^="step:"],[data-ui^="sample:"]').forEach(b=>b.disabled = true);
  }
  fit();
  $('.content').scrollTop = y;
  if ($('.sheet')) $('.sheet').scrollTop = sheetY;
  if (mode === 'page' && scene === 'control' && [4, 5, 6, 9, 10, 14, 18, 19, 20, 22].includes(variant))
    $('.content').scrollTop = $('.content').scrollHeight;
  if (mode === 'page' && error) ($('.sheet .alert') || $('.alert'))?.scrollIntoView({ block: 'nearest' });

  $('.rail').scrollTop = rail;
  $('.inspector').scrollTop = inspectorY;
  if (drawer) drawerFocus(drawer);
  else if (mode === 'page' && scene === 'create' && variant === 3) $('#target').focus();
  else if (overlay && !busy) $('.sheet').focus({ preventScroll: true });
  else if (mode === 'modal' && returnFocus && $('[data-do="' + returnFocus + '"]'))
    $('[data-do="' + returnFocus + '"]')?.focus({ preventScroll: true });
  else if (mode === 'page' || mode === 'modal') $('.content').focus({ preventScroll: true });
  else if (actionFocus && !busy) $('[data-do="' + actionFocus + '"]')?.focus({preventScroll:true});
  else if (ui) $('[data-ui="' + ui + '"]')?.focus({ preventScroll: true });
}
function configure(cmd, value, source) {
  if (workAction(cmd,value,source)) return;
  if (cmd === 'clearFlows') {
    $('#flowQuery').value = $('#flowGroup').value = '';
    filterFlows();
    $('#flowQuery').focus();
    return;
  }
  if (busy && ['tab','jump','sample','restart','guide'].includes(cmd) && variant < 0) return;
  if (cmd === 'guide') {
    const [id,n] = value.split('/');
    const group = source.closest('[data-flow]');
    const description = journeyRoutes[Number(group.dataset.flow)].key+'.hint';
    jump(id,+n);
    guide = description;
    render();
    return;
  }
  if (cmd === 'sample') {
    const [id, n] = value.split('/');
    jump(id, +n);
    return;
  }
  if (cmd === 'jump') {
    if (value === 'passExample') jump('result', 1);
    else jump(value);
    return;
  }
  if (cmd === 'restart') {
    if (document.fullscreenElement) document.exitFullscreen().catch(()=>fit());
    palette = palettes.find(p=>p.id==='original');
    viewport = 'standard';
    indexQuery = '';
    theme = palette.mode;
    platform = 'android';

    big = focusMode = false;
    jump('dashboard');
    return;
  }
  if (cmd === 'focus') {
    focusMode = !focusMode;
    if (focusMode && document.fullscreenEnabled) $('#studio').requestFullscreen().catch(()=>fit());
    if (!focusMode && document.fullscreenElement) document.exitFullscreen().catch(()=>fit());
    tab = 'prototype';
  }
  if (cmd === 'tab') {
    tab = value;
    if (value === 'flows') history.replaceState(null, '', '#flows');
    else history.replaceState(null, '', '#' + scene + (variant > 0 ? '/' + variant : ''));
  }
  if (cmd === 'drawer') drawer = drawer === value ? '' : value;
  if (cmd === 'theme') theme = value;

  if (cmd === 'size') big = +value;
  if (cmd === 'platform') platform = value;
  if (cmd !== 'drawer' && ['tab', 'focus'].includes(cmd)) drawer = '';
  render();
  if(cmd==='drawer') drawerFocus(value);
}
function handle(action, value) {
  if (busy) return;
  variant = -1;
  if (action === 'locale') {
    setLocale(value);
    refreshExampleNotes();
    modal('');
    return;
  }
  if (action === 'copy') copyIndex = +value;
  if (['language', 'report', 'about', 'delete', 'filters', 'reset', 'file', 'copy'].includes(action)) {
    modal(action);
    return;
  }
  switch (action) {
    case 'back':
      back();
      break;
    case 'expand':
      expanded = expanded === +value ? -1 : +value;
      render();
      $('[data-do="expand:' + value + '"]').focus({ preventScroll: true });
      break;
    case 'scaleMode':
      scaleMode = +value;
      variant = scaleMode;
      expanded = -1;
      render();
      break;
    case 'cancel':
      cancelDialog();
      break;
    case 'dismiss':
      notice = '';
      render();
      break;
    case 'discard':
      leaveWork(false);
      break;
    case 'keep':
      leaveWork(true);
      break;
    case 'returnForm':
      returnedForm = +value;
      form = { ...formDrafts[returnedForm] };
      go('create', 'restored');
      break;
    case 'editInfo':
      editInfo = true;
      form = { target: audit().target, reviewer: audit().reviewer };
      go('create');
      break;
    case 'domain':
      dashboardY = $('.content').scrollTop;
      listY = 0;
      domain = +value;
      filter = 'all';
      go('topics');
      break;
    case 'search':
      dashboardY = $('.content').scrollTop;
      activeOnly = false;
      listY = 0;
      query = '';
      go('search');
      $('#query').focus();
      break;
    case 'clearQuery':
      if (!query) activeOnly = false;
      listY = 0;
      query = '';
      go('search');
      $('#query').focus();
      break;
    case 'section':
      if (screen === 'dashboard') dashboardY = $('.content').scrollTop;
      origin = screen;
      listY = $('.content').scrollTop;
      section = +value;
      draft = blank();
      if (section > sizes.length) go('planned');
      else openSection(section);
      break;
    case 'simulate':
      simulateExport();
      break;
    default:
      archiveAction(action, value);
      reviewAction(action, value);
  }
}
document.addEventListener('click', (e) => {
  if(e.target.classList.contains('drawerShade')) {
    const old=drawer;drawer='';render();drawerFocus(old);return;
  }
  const b = e.target.closest('button');
  if (b?.dataset.ui) configure(...b.dataset.ui.split(':'),b);
  else if (b?.dataset.do) handle(...b.dataset.do.split(':'),b.dataset.index);
  else if (e.target.classList.contains('scrim') && !busy) cancelDialog();
});
document.addEventListener('change', (e) => {
  if (e.target.id === 'previewLocale') {
    const kitScroll = $('.kit')?.scrollTop;
    const expanded = new Map([...document.querySelectorAll('details')].map((d,i)=>[d.dataset.owner||i,d.open]));
    setLocale(e.target.value);
    refreshExampleNotes();
    render();
    document.querySelectorAll('details').forEach((d,i)=>{if(expanded.has(d.dataset.owner||i))d.open=expanded.get(d.dataset.owner||i)});
    if ($('.kit')) $('.kit').scrollTop = kitScroll;
    $('#previewLocale').focus({preventScroll:true});
    return;
  }
  if (e.target.id === 'flowGroup') filterFlows();
  if (e.target.id === 'fault') failNext = e.target.checked;
  if (e.target.id === 'palette') {
    palette = palettes.find((p) => p.id === e.target.value);
    theme = palette.mode;
    render();
    $('#palette').focus();
  }
  if (e.target.id === 'variant' && !busy) {
    jump(current().id, +e.target.value);
    $('#variant').focus();
  }
});
document.addEventListener('input', (e) => {
  const { id, value } = e.target;
  if (id === 'flowQuery') filterFlows();
  if (id === 'target' || id === 'reviewer') {
    form[id] = value;
    if (value.trim()) {
      e.target.setAttribute('aria-invalid', 'false');
      $('#' + id + '-error')?.remove();
      e.target.removeAttribute('aria-describedby');
    }
  }
  if (id === 'note') {
    delete draft[sampleNoteKey];
    draft.note = value;
    refreshCommit();
    $('#noteCount').textContent = t('common.limit',{count:value.length,max:1000});
    e.target.setAttribute('aria-invalid', String(['need_note','need_proof'].includes(blockingReason())));
    if (value.trim() && ['need_note', 'need_proof'].includes(error)) {
      e.target.setAttribute('aria-invalid', 'false');
      $('.alert')?.remove();
      error = '';
    }
  }
  if (id === 'query') {
    query = value;
    listY = $('.content').scrollTop = 0;
    $('#hits').innerHTML = topicList(true);
  }
});
document.addEventListener('keydown', (e) => {
  if (printingBook) return;
  if (e.key === 'Enter' && !busy && !overlay && !e.isComposing && ['target','reviewer'].includes(e.target.id)) {
    e.preventDefault();
    if (e.target.id === 'target') $('#reviewer').focus();
    else handle('start');
    return;
  }
  if (e.key==='Escape' && $('.versions')?.open) {
    e.preventDefault();$('.versions').open=false;$('[data-studio=versions]').focus();return;
  }
  if (e.key==='Escape' && drawer) {
    const old=drawer; drawer=''; render(); drawerFocus(old); return;
  }
  if (e.target.id === 'previewLocale' && e.key !== 'Escape') return;
  if (e.key === 'Escape' && !busy) {
    if (drawer) {
      drawer = '';
      render();
    } else if (tab === 'prototype' && overlay) cancelDialog();
    else if (focusMode) {
      focusMode = false;
      render();
    } else if (tab === 'prototype') handle('back');
  }
  if (e.key==='Tab' && drawer && e.target.closest('aside')) {
    const nodes=[...e.target.closest('aside').querySelectorAll('input,select,button')].filter(n=>!n.disabled && n.getClientRects().length);
    if(e.shiftKey && nodes[0]===e.target){e.preventDefault();nodes.at(-1).focus()}
    if(!e.shiftKey && nodes.at(-1)===e.target){e.preventDefault();nodes[0].focus()}
    return;
  }
  if (e.key === 'Tab' && $('.sheet') && !drawer) {
    const nodes = [...document.querySelectorAll('.sheet button')];
    if (e.shiftKey && [nodes[0], $('.sheet')].includes(document.activeElement)) {
      e.preventDefault();
      nodes.at(-1).focus();
    }
    if (!e.shiftKey && document.activeElement === nodes.at(-1)) {
      e.preventDefault();
      nodes[0].focus();
    }
  }
});
addEventListener('resize', ()=>{
  if (drawer && innerWidth>=1200) { drawer='';render(); }
  fit();
});
document.addEventListener('fullscreenchange',()=>{
  if (!document.fullscreenElement && focusMode) { focusMode=false; render(); }
  fit();
});
function fromHash() {
  if (location.hash === '#flows') {
    jump('dashboard');
    history.replaceState(null, '', '#flows');
    tab = 'flows';
    render();
    return;
  }
  const [id, num] = location.hash.slice(1).split('/');
  const item = registry.find((r) => r.id === id) || registry[2];
  jump(item.id, item.states[+num] ? +num : 0);
}
async function prepareBook() {
  const book = document.createElement('main');
  book.id = 'book';
  book.inert = true;
  const tools = document.createElement('div');
  tools.className = 'printTools';
  tools.textContent = studioCopy.printWait;
  document.body.append(tools, book);
  document.body.classList.add('printingBook');
  document.title = studioCopy.printName + studioVersions.at(-1) + ' — ' + stateCount + studioCopy.printCount;
  try {
    palette = palettes.find(p => p.id === 'original');
    theme = 'light';
    jump('dashboard');
    await document.fonts.ready;
    for (const item of registry) {
      for (const [i, label] of item.states.entries()) {
        jump(item.id, i);
        clearTimeout(timeout);
        const page = document.createElement('article');
        const caption = document.createElement('strong');
        caption.textContent = exportRows.find(r=>r.screen===item.id && r.variant===i).id +
          ' · ' + item.label + ' — ' + label;
        const display = $('.display');
        const content = $('.content');
        const y = content.scrollTop;
        page.append(caption, display);
        book.append(page);
        // Printed overflow containers start at zero. Preserve the scenario's visible portion.
        content.scrollTop = 0;
        for (const child of content.children) child.style.translate = '0 -' + y + 'px';
      }
    }
    $('#studio').remove();
    await document.fonts.ready;
    tools.textContent = book.children.length + studioCopy.printProfile;
    tools.insertAdjacentHTML('afterbegin',previewLanguage('printLocale'));
    if ($('#printLocale')) $('#printLocale').onchange=e=>{
      const target=new URL(location.href);
      target.searchParams.set('locale',e.target.value);
      location.replace(target.href);
    };
    const button = document.createElement('button');
    button.textContent = studioCopy.printAction;
    button.onclick = () => window.print();
    const zip = document.createElement('a');
    zip.href='?locale='+lang+'#export';
    zip.textContent = stateCount + studioCopy.printZip;
    zip.onclick = () => { location.href=zip.href; if(location.hash==='#export') location.reload(); };
    tools.append(zip, ' ', button);
    window.scrollTo(0, 0);
  } catch (e) {
    tools.textContent = studioCopy.printError + e.message;
  }
}
restoreProfile();
const requestedLocale=new URLSearchParams(location.search).get('locale');
setLocale(localeConfig.supported.includes(requestedLocale) ? requestedLocale : localeConfig.default);
if (location.hash === '#export') openCenter(studioVersions.at(-1));
else if (printingBook) {
  prepareBook();
} else {
  addEventListener('hashchange', () => ['#print','#export'].includes(location.hash) ? location.reload() : fromHash());
  fromHash();
}
