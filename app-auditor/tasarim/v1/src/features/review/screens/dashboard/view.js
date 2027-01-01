registerScreen('dashboard', () => {
  const a = audit(),
    { resolved, counts, statuses } = summary(a);
  const saved = Object.keys(a.drafts || {})[0];
  const partial = statuses.indexOf('partial') + 1;
  const pending = statuses.indexOf('pending') + 1;
  const missing = sizes.findIndex((_,i) => needsEvidence(a.sessions[i+1])) + 1;
  const next = saved || partial || pending || missing;
  const resume = next
    ? actionButton(
        'section:' + next,
        message(saved ? 'resumeDraft' : partial ? 'continueWork' : pending ? 'startTopic' : 'resumeWarning') + ' · ' + code(next),
        'arrow-right',
        'btn resume',
      )
    : '';
  const hero =
    '<div class="hero"><div class="between"><div class="grow"><div class="row mono">' +
    icon('layers', 15) +
    ' ' +
    t('review.available').toLocaleUpperCase(lang) +
    '</div><h2>' +
    esc(a.name || a.target) +
    '</h2>' +
    (a.device ? '<div class="spec">' + esc(a.device) + '</div>' : '') +
    '<div class="spec row">' +
    icon('user-round', 14) +
    esc(a.reviewer) +
    '</div></div>' +
    progressGauge(resolved, sizes.length) +
    '</div><div class="metricLabel">' + t('common.checksTitle') + '</div><div class="metrics" role="group" aria-label="' +
    t('common.summary') +
    '">' +
    Object.entries(counts)
      .map(
        ([k, count]) =>
          '<div class="' +
          k +
          '"><strong>' +
          icon(symbols[k], 16) +
          count +
          '</strong><span>' +
          message(k) +
          '</span></div>',
      )
      .join('') +
    '</div></div>';
  const list = domains
    .map(
      (d, i) =>
        (i === 1 ? '</div><div class="plannedHeading"><h3>' + t('review.plannedGroup') + '</h3><p class="sub">' + t('common.catalogHelp') + '</p></div><div class="sections catalog">' : '') +
        '<button class="section" data-do="domain:' +
        i +
        '">' +
        tile(domainIcons[i]) +
        '<span class="grow"><b>' +
        message(d.id) +
        '</b><span class="meta"><span class="mono">' + domainCode(d) +

        '</span>' + (i ? '' : '<span class="partial">' + t('common.activeGroup') + '</span>') + '</span></span><span class="domain-total">' +
        d.ids.length +
        ' ' +
        t('common.topics') +
        '</span>' +
        icon('chevron-right', 18) +
        '</button>',
    )
    .join('');
  return (
    top(t('common.overview'), languageButton() + ib('about', t('common.more'), platform === 'ios' ? 'ellipsis' : 'ellipsis-vertical')) +
    body(
      '<div class="overviewBlock">' + hero +
        resume + '</div>' +
        '<div class="between list-head"><div><h2>' +
        t('common.domains') +
        '</h2><div class="sub">' +
        domains.length +
        ' MASVS · ' +
        domains.flatMap((d) => d.ids).length +
        ' MASWE</div></div>' +
        actionButton('search', t('common.search'), 'search', 'filter') +
        '</div><div class="sections">' +
        list +
        '</div>',
      actionButton('report', message('export'), 'download', next ? 'outline' : 'btn'),
    )
  );
});
