registerScreen('topics', () => {
  const d = domains[domain];
  return (
    top(message(d.id)) +
    body(
      '<div class="between list-head"><span class="mono">' + domainCode(d) +

        ' · ' +
        d.ids.length +
        ' ' +
        t('common.topics') +
        '</span>' +
        (domain === 0 ? actionButton('filters', message(filter), 'list-filter', 'filter') : '') +
        '</div>' +
        topicList(),
    )
  );
});
