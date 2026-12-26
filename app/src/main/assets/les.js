// Plukker ut selve artikkelen. Kjøres i avisens side etter Readability.js.
function lesArtikkel(dokument) {
  if (/isAccessibleForFree\\?"?\s*[:=]\s*\\?"?false/i.test(dokument.documentElement.innerHTML)) return { ok: false, laast: true };
  var doc = dokument.cloneNode(true), kopi = Array.from(doc.querySelectorAll('img'));
  // Logoer, ikoner og småbilder skal ikke blåses opp.
  Array.from(dokument.querySelectorAll('img')).forEach(function (x, i) {
    var k = kopi[i]; if (!k) return;
    var u = (x.currentSrc || x.getAttribute('data-src') || x.getAttribute('src') || '').toLowerCase(), b = x.naturalWidth || 0, w = parseInt(x.getAttribute('width')) || 0;
    if ((b > 1 && b < 300) || (w > 0 && w < 300) || /\.svg|logo|icon|ikon|avatar|byline|profil|teasers|gfx\//.test(u)) k.remove();
    else if (x.currentSrc) k.setAttribute('src', x.currentSrc);
  });
  doc.querySelectorAll('nav,footer,aside,form,button,dialog,[role=navigation],[role=banner],[role=dialog],a[href^="#"],[class*="related" i],[class*="teaser" i],[class*="advert" i],[class*="share" i]').forEach(function (x) { x.remove(); });
  // Finnes det en egen artikkel på siden, brukes bare den.
  var tekst = function (x) { return Array.from(x.querySelectorAll('p')).reduce(function (n, p) { return n + p.textContent.trim().length; }, 0); };
  var best = null, mest = 0;
  doc.querySelectorAll('article,[itemprop=articleBody],main').forEach(function (x) { var n = tekst(x); if (n > mest * 1.15) { best = x; mest = n; } });
  var tittel = (dokument.querySelector('meta[property="og:title"]') || {}).content || dokument.title;
  if (best && mest > 200) { var b = best.cloneNode(true); doc.body.innerHTML = ''; doc.body.appendChild(b); }
  var a = new Readability(doc, { charThreshold: 200 }).parse();
  if (!a || a.length < 200) return { ok: false };
  var d = new DOMParser().parseFromString(a.content, 'text/html');
  d.querySelectorAll('script,style,iframe,form,button,input,svg,video,audio,object,embed,noscript').forEach(function (x) { x.remove(); });
  d.querySelectorAll('p,div,span,li,h2,h3').forEach(function (x) { if (/^(annonse|annonsørinnhold|les også:?|del|kopier lenke|innhold|innholdsfortegnelse|tilknyttede emner til denne saken|artikkelen er oppdatert|har du tips\?.*|har du tips, bilder eller video\?.*|logg inn på .* og finn artiklene på.*|saken fortsetter under annonsen\.?|artikkelen fortsetter under annonsen\.?)$/i.test(x.textContent.trim())) x.remove(); });
  // Lister som bare er lenker, er menyer eller emner og ikke tekst.
  d.querySelectorAll('ul,ol').forEach(function (x) { var l = Array.from(x.querySelectorAll('a')).reduce(function (n, y) { return n + y.textContent.trim().length; }, 0); if (l > x.textContent.trim().length * .7) x.remove(); });
  d.querySelectorAll('h1').forEach(function (x) { x.remove(); });
  d.querySelectorAll('a').forEach(function (x) { x.replaceWith.apply(x, Array.from(x.childNodes)); });
  d.querySelectorAll('*').forEach(function (x) { Array.from(x.attributes).forEach(function (t) { if (['src', 'srcset', 'sizes', 'alt'].indexOf(t.name) < 0) x.removeAttribute(t.name); }); });
  var m = dokument.querySelector('meta[property="og:image"]'), ord = d.body.textContent.trim();
  if (ord.length < 200) return { ok: false };
  return { ok: true, tittel: tittel, forfatter: (a.byline || '').slice(0, 120), html: d.body.innerHTML, ord: ord.split(/\s+/).length,
    bilde: (m && !d.querySelector('img') && !/logo|gfx\/|\/api\/og\//.test(m.content)) ? m.content : '' };
}
