const paletteNames = ['base', 'surface', 'ink', 'muted', 'line', 'primary', 'on-primary', 'soft'];
const number = (n) => String(n + 1).padStart(2, '0');
function colors(p, mode) {
  const roles = Object.fromEntries(paletteNames.map((name, i) => [name, p[mode][i]]));
  const dark = mode === 'dark';
  return {
    ...roles,
    panel: p.panel,
    accent: p.accent,
    edge: dark ? '#95979D' : '#76787F',
    tint: roles.soft,
    pass: dark ? '#8DD6B8' : '#176144',
    fail: dark ? '#FF9792' : p.signal || '#B02331',
    warning: dark ? '#F6C770' : '#855200',
    partial: roles.primary,
    info: roles.muted,
    pending: roles.muted,
  };
}
function paint(p, mode) {
  return Object.entries(colors(p, mode))
    .map(([k, v]) => '--' + k + ':' + v)
    .join(';');
}
const swatchRow = (p, mode) => {
  const c = colors(p, mode);
  return (
    '<div class="chips">' +
    [c.base, c.ink, c.muted, c.soft, p.signal && mode === 'light' ? c.fail : c.primary]
      .map((hex) => '<div><i style="background:' + hex + '"></i><code>' + hex + '</code></div>')
      .join('') +
    '</div>'
  );
};
