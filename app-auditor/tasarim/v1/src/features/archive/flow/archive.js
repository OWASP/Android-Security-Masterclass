function samples() {
  const data = [
    ['Atlas Mobil', '4.8.2 · Pixel 9 Pro', 'Ece Kaya', '2026-12-18'],
    ['Meridyen', '2.1.0 · Galaxy S24', 'Deniz Erol', '2026-12-14'],
    ['Atlas Mobil', '4.7.0 · Pixel 8', 'Ece Kaya', '2026-12-08'],
  ].map(([name, device, reviewer, created], i) => ({
    id: 'df9067a5-252f-4128-8611-182199eb2ba' + i,
    target: name + ' · ' + device,
    name,
    device,
    reviewer,
    created,
    sessions: {},
  }));
  const group = (...choices) =>
    ['scope_yes', ...choices].map((choice, i) => ({
      ...blank(),
      choice,
      fixture: choice === 'yes' ? 'pass_note' : choice === 'no' ? 'finding_note' : '',
      level: choice === 'no' ? 'high' : '',
      attached: choice === 'no',
    }));
  data[0].sessions = {
    1: group('yes', 'yes', 'yes', 'yes'),
    2: group('yes', 'no', 'yes'),
    3: group('yes', 'yes', 'yes', 'unsure'),
    4: [{ choice: 'scope_no', fixture: 'excluded_note' }],
    5: group(),
  };
  data[1].sessions = { 1: group('yes') };
  complete(data[2]);
  return data;
}
function complete(record) {
  sizes.forEach(
    (count, i) =>
      (record.sessions[i + 1] = [
        { ...blank(), choice: 'scope_yes' },
        ...Array.from({ length: count }, () => ({ choice: 'yes', fixture: 'pass_note' })),
      ]),
  );
}
const date = (a) =>
  new Date(a.created + 'T12:00:00').toLocaleDateString(lang === 'tr' ? 'tr-TR' : 'en-GB', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  });
function archiveAction(action, value) {
  if (action === 'reload') run('loading', () => go('archive'));
  if (['create','open'].includes(action)) archiveY = $('.content').scrollTop;
  if (action === 'create') {
    returnedForm = null;
    form = { target: '', reviewer: '' };
    go('create');
  }
  if (action === 'open') {
    active = +value;
    dashboardY = 0;
    filter = 'all';
    go('dashboard');
  }
  if (action === 'start') {
    const invalid = ['target', 'reviewer'].filter((k) => !form[k].trim());
    if (invalid.length) {
      error = 'empty_' + invalid[0];
      render();
      $('#' + invalid[0]).focus();
      return;
    }
    if (editInfo && form.target.trim() === audit().target && form.reviewer.trim() === audit().reviewer) {
      editInfo = false;
      return go('dashboard','noChange');
    }
    run('saving', () => {
      if (editInfo) {
        const record = audit();
        if (record.target !== form.target.trim()) {
          delete record.device;
          delete record.name;
        }
        record.target = form.target.trim();
        record.reviewer = form.reviewer.trim();
        editInfo = false;
        go('dashboard', 'infoSaved');
        return;
      }
      if (returnedForm !== null) formDrafts.splice(returnedForm, 1);
      returnedForm = null;
      records.unshift({
        id: crypto.randomUUID(),
        target: form.target.trim(),
        reviewer: form.reviewer.trim(),
        created: new Date().toLocaleDateString('sv-SE'),
        sessions: {},
      });
      active = 0;
      dashboardY = 0;
    filter = 'all';
      go('dashboard', 'createdOk');
    });
  }
  if (action === 'removeRecord')
    run('saving', () => {
      records.splice(active, 1);
      go('archive', 'deletedOk');
    });
}
