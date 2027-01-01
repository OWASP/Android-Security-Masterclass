registerScreen('planned', () =>
  top(t('common.planned')) +
  body(
    '<div class="stack"><span class="mono">' +
      code(section) +
      '</span><h2>' +
      topic() +
      '</h2>' +
      advisory(message(domains.find((d) => d.ids.includes(section)).id), t('common.future'), 'calendar-days') +
      actionButton('back', returnLabel(), 'arrow-left', 'outline') +
      '</div>',
  ));
