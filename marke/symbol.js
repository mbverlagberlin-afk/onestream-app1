// Baut das helle App-Symbol (App, Play Store, Webseite) aus plugin/src/assets/zeichen.svg: node marke/symbol.js
const { chromium } = require('playwright'), fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..'), svg = fs.readFileSync(R + '/plugin/src/assets/zeichen.svg', 'utf8').replace(/viewBox="[^"]*"/, 'viewBox="183 108 857 634"');
const GRUND = 'radial-gradient(75% 75% at 0 0,#ffd0e0,transparent),radial-gradient(75% 75% at 100% 0,#d3e1ff,transparent),radial-gradient(80% 70% at 60% 100%,#ddceff,transparent),#fff';
(async () => {
  const b = await chromium.launch(), p = await b.newPage();
  const mach = async (px, anteil, rund, datei) => {
    await p.setViewportSize({ width: px, height: px });
    await p.setContent(`<style>body{margin:0;background:none}div{width:${px}px;height:${px}px;border-radius:${rund * px}px;background:${GRUND};display:grid;place-items:center}svg{width:${anteil * px}px;margin-top:-${px * .01}px}</style><div>${svg}</div>`);
    await p.screenshot({ path: path.join(R, datei), omitBackground: true });
  };
  await mach(648, .52, 0, 'app/src/main/res/drawable-nodpi/ic_logo.png'); // sichtbar sind 72 von 108 dp, im Kreis 66
  await mach(512, .76, 0, 'store/play/symbol.png');
  await mach(512, .76, .22, 'marke/symbol-512.png');
  await b.close();
})();
