registerScreen('delete', () =>
  sheet(
    message('delete_audit'),
    '<b>' + esc(audit().target) + '</b><span class="sub">' + esc(audit().reviewer) + ' · ' + date(audit()) + '</span>' +
      impact(Object.values(audit().sessions).flat(),Object.keys(audit().drafts || {}).length) + '<p>' + t('common.delete_prompt') + '</p>',
    actionButton('removeRecord', message('delete_audit'), 'trash', 'btn danger'),
    'trash',
    true,
  ));
