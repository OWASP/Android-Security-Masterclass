registerScreen('scale', () => {
  const rows = domains.map((d, i) => {
    const entries = d.ids.map((id, j) => ({
      id,
      status:
        j < [3, 6, 5, 2, 8, 6, 9, 7][i]
          ? ['pass', 'fail', 'pass', 'pass', 'info', 'pass', 'pass', 'pass', 'pass'][j]
          : ['partial', 'warning', 'pending', 'pending'][(j + i) % 4],
    }));
    const resolved = entries.filter((x) => ['pass', 'fail', 'info'].includes(x.status)).length;
    const filtered = entries.filter(
      (x) =>
        scaleMode === 0 ||
        (scaleMode === 1 ? ['warning', 'pending', 'partial'].includes(x.status) : x.status === 'fail'),
    );
    return { d, filtered, resolved, entries };
  });
  const total = rows.reduce((sum, r) => sum + r.resolved, 0);
  const panel =
    '<div class="hero between"><div class="grow"><span class="mono">' +
    t('common.sample_title').toLocaleUpperCase(lang) +
    '</span><h2>' + esc(records[0].name) + '</h2><div class="spec">' +
    domains.length +
    ' MASVS · ' +
    domains.flatMap((d) => d.ids).length +
    ' MASWE</div></div>' +
    progressGauge(total, domains.flatMap((d) => d.ids).length) +
    '</div>';
  const tabs =
    '<div class="scale-tabs">' +
    ['all', 'open_only', 'findings']
      .map(
        (k, i) =>
          '<button data-do="scaleMode:' +
          i +
          '" aria-pressed="' +
          (i === scaleMode) +
          '">' +
          message(k) +
          '</button>',
      )
      .join('') +
    '</div>';
  const list = rows
    .map(({ d, filtered, resolved, entries }, i) => {
      if (!filtered.length) return '';
      const value = scaleMode ? filtered.length : resolved;
      return (
        '<div><button class="section" aria-expanded="' +
        (expanded === i) +
        '" data-do="expand:' +
        i +
        '">' +
        tile(domainIcons[i]) +
        '<span class="grow"><b>' +
        message(d.id) +
        '</b><span class="track" aria-hidden="true">' +
        entries
          .map(
            (x) =>
              '<i class="' +
              ((scaleMode ? filtered.includes(x) : ['pass', 'fail', 'info'].includes(x.status))
                ? 'on'
                : '') +
              '"></i>',
          )
          .join('') +
        '</span></span><span class="domain-total">' +
        value +
        ' / ' +
        d.ids.length +
        '</span>' +
        icon('chevron-right', 18) +
        '</button>' +
        (expanded === i
          ? filtered
              .map(
                (x) =>
                  '<div class="scale-item"><b>' +
                  topic(x.id) +
                  '</b><div class="meta"><span class="mono">' +
                  code(x.id) +
                  '</span>' +
                  pill(x.status) +
                  '</div></div>',
              )
              .join('')
          : '') +
        '</div>'
      );
    })
    .join('');
  return (
    top(t('common.full')) +
    body(
      '<div class="stack">' +
        panel +
        '<p class="sub">' +
        t('common.future_demo') +
        '</p>' +
        tabs +
        '<div class="between sub" role="status"><span>' +
        t('common.domains') +
        '</span><b>' +
        (scaleMode ? t('common.matched') : t('common.resolved')) +
        ' · ' +
        (scaleMode ? rows.reduce((n, r) => n + r.filtered.length, 0) : total) +
        '</b></div><div class="sections full">' +
        list +
        '</div></div>',
    )
  );
});
