registerScreen('archive', () => {
  const header = top(t('archive.archiveBrand'), error || busy ? '' : languageButton(), true);
  if (error === 'storage_error')
    return (
      header +
      body(
        '<div class="centered">' + alertBox(error) + actionButton('reload', message('retry'), 'refresh-cw') + '</div>',
      )
    );
  if (busy === 'loading') return header + body('');
  const list = records
    .map(
      (a, i) =>
        '<button class="record box" data-do="open:' +
        i +
        '"><span class="between"><b>' +
        esc(a.name || a.target) +
        '</b>' +
        icon('chevron-right') +
        '</span>' +
        (a.device ? '<span class="sub">' + esc(a.device) + '</span>' : '') +
        '<span class="between sub"><span>' +
        (Object.keys(a.drafts || {}).length ? t('common.draft') + ' · ' : '') +
        esc(a.reviewer) +
        ' · ' +
        date(a) +
        '</span><strong>' +
        summary(a).resolved +
        ' / ' + sizes.length + '</strong></span></button>',
    )
    .join('');
  return (
    header +
    body(
      '<div class="stack">' +
        (formDrafts.length ? '<h2>' + t('archive.draftLabel') + '</h2>' : '') +
        formDrafts
          .map((formDraft, index) =>
            actionButton(
              'returnForm:' + index,
              t('common.resumeDraft') + ' · ' + esc([formDraft.target, formDraft.reviewer].filter(Boolean).join(' · ')),
              'square-pen',
              'outline',
            ),
          )
          .join('') +
        (list
          ? '<h2 class="prompt">' + t('archive.records') + '</h2>' + list
          : '<div class="centered">' +
            tile('folder-lock') +
            '<h2>' +
            t('archive.intro') +
            '</h2><p>' +
            t('common.new_help') +
            '</p></div>') +
        advisory(t('common.local'), t('common.archive_note'), 'lock-keyhole') +
        '<small>' +
        t('common.demo') +
        '</small></div>',
      actionButton('create', message('new_audit'), 'plus'),
    )
  );
});
