const $ = (s) => document.querySelector(s);
const esc = (v) =>
  String(v).replace(
    /[&<>"']/g,
    (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c],
  );
function registerScreen(id,draw) {
  if (views[id]) throw Error('Duplicate screen ' + id);
  views[id] = draw;
}
let palette =
  palettes.find((p) => p.id === new URLSearchParams(location.search).get('palette')) ||
  palettes.find((p) => p.id === 'original');
let lang = localeConfig.default,
  platform = 'android',
  theme = palette.mode,
  tab = 'prototype',
  focusMode = false,
  big = false,
  drawer = '',
  scene,
  variant,
  screen,
  overlay = '',
  error = '',
  notice = '',
  busy = '',
  scroll = 0;
let guide = '';
let copyIndex = 2;
let activeOnly, invalidSections, archiveY, dashboardY, revisionBase, returnY = 0;
let expanded,
  scaleMode,
  domain,
  query,
  origin,
  records,
  active,
  section,
  filter,
  form,
  draft,
  listY = 0,
  timeout;
// Mark untouched demonstration notes independently of their displayed text.
const sampleNoteKey = Symbol('sample');
function sampleNote(key) { return {note:resource(key),[sampleNoteKey]:key}; }
function refreshExampleNotes(){
  for(const entry of [draft,revisionBase,pausedDraft,...(records||[]).flatMap(r=>Object.values(r.drafts||{}))]){
    if(entry?.[sampleNoteKey])entry.note=resource(entry[sampleNoteKey]);
  }
}
const blank = () => ({ note: '', attached: false, choice: '', level: '' });
const audit = () => records[active];
const answers = () => audit().sessions[section] || [];
const code = (i) => 'MASWE-' + String(i).padStart(4, '0');
const key = (n = section) => 'm' + n;
const topic = (n = section) => message(key(n) + '_title');
const promptAt = (n) => message(key() + (n ? '_c' + n + '_question' : '_scope'));
const guideAt = (n) => message(key() + (n ? '_c' + n + '_evidence' : '_inventory'));
const noteOf = (a) => (a.fixture ? message(a.fixture) : esc(a.note));
const categories = {
  yes: 'pass',
  no: 'fail',
  unsure: 'warning',
  scope_unknown: 'warning',
  scope_no: 'info',
};
const symbols = {
  pass: 'circle-check',
  fail: 'circle-exclamation-point',
  warning: 'triangle-exclamation-point',
  info: 'circle-minus',
  pending: 'circle-dashed',
  partial: 'clock-3',
};
function verdict(items, i) {
  if (!items) return 'pending';
  if (items[0]?.choice === 'scope_no') return 'info';
  if (items[0]?.choice === 'scope_unknown') return 'warning';
  if (items.length <= sizes[i - 1]) return 'partial';
  if (items.some((a) => a.choice === 'no')) return 'fail';
  return items.some((a) => a.choice === 'unsure') ? 'warning' : 'pass';
}
function needsEvidence(items) {
  return items?.some(a => ['unsure','scope_unknown'].includes(a.choice));
}
function returnLabel() {
  return message(origin === 'dashboard' ? 'listReturn' : origin === 'search' ? 'searchReturn' : 'back_list');
}
function summary(record) {
  const counts = { pass: 0, fail: 0, warning: 0, info: 0 };
  let resolved = 0;
  const statuses = sizes.map((_, i) => {
    const items = record.sessions[i + 1],
      status = verdict(items, i + 1);
    let missing = false;
    for (const item of items || []) {
      const type = categories[item.choice];
      if (type) counts[type]++;
      if (type === 'warning') missing = true;
    }
    if (!missing && !['pending', 'partial'].includes(status)) resolved++;
    return status;
  });
  return { resolved, counts, statuses };
}
function go(to, message = '') {
  clearTimeout(timeout);
  scroll = to === 'archive' ? archiveY : to === 'dashboard' ? dashboardY : to === origin ? listY : 0;
  screen = to;
  overlay = error = busy = '';
  notice = message;
  render('page');
}
function modal(id) {
  overlay = id;
  error = notice = '';
  render('modal');
}
function run(label, done) {
  if (busy) return;
  busy = label;
  error = notice = '';
  render();
  timeout = setTimeout(() => {
    busy = '';
    if (failNext) {
      failNext = false;
      error =
        overlay === 'leave' ? 'draftError' : label === 'loading'
          ? 'storage_error'
          : label === 'busy_read'
            ? 'evidence_error'
            : overlay === 'report'
              ? 'export_failure'
              : overlay === 'copy'
                ? 'file_error'
                : overlay
                  ? 'operationFail'
                  : 'writeFail';
      if (label === 'busy_read') overlay = '';
      render();
      ($('.sheet .alert') || $('.alert'))?.scrollIntoView({ block: 'nearest' });
      return;
    }
    done();
  }, 480);
}
function back() {
  if (overlay) return cancelDialog();
  if (screen === 'scale') return jump('dashboard');
  if (screen === 'dashboard') return go('archive');
  if (['topics', 'search'].includes(screen)) return go('dashboard');
  if (screen === 'archive') return;
  if (editIndex !== null) return requestCancelEdit();
  if (screen === 'create') {
    if (editInfo) return requestCancelEdit();
    if (form.target.trim() || form.reviewer.trim() || returnedForm !== null) return modal('leave');
    return go('archive');
  }
  if (['control', 'scope'].includes(screen) && (dirty() || audit().drafts?.[section])) return modal('leave');
  go(origin);
}
function jump(id, v = 0) {
  clearTimeout(timeout);
  const item = registry.find((x) => x.id === id) || registry[2];
  listY = archiveY = dashboardY = returnY = 0;
  guide = '';
  copyIndex = 2;
  activeOnly = false;
  invalidSections = new Set();
  scene = item.id;
  variant = v;
  tab = 'prototype';
  drawer = '';
  resetWork();
  records = samples();
  active = 0;
  domain = 0;
  query = '';
  origin = 'topics';
  section = 1;
  filter = 'all';
  form = { target: '', reviewer: '' };
  draft = blank();
  screen = scene;
  overlay = notice = error = busy = '';
  scroll = 0;
  if (scene === 'scale') {
    expanded = -1;
    scaleMode = v;
  }
  if (scene === 'archive') {
    if (v === 1) records = [];
    if (v === 2) busy = 'loading';
    if (v === 3) error = 'storage_error';
  }
  if (scene === 'create' && v) {
    form = { target: 'Atlas Mobil · 4.8.2 · Pixel 9 Pro', reviewer: 'Ece Kaya' };
    if (v === 2) error = 'save_error';
  }
  if (scene === 'dashboard') {
    if (v === 1) audit().sessions = {};
    if (v === 2) complete(audit());
    if (v === 3) overlay = 'about';
  }
  if (scene === 'topics') {
    if (v === 1) domain = 1;
    if (v === 2) {
      filter = 'pass';
      audit().sessions = {};
    }
  }
  if (scene === 'search') query = ['', '0078', 'xyz123'][v];
  if (scene === 'planned') {
    domain = 1;
    section = 7;
  }
  if (scene === 'scope') {
    section = 6;
    if (v === 1) { Object.assign(draft,sampleNote('excluded_note')); draft.choice = 'scope_no'; }
    if (v === 2) { error = 'invalid'; invalidSections.add(audit().id + ':' + section); }
  }
  if (scene === 'control' || scene === 'severity') {
    section = 5;
    screen = 'control';
    if (v === 1 || v === 4 || scene === 'severity') Object.assign(draft,sampleNote('finding_note'));
    if (v === 2) draft.attached = true;
    if (v === 3) error = 'evidence_error';
    if (v === 4) error = 'save_error';
    if (scene === 'severity') overlay = 'severity';
  }
  if (scene === 'result') {
    section = [2, 1, 3, 4, 2][v];
    if (v === 4) overlay = 'copy';
  }
  if (scene === 'report' || scene === 'delete') {
    screen = 'dashboard';
    overlay = scene;
    if (v === 1) {
      overlay = '';
      notice = 'demo_ok';
    }
    if (v === 2) error = 'export_failure';
  }
  if (scene === 'reset') {
    screen = 'result';
    section = 2;
    overlay = 'reset';
  }
  scenario(scene, v);
  if (!printingBook) history.replaceState(null, '', '#' + scene + (v ? '/' + v : ''));
  render('page');
  if (busy === 'loading')
    timeout = setTimeout(() => {
      variant = 0;
      go('archive');
    }, 1700);
}
