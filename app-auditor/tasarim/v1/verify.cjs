const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const registry = require('./src/app/screen-registry.json').screens;
const url = pathToFileURL(path.resolve(__dirname, '../MASWE-Auditor.html')).href;
(async () => {
  const browser = await chromium.launch(process.env.CHROME_BIN ? {executablePath:process.env.CHROME_BIN} : {channel:'chrome'});
  try {
    const page = await browser.newPage({
      viewport: { width: 1440, height: 960 },
      reducedMotion: 'reduce',
    });
    page.setDefaultTimeout(3500);
    const errors = [];
    page.on('pageerror', (err) => {
      errors.push(err.message);
      console.error(err.message);
    });
    const gallery = pathToFileURL(path.resolve(__dirname, '../Paletler.html')).href;
    const palettes = require('./src/core/palettes.json');
    for (const [index, p] of palettes.entries()) {
      await page.goto(gallery);
      await page.locator('.mini').nth(index).click();
      await page.waitForSelector('.display');
      assert.equal(await page.inputValue('#palette'), p.id);
      assert.equal(await page.locator('.display').getAttribute('data-theme'), p.mode);
    }
    await page.goto(url);
    await page.evaluate(() => document.fonts.ready);
    const click = (action) =>
      page
        .locator('[data-do="' + action + '"]')
        .first()
        .click();
    const ui = (action) => page.locator('[data-ui="' + action + '"]').click();
    const see = (selector) => page.locator(selector).first().waitFor({ state: 'visible' });
    const view = () => page.locator('.display').innerText();
    const jump = (id) => ui('jump:' + id);
    const variant = (n) => page.selectOption('#variant', String(n));
    const idle = () => page.waitForSelector('.busy', { state: 'detached' });
    const commit = async () => {
      await click('commit');
      await idle();
    };
    const locked = () => page.locator('[data-do=commit]').isDisabled();
    await see('.hero');
    await click('domain:0');
    await click('section:5');
    await see('#note');
    await page.fill('#note', 'EV-55');
    await click('answer:yes');
    await click('back');
    await click('cancel');
    assert.equal(await page.inputValue('#note'), 'EV-55');
    await click('back');
    await click('keep');
    await click('back');
    await click('back');
    await click('open:1');
    await click('domain:0');
    await click('section:5');
    assert.equal(await page.inputValue('#note'), '');
    await click('back');
    await click('back');
    await click('back');
    await click('open:0');
    await click('section:5');
    assert.equal(await page.inputValue('#note'), 'EV-55');
    await page.check('#fault');
    await commit();
    await see('.alert');
    assert.equal(await page.inputValue('#note'), 'EV-55');
    await commit();
    assert.equal(await page.inputValue('#note'), '');
    await jump('result');
    await click('edit:2');
    assert(await locked());
    await page.fill('#note', 'EV-new');
    await click('cancelEdit');
    await click('abandonEdit');
    assert.doesNotMatch(await view(), /EV-new/);
    await click('edit:2');
    await page.fill('#note', 'EV-edited');
    await commit();
    assert.match(await view(), /EV-edited/);
    assert.equal(await page.locator('.answer [data-do^="edit:"]').count(), 4);
    await click('edit:0');
    await page.fill('#note', 'No scope');
    await click('answer:scope_no');
    await click('commit');
    await click('cancel');
    await click('cancelEdit');
    await click('abandonEdit');
    assert.equal(await page.locator('.answer [data-do^="edit:"]').count(), 4);
    await jump('scale');
    assert.match(await view(), /46 \/ 78/);
    for (const [mode, count] of [
      [0, 78],
      [1, 32],
      [2, 8],
    ]) {
      await click('scaleMode:' + mode);
      let shown = 0;
      for (let i = 0; i < 8; i++) {
        await click('expand:' + i);
        shown += await page.locator('.scale-item').count();
      }
      assert.equal(shown, count);
    }
    await click('back');
    await click('search');
    assert.equal(await page.locator('#hits button').count(), 78);
    await page.fill('#query', '0078');
    await click('section:78');
    assert.match(await view(), /Planlandı/);
    await click('back');
    assert.equal(await page.inputValue('#query'), '0078');
    await click('back');
    for (let i = 0; i < 8; i++) {
      await click('domain:' + i);
      assert.equal(await page.locator('.section').count(), [6, 11, 8, 3, 12, 10, 15, 13][i]);
      await click('back');
    }
    await click('domain:0');
    await click('filters');
    await click('filter:fail');
    assert.equal(await page.locator('.section').count(), 1);
    await click('section:2');
    await see('.answer');
    await click('copy');
    await click('simulate');
    await idle();
    await see('.notice');
    await jump('archive');
    await click('create');
    await page.fill('#target', 'Form-X');
    await click('back');
    await click('keep');
    await click('create');
    await page.fill('#target', 'Form-Y');
    await click('back');
    await click('keep');
    await click('returnForm:1');
    assert.equal(await page.inputValue('#target'), 'Form-X');
    await click('back');
    await click('discard');
    await click('returnForm:0');
    assert.equal(await page.inputValue('#target'), 'Form-Y');
    await click('back');
    await click('discard');
    assert.equal(await page.locator('[data-do^=returnForm]').count(), 0);
    await jump('archive');
    await variant(3);
    await click('reload');
    await idle();
    await click('create');
    await click('start');
    await see('input[aria-invalid=true]');
    await page.fill('#target', 'Demo <X>');
    await page.fill('#reviewer', 'Deniz');
    await click('start');
    await idle();
    assert.match(await view(), /Demo <X>/);
    await click('domain:0');
    await click('section:1');
    await click('answer:scope_no');
    assert(await locked());
    await click('answer:scope_yes');
    await commit();
    await click('answer:yes');
    assert(await locked());
    await click('file');
    await click('bad');
    await see('.alert');
    await click('file');
    await click('good');
    await idle();
    await click('answer:yes');
    await commit();
    await page.fill('#note', 'Örnek');
    await click('answer:no');
    await click('cancel');
    assert.equal(await page.inputValue('#note'), 'Örnek');
    await click('answer:no');
    await click('level:high');
    await commit();
    await click('answer:unsure');
    await commit();
    await click('answer:unsure');
    await commit();
    await see('.answer');
    assert.match(await view(), /Yüksek/);
    await click('previous');
    await idle();
    await see('#note');
    await click('cancelEdit');
    await click('reset');
    await click('clearSection');
    await idle();
    await click('answer:scope_unknown');
    await commit();
    await see('.answer');
    await click('back');
    await click('back');
    await click('report');
    await click('simulate');
    await idle();
    await see('.notice');
    await click('about');
    await click('delete');
    await page.check('#fault');
    await click('removeRecord');
    await idle();
    await see('.sheet .alert');
    await click('cancel');
    assert.match(await view(), /Demo <X>/);
    await click('about');
    await click('delete');
    await click('removeRecord');
    await idle();
    assert.doesNotMatch(await view(), /Demo <X>/);
    await ui('tab:flows');
    assert.equal(
      await page.locator('.journey button').count(),
      registry.flatMap((r) => r.states).length,
    );
    await ui('sample:control/18');
    await click('commit');
    await idle();
    assert.match(await view(), /EV-123/);
    await ui('tab:design-system');
    for (const tab of ['brand', 'components']) {
      await ui('kit:' + tab);
      await see('.kit');
    }
    await ui('tab:prototype');
    console.log('Akış kontrolleri geçti.');
    const ratio = await page.evaluate(() => {
      function luminance(rgb) {
        const [r, g, b] = rgb
          .match(/\d+/g)
          .slice(0, 3)
          .map(Number)
          .map((c) => c / 255)
          .map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
      }
      const probe = document.createElement('span');

      function value(token) {
        probe.style.color = 'var(--' + token + ')';
        return luminance(getComputedStyle(probe).color);
      }
      const ratios = [];
      for (const id of [...document.querySelector('#palette').options].map((o) => o.value))
        for (const mode of ['light', 'dark']) {
          const select = document.querySelector('#palette');
          select.value = id;
          select.dispatchEvent(new Event('change', { bubbles: true }));
          if(document.querySelector('.display').dataset.theme!==mode)document.querySelector('[data-studio=theme]').click();
          document.querySelector('.display').append(probe);
          for (const [ink, paper] of [
            ['primary', 'soft'],
            ['on-primary', 'primary'],
            ...[
              'pass',
              'warning',
              'fail',
              'pending',
              'partial',
              'info',
              'ink',
              'muted',
              'primary',
            ].flatMap((x) => [
              [x, 'base'],
              [x, 'surface'],
            ]),
          ]) {
            const a = value(ink),
              b = value(paper);
            ratios.push((Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05));
          }
        }
      probe.remove();
      return Math.min(...ratios);
    });
    console.log('En düşük metin kontrastı (280 çift)', ratio.toFixed(2));
    assert(ratio >= 4.5);
    const overflow = [];
    let total = 0;
    for (const [w, h, os, mode, locale, scale] of [
      [1440, 960, 'android', 'light', 'tr', 0],
      [1280, 800, 'ios', 'dark', 'en', 0],
      [375, 812, 'ios', 'light', 'tr', 0],
      [320, 680, 'android', 'dark', 'tr', 1],
      [667, 375, 'android', 'light', 'en', 0],
      [768, 1024, 'ios', 'dark', 'en', 1],
    ]) {
      await page.setViewportSize({ width: w, height: h });
      const problems = await page.evaluate(
        async ({ registry, os, mode, locale, scale }) => {
          const fire = (cmd) => document.querySelector('[data-ui="' + cmd + '"]').click();
          fire('platform:'+os); if(document.querySelector('.display').dataset.theme!==mode)fire('theme:'+mode);fire('size:'+scale);
          const localeSelect=document.querySelector('#previewLocale');
          localeSelect.value=locale;
          localeSelect.dispatchEvent(new Event('change',{bubbles:true}));
          await document.fonts.ready;
          const problems = [];
          for (const item of registry)
            for (const [index, name] of item.states.entries()) {
              fire('jump:' + item.id);
              const select = document.querySelector('#variant');
              select.value = String(index);
              select.dispatchEvent(new Event('change', { bubbles: true }));
              for (const el of document.querySelectorAll(
                '.display,.page,.sheet,.content,.bar,.hero,.section,.btn,.choice,.outline,.metrics,.field,.between,.meta,.stack,.box,.answer,.domain-total',
              )) {
                if (el.scrollWidth > el.clientWidth + 2)
                  problems.push([item.id, name, el.className, el.clientWidth, el.scrollWidth]);
              }
              if (!document.querySelector('.content')) throw Error(item.id);
            }
          fire('tab:design-system');
          for (const id of ['brand', 'components']) {
            fire('kit:' + id);
            const el = document.querySelector('.kit');
            if (el.scrollWidth > el.clientWidth + 2) problems.push([id, el.clientWidth, el.scrollWidth]);
          }
          fire('tab:prototype');
          return problems;
        },
        { registry, os, mode, locale, scale },
      );
      total += registry.flatMap((r) => r.states).length;
      if (problems.length) {
        overflow.push(...problems);
        console.error(w, problems.length, problems.slice(0, 10));
      }
    }
    console.log(
      total + ' görünüm, ' + overflow.length + ' yatay taşma, ' + errors.length + ' betik hatası',
    );
    assert.equal(errors.length + overflow.length, 0);
  } finally {
    await browser.close();
  }
})().catch((err) => {
  console.error(err);
  process.exitCode = 1;
});
