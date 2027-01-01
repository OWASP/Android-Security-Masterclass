function revisionChanged() {
  if (editInfo) return form.target.trim() !== audit().target || form.reviewer.trim() !== audit().reviewer;
  const original = revisionBase;
  return Object.keys(original).some((k) => original[k] !== draft[k]);
}
function requestCancelEdit() {
  if (revisionChanged()) return modal('cancelChanges');
  if (editInfo) {
    editInfo = false;
    go('dashboard', 'noChange');
  } else cancelRevision();
}
const dirty = () => !!(draft.note.trim() || draft.attached || draft.choice);
const editing = () => editIndex !== null;
function openSection(i, message = '') {
  section = i;
  if (invalidSections.has(audit().id + ':' + section)) {
    draft = blank();
    go('scope');
    error = 'invalid';
    return render('page');
  }
  editIndex = null;
  const saved = audit().drafts?.[i];
  draft = saved ? { ...saved } : blank();
  const status = verdict(audit().sessions[i], i);
  go(
    ['partial', 'pending'].includes(status) ? (answers().length ? 'control' : 'scope') : 'result',
    message || (saved ? 'restored' : ''),
  );
}
function answerDraft(index) {
  const item = answers()[index];
  return {
    ...(item.fixture ? sampleNote(item.fixture) : {note:item.note || ''}),
    attached: !!item.attached,
    choice: item.choice,
    level: item.level || '',
  };
}
function beginRevision(index) {
  returnY = $('.content')?.scrollTop || 0;
  pausedDraft = { ...draft };
  editIndex = index;
  draft = answerDraft(index);
  revisionBase = {...draft};
  screen = index ? 'control' : 'scope';
}
function cancelRevision(message = 'unchanged') {
  const prior = pausedDraft;
  openSection(section, message);
  if (prior && screen !== 'result') {
    draft = prior;
    render();
  }
  if (screen === 'result') $('.content').scrollTop = returnY;
  pausedDraft = null;
}
function blockingReason() {
  if (!draft.choice) return 'pick';
  if (draft.choice === 'no' && !draft.level) return 'severity_needed';
  if (['scope_no', 'no'].includes(draft.choice) && !draft.note.trim()) return 'need_note';
  if (draft.choice === 'yes' && !draft.note.trim() && !draft.attached) return 'need_proof';
  if (editing() && !revisionChanged()) return 'same';
  return '';
}
function commitBar() {
  const reason = blockingReason();
  const last =
    answers().length === sizes[section - 1] || ['scope_no', 'scope_unknown'].includes(draft.choice);
  const label =
    error === 'writeFail' ? 'retryWrite' : editing() ? 'updateAnswer' : last ? 'finish' : 'commit';
  return (
    '<div id="commitBar">' +
    (reason ? '<div class="reason" role="status">' + message(reason) +
      (['need_note','need_proof'].includes(reason) ? actionButton('focusNote',t('review.decisionHelp'),'square-pen','text-btn') :
        reason === 'pick' ? actionButton('focusChoice', t('common.chooseDecision'),'arrow-right','text-btn') : '') + '</div>' : '') +
    '<button class="btn" data-do="commit" ' +
    (reason ? 'disabled' : '') +
    '>' +
    message(label) +
    icon('check') +
    '</button></div>'
  );
}
function refreshCommit() {
  if ($('#commitBar')) $('#commitBar').outerHTML = commitBar();
}
function commitAnswer(confirmed = false) {
  if (blockingReason()) return;
  const truncate =
    editIndex === 0 &&
    draft.choice !== 'scope_yes' &&
    (answers().length > 1 || pausedDraft?.choice || pausedDraft?.note || pausedDraft?.attached);
  if (truncate && !confirmed) return modal('scopeChange');
  run('saving', () => {
    const items = answers().slice();
    const index = editIndex ?? items.length;
    items[index] = { ...draft, level: draft.choice === 'no' ? draft.level : '' };
    audit().sessions[section] = truncate ? items.slice(0, 1) : items;
    if ((!editing() || truncate) && audit().drafts) delete audit().drafts[section];
    if (editing()) {
      if (truncate) pausedDraft = null;
      cancelRevision('updatedAnswer');
    } else openSection(section, 'saved');
  });
}
function reviewAction(action, value) {
  switch (action) {
    case 'focusNote':
      $('#note').focus();
      $('#note').scrollIntoView({block:'center'});
      break;
    case 'focusChoice':
      $('.decision').focus();
      $('.decision').scrollIntoView({block:'center'});
      break;
    case 'activeOnly':
      activeOnly = !activeOnly;
      listY = 0;
      render();
      $('.content').scrollTop = 0;
      break;
    case 'recheck':
    case 'edit':
    case 'previous':
      beginRevision(action === 'previous' ? answers().length - 1 : +value);
      go(screen);
      break;
    case 'cancelEdit':
      requestCancelEdit();
      break;
    case 'abandonEdit':
      if (editInfo) {
        editInfo = false;
        go('dashboard', 'noChange');
      } else cancelRevision();
      break;
    case 'commit':
      commitAnswer();
      break;
    case 'replaceScope':
      commitAnswer(true);
      break;
    case 'answer':
      if (value === 'no') return modal('severity');
      draft.choice = value;
      draft.level = '';
      error = notice = '';
      render();
      break;
    case 'level':
      draft.choice = 'no';
      draft.level = value;
      modal('');
      break;
    case 'good':
      run('busy_read', () => {
        draft.attached = true;
        overlay = '';
        notice = 'attachedOk';
        render();
      });
      break;
    case 'bad':
      overlay = '';
      error = 'evidence_error';
      render();
      $('.alert').scrollIntoView({ block: 'nearest' });
      break;
    case 'detach':
      draft.attached = false;
      error = '';
      notice = 'detached';
      render();
      break;
    case 'filter':
      filter = value;
      listY = 0;
      modal('');
      $('.content').scrollTop = 0;
      break;
    case 'clearSection':
      run('saving', () => {
        delete audit().sessions[section];
        if (audit().drafts) delete audit().drafts[section];
        pausedDraft = null;
        openSection(section, 'resetOk');
      });
      break;
  }
}
const glyphs = ['database', 'folder-open', 'key-round', 'package', 'logs', 'hard-drive-download'];
function question() {
  const n = editIndex ?? answers().length;
  if (error === 'invalid') return top(t('common.scope')) + body('<div class="stack">' + reference() + '<h2>' + topic() + '</h2>' + alertBox(error) + actionButton('back', returnLabel(),'arrow-left') + '</div>');
  const choices = n ? ['yes', 'no', 'unsure'] : ['scope_yes', 'scope_no', 'scope_unknown'];
  const invalid = ['need_proof', 'need_note'].includes(blockingReason());
  return (
    top(
      editing() ? t('common.editing') : n ? t('common.evidence_title') : t('common.scope'),
      editing() ? '' : n ? ib('reset', t('common.restart'), 'rotate-ccw') : '',
    ) +
    body(
      '<div class="stack"><div class="between">' +
        reference() +
        '<span class="sub">' +
        t('common.order') +
        ' ' +
        (n + 1) +
        ' / ' +
        (sizes[section - 1] + 1) +
        '</span></div>' +
        '<div class="steps" aria-hidden="true">' +
        Array.from(
          { length: sizes[section - 1] + 1 },
          (_, i) => '<i class="' + (i <= n ? 'filled' : '') + '"></i>',
        ).join('') +
        '</div><div class="sub">' +
        topic() +
        '</div><h2 class="prompt">' +
        promptAt(n) +
        '</h2>' +
        advisory(message('guide'), guideAt(n), 'book-open') +
        '<label class="field">' +
        t('common.masked') +
        '<textarea id="note" rows="3" maxlength="1000" aria-describedby="hint" aria-invalid="' +
        invalid +
        '" placeholder="' +
        t('common.note_hint') +
        '">' +
        esc(draft.note) +
        '</textarea><small id="hint">' +
        message('safe_note') +
        '</small><small id="noteCount">' + t('common.limit',{count:draft.note.length,max:1000}) + '</small></label>' +
        (error && !overlay ? alertBox(error) : '') +
        (draft.attached
          ? fileBlock(true)
          : actionButton('file', t('common.example') + ' · 1 MiB', 'paperclip', 'outline')) +
        '<h3>' +
        t('common.decision') +
        '</h3><div class="choices">' +
        choices
          .map((c, i) => {
            const selected = draft.choice === c;
            const label = message(c) + (selected && c === 'no' ? ' · ' + message('severity_' + draft.level) : '');
            return (
              '<button class="choice decision ' +
              (categories[c] || 'pass') +
              '" data-do="answer:' +
              c +
              '" aria-pressed="' +
              selected +
              '">' +
              icon(
                [
                  'circle-check',
                  n ? 'circle-exclamation-point' : 'circle-minus',
                  'circle-question-mark',
                ][i],
              ) +
              (selected && c === 'no' ? '<span class="bars" aria-hidden="true">' +
                '<i></i>'.repeat(['low','medium','high','critical'].indexOf(draft.level)+1) + '</span>' : '') +
              '<span class="grow">' +
              label +
              '</span>' +
              (selected ? icon('check') : c === 'no' ? icon('chevron-right') : '') +
              '</button>'
            );
          })
          .join('') +
        '</div>' +
        (editing()
          ? actionButton('cancelEdit', t('common.cancelEdit'), '', 'text-btn')
          : n
            ? actionButton('previous', message('previous'), 'arrow-left', 'text-btn')
            : '') +
        '</div>',
      commitBar(),
    )
  );
}
function reference() {
  return (
    '<a class="ref mono" href="https://mas.owasp.org/MASWE/MASVS-STORAGE/' +
    code(section) +
    '/" target="_blank" rel="noopener noreferrer">' +
    code(section) +
    icon('external-link', 15) +
    '</a>'
  );
}
const sampleDigest = 'SHA-256 · 8b2d5d43cf871be4d40e4f8e53bc284bd45cf001c93a627a9d345f4f44518b21';
function fileBlock(editable,index) {
  return (
    '<div class="box"><b>' +
    t('common.attached') +
    '</b><p class="mono">' + sampleDigest + '</p>' +
    (editable
      ? actionButton('detach', message('remove'), 'x', 'text-btn red')
      : actionButton('copy', message('save_file'), 'download', 'text-btn',index)) +
    '</div>'
  );
}
const domainCode = d => 'MASVS-' + d.id.toUpperCase();
const domainIcons = [
  'database',
  'key-round',
  'fingerprint-pattern',
  'globe',
  'smartphone',
  'code',
  'shield',
  'eye-off',
];
function topicList(searching = false) {
  const { statuses } = summary(audit());
  const norm = text => text.toLocaleLowerCase(lang).normalize('NFD').replace(/\p{M}/gu,'').replaceAll('ı','i').replace(/[\s-]/g,'');
  const term = norm(query);
  const ids = searching ? domains.flatMap((d) => d.ids) : domains[domain].ids;
  const list = ids.filter((i) =>
    searching
      ? (!activeOnly || i <= sizes.length) && norm(code(i) + ' ' + locales[lang][key(i) + '_title']).includes(term)
      : filter === 'all' || filter === statuses[i - 1] || (filter === 'warning' && needsEvidence(audit().sessions[i])) || (filter === 'draft' && audit().drafts?.[i]),
  );
  return (
    (searching
      ? '<p role="status" class="sub">' + plural('review.searchCount',{count:list.length}) + '</p>'
      : '') +
    '<div class="sections">' +
    (list
      .map(
        (i) =>
          '<button class="section" data-do="section:' +
          i +
          '">' +
          '<span class="grow"><b>' +
          topic(i) +
          '</b><span class="meta"><span class="mono">' +
          code(i) +
          '</span>' +
          (audit().drafts?.[i] ? pill('partial', t('common.draft')) : '') +
          (needsEvidence(audit().sessions[i]) && statuses[i - 1] !== 'warning' ? pill('warning') : '') +
          (statuses[i - 1]
            ? pill(statuses[i - 1])
            : '<span class="planned">' + t('common.planned') + '</span>') +
          '</span></span>' +
          icon('chevron-right', 18) +
          '</button>',
      )
      .join('') ||
      '<div class="centered">' +
        tile('search') +
        '<p>' +
        (searching && activeOnly ? t('common.filteredEmpty') : message(searching ? 'search_empty' : 'no_match')) +
        '</p>' +
        actionButton(
          searching ? activeOnly ? 'activeOnly' : 'clearQuery' : 'filter:all',
          searching && activeOnly ? t('common.showCatalog') : message(searching ? 'clear_search' : 'clear'),
          '',
          'text-btn',
        ) +
        '</div>') +
    '</div>'
  );
}
