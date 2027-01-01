registerScreen('result', () => {
  const status = verdict(answers(), section);
  const list = answers()
    .map(
      (a, n) =>
        '<div class="box answer"><div class="between"><span class="mono">' +
        (n ? t('review.answerCode',{index:n}) : t('common.scope')) +
        '</span>' +
        pill(categories[a.choice] || 'pass', message(a.choice)) +
        '</div><b>' +
        promptAt(n) +
        '</b>' +
        (a.level
          ? '<strong class="red">' +
            message('severity') +
            ' · ' +
            message('severity_' + a.level) +
            '</strong>' +
            advisory(message('action'), message(key() + '_c' + n + '_action'), 'square-pen')
          : '') +
        (['no', 'unsure'].includes(a.choice) ? '<p class="sub">' + guideAt(n) + '</p>' : '') +
        (a.fixture || a.note ? '<p class="note">' + noteOf(a) + '</p>' : '') +
        (a.attached ? fileBlock(false,n) : '') +
        actionButton('edit:' + n, n ? t('common.editWhich',{index:n}) : t('common.scopeEdit'), 'square-pen', 'text-btn') +
        '</div>',
    )
    .join('');
  return (
    top(t('common.result'), ib('reset', t('common.restart'), 'rotate-ccw')) +
    body(
      '<div class="stack">' +
        reference() +
        '<h2>' +
        topic() +
        '</h2><div class="box answer">' +
        pill(status) +
        '<p>' +
        (answers()[0].choice === 'scope_unknown' ? guideAt(0) : message(status + '_detail')) +
        '</p>' + (needsEvidence(answers()) ? actionButton('recheck:' + answers().findIndex(a => ['scope_unknown','unsure'].includes(a.choice)),t('common.resumeWarning'),'arrow-right','outline') : '') +
        '</div><h3>' +
        t('common.answer_list') +
        '</h3>' +
        list +
        actionButton('previous', message('previous'), 'square-pen', 'text-btn') +
        '</div>',
      actionButton('back', returnLabel(), 'list-checks'),
    )
  );
});
