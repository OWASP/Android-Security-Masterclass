registerScreen('search', () =>
  top(t('common.search')) +
  body(
    '<div class="stack"><input aria-label="' +
      t('common.search_hint') +
      '" type="search" id="query" placeholder="' +
      t('common.search_hint') +
      '" value="' +
      esc(query) +
      '"><button class="availability" data-do="activeOnly" aria-pressed="' + activeOnly + '">' +
      icon(activeOnly ? 'circle-check' : 'circle-dashed',18) + t('review.activeOnly') + '</button><div id="hits">' +
      topicList(true) +
      '</div></div>',
  ));
