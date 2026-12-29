// Baut die Bilder für den Play Store und die App-Seite aus den Testbildern der App:
// git fetch origin testbilder && git worktree add /tmp/tb origin/testbilder && node marke/store.js /tmp/tb <Ordner für die Webseite>
const { chromium } = require('playwright'), fs = require('fs'), path = require('path');
const [TB, WEB] = process.argv.slice(2), H = __dirname, P = path.join(H, '../store/play'), A = path.join(H, '../plugin/src/assets');
const b64 = (f, t) => `data:${t};base64,` + fs.readFileSync(f).toString('base64');
const bild = n => b64(path.join(TB, n + '.png'), 'image/png');
const CSS = `@font-face{font-family:M;src:url(${b64(A + '/montserrat.woff2', 'font/woff2')});font-weight:100 900}@font-face{font-family:M;font-style:italic;src:url(${b64(A + '/montserrat-kursiv.woff2', 'font/woff2')});font-weight:100 900}
*{box-sizing:border-box;margin:0}body{font-family:M;color:#251a78;background:radial-gradient(70% 50% at 0 0,#ffc4da,transparent),radial-gradient(80% 60% at 100% 10%,#bcd2ff,transparent),radial-gradient(90% 50% at 50% 100%,#d5c2ff,transparent),#fff;overflow:hidden;position:relative}
.h{border:10px solid #fff;border-radius:64px;overflow:hidden;box-shadow:0 30px 90px rgba(72,40,160,.35);background:#fff}.h img{display:block;width:100%}
h1{font-weight:850;letter-spacing:-.04em;line-height:1.08}em{background:linear-gradient(100deg,#f4304a,#d61f9c 48%,#7a3cff);-webkit-background-clip:text;color:transparent;padding-right:.08em}`;
const L = [['1-start', '34-start', 'Musik aus Berlin,<br>ganz ohne Konto'], ['2-player', '34-player', 'Alben in<br>voller Länge'], ['3-radio', '34-radio', 'OneBerlinRadio<br>live hören'], ['4-downloads', '34-downloads-offline', 'Auch ohne<br>Internet'], ['5-widgets', '34-widget-musik', 'Player auf dem<br>Startbildschirm']];
(async () => {
  const b = await chromium.launch(), p = await b.newPage();
  const mach = async (w, h, html, datei) => { await p.setViewportSize({ width: w, height: h }); await p.setContent(`<style>${CSS}body{width:${w}px;height:${h}px}</style>${html}`); await p.evaluate(() => document.fonts.ready); await p.waitForTimeout(300); await p.screenshot({ path: datei }); };
  for (const [ziel, quelle, text] of L) await mach(1080, 1920, `<h1 style="font-size:88px;text-align:center;padding-top:84px">${text}</h1><div class="h" style="width:740px;margin:56px auto 0">` + `<img src="${bild(quelle)}"></div>`, path.join(P, ziel + '.png'));
  await mach(1024, 500, `<div style="position:absolute;left:60px;top:96px">${fs.readFileSync(A + '/zeichen.svg', 'utf8').replace('<svg ', '<svg width="170" ')}<h1 style="font-size:66px;margin:26px 0 12px">OneBerlin<em>Music</em></h1><p style="font-size:29px;font-weight:600">Musik, Hörbücher und Radio</p></div><div class="h" style="position:absolute;right:46px;top:50px;width:290px;border-width:7px;border-radius:38px"><img src="${bild('34-player')}"></div>`, path.join(P, 'titelbild.png'));
  if (WEB) for (const [i, q] of ['34-start', '34-player', '34-radio', '34-downloads-offline'].entries()) { await p.setViewportSize({ width: 840, height: 1820 }); await p.setContent(`<body style="margin:0"><img style="width:840px;height:1820px;object-fit:cover;object-position:top" src="${bild(q)}">`); await p.waitForTimeout(200); await p.screenshot({ path: path.join(WEB, `oneberlinmusic-${i + 1}.png`) }); }
  await b.close();
})();
