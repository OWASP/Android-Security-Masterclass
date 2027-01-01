function kit() {
  const brand = kitTab === 'brand';
  const tones = ['pass', 'fail', 'warning', 'info', 'partial', 'pending'];
  const sample = (mode) =>
    '<section class="specimen stack" data-theme="' +
    mode +
    '" style="' +
    paint(palette, mode) +
    '"><div class="between"><h2>' +
    studioCopy[mode+'Theme'] +
    '</h2>' +
    icon(mode === 'light' ? 'sun' : 'moon') +
    '</div><div class="statuses">' +
    tones.map((s) => pill(s)).join('') +
    '</div>' +
    '<div class="sections"><button class="section" data-ui="jump:passExample">' +
    '<span class="grow"><b>' +
    topic(1) +
    '</b><span class="meta"><span class="mono">' +
    code(1) +
    '</span>' +
    pill('pass') +
    '</span></span>' +
    icon('chevron-right') +
    '</button></div>' +
    advisory(t('common.masked'), message('safe_note'), 'book-open') +
    alertBox('save_error') +
    '<div class="stack"><button class="outline" data-ui="jump:control">' +
    icon('paperclip') +
    t('common.example') +
    '</button><button class="btn" data-ui="jump:report">' +
    icon('download') +
    message('export') +
    '</button></div></section>';
  return (
    studioCopy.kitTitle +
    (brand ? '01' : '02') +
    '</div><h1>' +
    (brand ? labels().brand : labels().components) +
    '</h1>' +
    (brand
      ? '<div class="signature" style="background:#073a40">' +
        '<div class="wordmark">' +
        mark +
        studioCopy.wordmark +
        studioCopy.logoIntro +
        encodeURIComponent(mark) +
        '" download="MASWE-Auditor.svg">' +
        icon('download') +
        studioCopy.svg + '</a></article>' +
        studioCopy.identityNotes +
        studioCopy.paletteIntro +
        palettes
          .map(
            (p, i) =>
              '<div><h3>' +
              number(i) +
              ' · ' +
              p.title +
              '</h3>' +
              swatchRow(p, p.mode) +
              paletteDetails(p) +
              '</div>',
          )
          .join('') +
        '</div></article>' +
        studioCopy.typography +
        [4, 8, 12, 16, 24, 32, 48]
          .map((n) => '<div class="scale"><i style="width:' + n * 4 + 'px"></i>' + n + '</div>')
          .join('') +
        '</article></div>'
      : studioCopy.componentHelp +
        sample('light') +
        sample('dark') +
        studioCopy.platformNotes) +
    '</div></main>'
  );
}
function paletteDetails(p) {
  const a = colors(p, 'light'),
    b = colors(p, 'dark');
  const sample = (hex) => '<span><i style="background:' + hex + '"></i>' + hex + '</span>';
  return (
    studioCopy.colorRoles +
    Object.keys(a)
      .map((k) => '<code>' + k + '</code>' + sample(a[k]) + sample(b[k]))
      .join('') +
    '</div></details>'
  );
}
