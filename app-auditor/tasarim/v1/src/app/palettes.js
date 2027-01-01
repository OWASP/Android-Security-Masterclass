function paletteGallery() {
  const langLabel = (mode) => studioCopy[mode];
  return (
    studioCopy.galleryIntro.replace('</header>',previewLanguage()+'</header>') +
    palettes
      .map((p, i) => {
        const m = p.mode;
        return (
          '<article class="palette"><div class="between"><h2><span class="mono">' +
          number(i) +
          '</span>' +
          p.title +
          '</h2><small>' +
          langLabel(m) +
          '</small></div>' +
          '<a class="mini" style="' +
          paint(p, m) +
          '" href="MASWE-Auditor.html?locale=' + lang + '&amp;palette=' +
          p.id +
          '#dashboard" aria-label="' +
          studioCopy.galleryOpen + ' · ' + p.title +
          '">' +
          studioCopy.galleryTarget +
          studioCopy.galleryTopic +
          icon('circle-exclamation-point', 16) +
          studioCopy.oneFinding + '</span></div>' +
          studioCopy.gallerySummary +
          icon('arrow-right', 18) +
          '</b></div></a>' +
          swatchRow(p, m) +
          '<p>' +
          p.note +
          '</p></article>'
        );
      })
      .join('') +
    '</div></main>'
  );
}
function showGallery(value) {
  setLocale(value);
  document.title=studioCopy.gallery;
  document.querySelector('#studio').innerHTML=paletteGallery();
  document.querySelector('#previewLocale').onchange=e=>{
    showGallery(e.target.value);
    document.querySelector('#previewLocale').focus({preventScroll:true});
  };
}
const requested = new URLSearchParams(location.search).get('locale');
showGallery(localeConfig.supported.includes(requested)?requested:localeConfig.default);
