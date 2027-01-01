function exportSheet(report) {
  return sheet(
    message(report ? 'export' : 'save_file'),
    '<div class="box row">' +
      icon(report ? 'file-text' : 'paperclip') +
      '<div><b>' +
      (report ? t('report.report_file') : t('common.attached')) +
      '</b><div class="sub">' +
      (report ? 'MASVS-STORAGE · .md' : code(section) + ' · ' + (copyIndex ? t('common.controlCode',{index:copyIndex}) : t('common.scope')) + ' · 84 KiB') +
      '</div></div></div>' +
      (report ? '<div class="reportSummary"><b>' + esc(audit().target) + '</b><p>' + esc(audit().reviewer) + '</p><p>' +
        t('report.reportScope',{done:summary(audit()).resolved,total:sizes.length}) + '</p>' +
        (!Object.keys(audit().sessions).length ? '<p>' + t('report.emptyReport') + '</p>' : '') + '</div>' : '') +
      advisory(
        message(report ? 'export_short' : 'save'),
        message(report ? 'export_note' : 'file_warning'),
        'triangle-exclamation-point',
      ) +
      (report && Object.keys(audit().drafts || {}).length
        ? advisory(t('common.draftPending'), t('common.draftExcluded'))
        : '') +
      '<small>' +
      t('common.demo_help') +
      '</small>',
    actionButton('simulate', message(error ? 'retryWrite' : 'demo_save'), 'download'),
    'file-output',
  );
}
function simulateExport() {
  run('saving', () => {
    overlay = '';
    notice = 'demo_ok';
    render('page');
  });
}
