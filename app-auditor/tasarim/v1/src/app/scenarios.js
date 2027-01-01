let editIndex, editInfo, formDrafts, failNext, pausedDraft;
const neutralNotices = ['noChange','cancelReport','cancelDelete','cancelled', 'unchanged', 'severityCancel', 'dropped', 'detached'];
function resetWork() {
  editIndex = null;
  editInfo = failNext = false;
  formDrafts = [];
  pausedDraft = null;
}
function cancelNotice(id) { return id === 'delete' ? 'cancelDelete' : id === 'report' ? 'cancelReport' : 'cancelled'; }
function cancelDialog() {
  const message =
    overlay === 'severity'
      ? 'severityCancel'
      : ['report', 'file', 'copy', 'reset', 'delete', 'scopeChange'].includes(overlay)
        ? cancelNotice(overlay)
        : '';
  overlay = '';
  error = invalidSections.has(audit()?.id + ':' + section) && screen === 'scope' ? 'invalid' : '';
  notice = message;
  render('modal');
}
function leaveWork(keep) {
  if (keep) return run('saving', () => finishLeave(true));
  finishLeave(false);
}
function finishLeave(keep) {
  const message = keep ? 'kept' : 'dropped';
  if (screen === 'create') {
    if (returnedForm !== null) formDrafts.splice(returnedForm, 1);
    if (keep && (form.target.trim() || form.reviewer.trim())) formDrafts.unshift({ ...form });
    returnedForm = null;
    go('archive', message);
  } else {
    if (keep && dirty()) (audit().drafts ??= {})[section] = { ...draft };
    else if (audit().drafts) delete audit().drafts[section];
    draft = blank();
    go(origin, message);
  }
}
let returnedForm = null;
function scenario(id, v) {
  returnedForm = null;
  const example = { ...blank(), ...sampleNote('pass_note'), choice: 'yes' };
  if (id === 'archive' && v === 7) overlay = 'language';
  if (id === 'archive' && v === 6) Object.assign(records[1], {target:audit().target, name:audit().name,device:audit().device});
  if (id === 'create' && v === 7) { overlay = 'leave'; error = 'draftError'; }
  if (id === 'dashboard' && v === 7) { complete(audit()); audit().sessions[3][2] = {...blank(),choice:'unsure'}; }
  if (id === 'topics' && v === 5) filter = 'draft';
  if (id === 'search' && v === 3) { query = '0078'; activeOnly = true; }
  if (id === 'archive' && v === 4) formDrafts = [{ target: 'Atlas Mobil', reviewer: '' }, { target: 'Meridyen', reviewer: 'Deniz Erol' }];
  if (id === 'archive' && v === 5) { records.shift(); notice = 'deletedOk'; }
  if (id === 'create') {
    if (v === 3) {
      form.target = form.reviewer = '';
      error = 'empty_target';
    }
    if (v === 4) overlay = 'leave';
    if (v === 5) {
      editInfo = true;
      form = { target: audit().target, reviewer: audit().reviewer };
    }
    if (v === 6) {
      returnedForm = 0;
      formDrafts = [{ ...form }];
      notice = 'restored';
    }
  }
  if (id === 'dashboard') {
    if (v === 4) {
      audit().sessions = {};
      notice = 'createdOk';
    }
    if (v === 5) audit().drafts = { 5: example };
    if (v === 6) { audit().reviewer = 'Deniz Erol'; notice = 'infoSaved'; }
  }
  if (id === 'topics' && v >= 3) {
    audit().drafts = { 5: example };
    if (v === 4) notice = 'kept';
  }
  if (id === 'control') {
    if ([4, 5, 7, 8, 13].includes(v)) draft = example;
    if (v === 4) { draft = {...example, attached:true, choice:'no', level:'high'}; error = 'writeFail'; }
    if (v === 6) {
      draft.choice = 'no';
      draft.level = 'medium';
    }
    if (v === 7) overlay = 'leave';
    if (v === 8) {
      notice = 'restored';
      Object.assign(draft,{choice:'no',level:'high',attached:true});
      audit().drafts = { 5: { ...draft } };
    }
    if (v === 9 || v === 10) {
      section = 2;
      beginRevision(2);
      if (v === 10) {
        draft.choice = 'yes';
        draft.level = '';
      }
    }
    if (v === 11) notice = 'unchanged';
    if (v === 12) {
      audit().sessions[5].push(example);
      notice = 'saved';
    }
    if (v === 13) {
      busy = 'saving';
      timeout = setTimeout(() => {
        busy = '';
        variant = -1;
        commitAnswer();
      }, 1200);
    }
    if (v === 14) draft = { ...example, choice: 'no', level: 'high' };
    if (v === 15) { draft.choice = 'yes'; notice = 'detached'; }
    if (v === 16) { draft.note = 'EV-23'; notice = 'cancelled'; }
    if (v === 17) {
      section = 2;
      beginRevision(2);
      draft.note = 'EV-123';
      overlay = 'cancelChanges';
    }
    if (v === 18) {
      section = 2;
      beginRevision(2);
      draft.note = 'EV-123';
      error = 'writeFail';
    }
    if (v === 19) draft = { ...blank(), choice: 'unsure' };
    if (v === 20) draft = { ...blank(), choice: 'yes', attached: true };
  }
  if (id === 'control' && v === 21) {
    draft = {...example,choice:'no',level:'high',attached:true};
    overlay = 'leave'; error = 'draftError';
  }
  if (id === 'control' && v === 22) draft.choice = 'yes';
  if (id === 'scope' && [3,5].includes(v)) {
    section = 1;
    audit().sessions[1].pop();
    draft = {...example};
    audit().drafts = {1:{...draft}};
    beginRevision(0);
    draft.choice = 'scope_no';
    Object.assign(draft,sampleNote('excluded_note'));
    overlay = 'scopeChange';
    if (v === 5) error = 'operationFail';
  }
  if (id === 'scope' && v === 4) notice = 'resetOk';
  if (id === 'severity' && v === 1) {
    overlay = '';
    draft.choice = 'unsure';
    notice = 'severityCancel';
  }
  if (id === 'result' && v >= 5) {
    section = 2;
    if (v === 5) { answers()[2].fixture = ''; answers()[2].note = 'EV-123'; notice = 'updatedAnswer'; }
    if (v === 6) {
      overlay = 'copy';
      error = 'file_error';
    }
    if (v === 7) notice = 'demo_ok';
  }
  if (id === 'result' && v === 8) answers()[3] = {...blank(),choice:'unsure'};
  if (id === 'report' && v === 5) audit().sessions = {};
  if (id === 'delete' && v === 3) audit().drafts = {5:example,6:{...blank(),note:'EV-42'}};
  if (id === 'reset' && v === 3) {
    section = 5; screen = 'control'; draft = {...example,attached:true};
    audit().drafts = {5:{...draft}};
  }
  if (id === 'report' && v === 4) audit().drafts = { 5: example };
  if (id === 'delete' || id === 'reset') {
    error = notice = '';
    overlay = id;
    if (v === 1) error = 'operationFail';
  }
  if ((id === 'report' && v === 3) || (['delete', 'reset'].includes(id) && v === 2)) {
    overlay = '';
    error = '';
    notice = cancelNotice(id);
  }
}
