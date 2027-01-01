function icon(n, size = 20) {
  return (
    '<svg aria-hidden="true" width="' +
    size +
    '" height="' +
    size +
    '" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round">' +
    icons[n]
      .map(
        ([tag, attrs]) =>
          '<' +
          tag +
          ' ' +
          Object.entries(attrs)
            .map(([k, v]) => k + '="' + v + '"')
            .join(' ') +
          '/>',
      )
      .join('') +
    '</svg>'
  );
}
const actionButton = (action, label, glyph = '', cls = 'btn',index) =>
  '<button data-do="' +
  action + (index == null ? '' : '" data-index="' + index) +
  '" class="' +
  cls +
  '">' +
  (glyph ? icon(glyph, 19) : '') +
  label +
  '</button>';
const ib = (action, label, glyph) =>
  '<button data-do="' +
  action +
  '" class="ib" aria-label="' +
  label +
  '" title="' +
  label +
  '">' +
  icon(glyph, 22) +
  '</button>';
const pill = (k, label = message(k)) =>
  '<span class="pill ' + k + '">' + icon(symbols[k], 15) + label + '</span>';
const tile = (glyph) => '<span class="tile">' + icon(glyph, 21) + '</span>';
const alertBox = (msg) =>
  '<div role="alert" class="alert">' +
  icon('circle-exclamation-point') +
  '<span>' +
  message(msg) +
  '</span></div>';
const advisory = (label, body, glyph = 'info') =>
  '<div class="advice">' + icon(glyph) + '<div><b>' + label + '</b><p>' + body + '</p></div></div>';
function top(title, actions = '', home = false) {
  return (
    '<header class="bar">' +
    (home ? mark : ib('back', message('back'), platform === 'ios' ? 'chevron-left' : 'arrow-left')) +
    '<h1>' +
    title +
    '</h1><div class="row">' +
    actions +
    '</div></header>'
  );
}
const body = (content, footer = '') =>
  '<div class="content" tabindex="-1">' +
  content +
  '</div>' +
  (footer ? '<footer>' + footer + '</footer>' : '');
function sheet(title, content, cta = '', glyph = '', danger = false) {
  return (
    '<section class="scrim"><div role="dialog" aria-modal="true" aria-labelledby="sheet-title" class="sheet stack" tabindex="-1"><div class="row">' +
    (glyph ? '<span class="tile ' + (danger ? 'fail' : '') + '">' + icon(glyph, 23) + '</span>' : '') +
    '<h2 id="sheet-title" class="grow">' +
    title +
    '</h2>' +
    ib('cancel', message('close'), 'x') +
    '</div>' +
    content +
    (error ? alertBox(error) : '') +
    cta +
    actionButton(
      'cancel',
      message(overlay === 'cancelChanges' ? 'keepEditing' : overlay === 'leave' ? 'stay' : 'cancel'),
      '',
      'text-btn',
    ) +
    '</div></section>'
  );
}
function impact(items,drafts) {
  return '<div class="impact">' + t('common.impact',{answers:items.length, files:items.filter(a=>a.attached).length, drafts}) + '</div>';
}
function progressGauge(done, total) {
  const segments =
    total <= 12
      ? Array.from(
          { length: total },
          (_, i) =>
            '<circle cx="50" cy="50" r="44" fill="none" stroke="' +
            (i < done ? 'var(--accent)' : '#ffffff38') +
            '" stroke-width="6" stroke-linecap="round" stroke-dasharray="' +
            (276.46 / total - 9) +
            ' 300" transform="rotate(' +
            ((i * 360) / total - 84) +
            ' 50 50)"/>',
        ).join('')
      : '<g fill="none" stroke-width="6"><circle cx="50" cy="50" r="44" stroke="#ffffff38"/><circle cx="50" cy="50" r="44" stroke="var(--accent)" stroke-dasharray="' +
        (276.46 * done) / total +
        ' 300" transform="rotate(-90 50 50)" stroke-linecap="round"/></g>';
  return (
    '<div class="gauge" role="img" aria-label="' + t('common.progressLabel',{total,done}) + '"><svg aria-hidden="true" viewBox="0 0 100 100">' +
    segments +
    '</svg><div><strong>' +
    done +
    '</strong> / ' +
    total +
    '</div><span>' +
    t('common.resolved') +
    '</span></div>'
  );
}

function languageButton(){
  return localeConfig.supported.length<2 ? '' :
    '<button class="languageButton" data-do="language" aria-label="'+t('common.appLanguage')+' · '+esc(localeConfig.names[lang])+'">'+
    icon('globe',17)+'<span>'+esc(lang.toUpperCase())+'</span></button>';
}
