registerScreen('reset', () =>
  sheet(
    t('common.restart'),
    '<span class="mono">' + code(section) + '</span><b>' + topic() + '</b>' + impact(answers(), Number(!!audit().drafts?.[section] || dirty())) + '<p>' + t('common.reset_prompt') + '</p>',
    actionButton('clearSection', t('common.confirmReset'), 'rotate-ccw', 'btn danger'),
    'rotate-ccw',
    true,
  ));
