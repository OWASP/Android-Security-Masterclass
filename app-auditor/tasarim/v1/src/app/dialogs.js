function dialog() {
  if (!overlay) return '';
  if (overlay === 'language') {
    const choices = localeOptions().map(([id,name]) =>
      '<button class="choice'+(id===lang?' selected':'')+'" aria-pressed="'+(id===lang)+'" data-do="locale:'+id+'">'+
        '<span class="grow" lang="'+id+'">'+esc(name)+'</span>'+(id===lang?icon('check'):'')+'</button>').join('');
    return sheet(t('common.appLanguage'),'<p>'+t('common.languageHint')+'</p><div class="choices">'+choices+'</div>','','languages');
  }
  if (overlay === 'cancelChanges')
    return sheet(
      t('common.abortTitle'),
      '<p>' + t('common.abortHint') + '</p>',
      actionButton('abandonEdit', t('common.drop'), 'trash', 'btn danger'),
      'square-pen',
    );
  if (overlay === 'scopeChange')
    return sheet(
      t('common.scopeChange'),
      '<p>' + t('common.scopeImpact') + '</p>' + impact(answers().slice(1), Number(!!(pausedDraft?.choice || pausedDraft?.note || pausedDraft?.attached))),
      actionButton('replaceScope', t('common.confirmChange'), '', 'btn danger'),
      'triangle-exclamation-point',
      true,
    );
  if (views[overlay]) return views[overlay]();
  if (overlay === 'leave')
    return sheet(
      t('common.exitTitle'),
      '<p>' + t('common.exitHint') + '</p>' + ((screen === 'create' ? form.target.trim() || form.reviewer.trim() : dirty()) ? actionButton('keep', error ? t('common.draftRetry') : t('common.keep'), 'file-check') : ''),
      actionButton('discard', t('common.drop'), '', 'text-btn red'),
      'file-text',
      false,
    );
  if (overlay === 'about')
    return sheet(
      t('common.about'),
      '<div class="stack">' +
        [
          ['target', audit().target],
          ['reviewer', audit().reviewer],
          ['created', date(audit())],
          ['ID', audit().id],
        ]
          .map(
            ([k, v]) =>
              '<div><div class="sub">' + (k === 'ID' ? k : message(k)) + '</div>' + esc(v) + '</div>',
          )
          .join('') +
        '</div>',
      actionButton('editInfo', t('common.editInfo'), 'square-pen', 'outline') +
        actionButton('delete', message('delete_audit'), 'trash', 'text-btn red'),
      'info',
    );
  if (overlay === 'filters')
    return sheet(
      t('common.filter'),
      '<div class="choices">' +
        ['all','draft', ...Object.keys(symbols)]
          .map((s) =>
            actionButton(
              'filter:' + s,
              message(s) + (filter === s ? icon('check') : ''),
              s === 'draft' ? 'square-pen' : symbols[s],
              'choice ' + (filter === s ? 'selected' : ''),
            ),
          )
          .join('') +
        '</div>',
    );
  if (overlay === 'file')
    return sheet(
      t('common.simulate'),
      '<p>' +
        t('common.demo') +
        '</p><div class="choices">' +
        actionButton('good', t('common.sample_ok') + ' · 84 KiB', 'file-check', 'choice') +
        actionButton('bad', t('common.sample_bad') + ' · 2 MiB', 'file-exclamation-point', 'choice') +
        '</div>',
    );
  if (overlay === 'copy') return exportSheet(false);
}
