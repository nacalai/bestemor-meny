// Plukker ut selve artikkelen. Kjøres etter Readability.js, enten på en ferdig vist side eller på rå HTML fra lesHtml().
function bildeAdresse(x, base) {
  var valg = [], legg = function (s) { (s || '').split(/,\s+(?=https?:|\/|data:)/).forEach(function (d) { var m = d.trim().match(/^(\S+)\s+(\d+)w$/); if (m) valg.push([+m[2], m[1]]); }); };
  legg(x.getAttribute('srcset') || x.getAttribute('data-srcset')); var p = x.closest('picture'); if (p) p.querySelectorAll('source').forEach(function (s) { if (!/webp|avif/i.test(s.type || '') || !valg.length) legg(s.getAttribute('srcset') || s.getAttribute('data-srcset')); });
  valg.sort(function (a, b) { return a[0] - b[0]; });
  var v = valg.filter(function (a) { return a[0] >= 900; })[0] || valg[valg.length - 1], u = v ? v[1] : (x.currentSrc || x.getAttribute('data-src') || x.getAttribute('src') || '');
  if (!u || /^data:/.test(u)) return ''; try { return new URL(u, base).href; } catch (e) { return ''; }
}
function lesArtikkel(dokument) {
  if (/isAccessibleForFree\\?"?\s*[:=]\s*\\?"?false/i.test(dokument.documentElement.innerHTML)) return { ok: false, laast: true };
  var base = dokument.baseURI, doc = dokument.cloneNode(true), kopi = Array.from(doc.querySelectorAll('img')), ren = function (s) { return (s || '').replace(/\s+/g, ' ').trim(); };
  var meta = function (n) { var m = dokument.querySelector('meta[property="' + n + '"],meta[name="' + n + '"]'); return m ? ren(m.content) : ''; };
  // Logoer, ikoner og småbilder skal ikke blåses opp.
  Array.from(dokument.querySelectorAll('img')).forEach(function (x, i) {
    var k = kopi[i]; if (!k) return;
    var u = bildeAdresse(x, base), b = x.naturalWidth || 0, w = parseInt(x.getAttribute('width')) || 0;
    if (!/^https:/.test(u) || (b > 1 && b < 300) || (w > 0 && w < 300) || /\.svg|logo|favicon|icon|ikon|avatar|byline|profil|teasers|gfx\//i.test(u)) k.remove();
    else { k.setAttribute('src', u); ['srcset', 'data-srcset', 'data-src', 'sizes', 'loading'].forEach(function (a) { k.removeAttribute(a); }); var p = k.closest('picture'); if (p) p.replaceWith(k); }
  });
  doc.querySelectorAll('nav,footer,aside,form,button,dialog,[role=navigation],[role=banner],[role=dialog],a[href^="#"],[class*="related" i],[class*="teaser" i],[class*="advert" i],[class*="share" i],amedia-placeholder').forEach(function (x) { x.remove(); });
  // Klokkeslett vises for seg selv over saken. Her klistres de ellers sammen til «Publisert:15:01Oppdatert:15:07».
  doc.querySelectorAll('time').forEach(function (x) { var y = x; while (y.parentElement && y.parentElement !== doc.body && ren(y.parentElement.textContent).length < 90 && !y.parentElement.querySelector('h1,img,article')) y = y.parentElement; y.remove(); });
  // Merkelapper som «Nyheter» i toppen av saken.
  doc.querySelectorAll('article header, header').forEach(function (h) { h.querySelectorAll('span,a,small,div').forEach(function (x) { if (!x.closest('p,h1,h2,figure') && !x.querySelector('p,h1,h2,figure,img') && ren(x.textContent).length < 40) x.remove(); }); });
  // Finnes det en egen artikkel på siden, brukes bare den.
  var tekst = function (x) { return Array.from(x.querySelectorAll('p')).reduce(function (n, p) { return n + p.textContent.trim().length; }, 0); };
  var best = null, mest = 0;
  doc.querySelectorAll('article,[itemprop=articleBody],main').forEach(function (x) { var n = tekst(x); if (n > mest * 1.15) { best = x; mest = n; } });
  var tittel = meta('og:title') || ren(dokument.title), forfattere = [];
  if (best && mest > 200) { var b = best.cloneNode(true); doc.body.innerHTML = ''; doc.body.appendChild(b); }
  var a = new Readability(doc, { charThreshold: 200 }).parse();
  if (!a || a.length < 200) return { ok: false };
  var d = new DOMParser().parseFromString(a.content, 'text/html'), t = d.createTreeWalker(d, 128), n, vekk = []; while ((n = t.nextNode())) vekk.push(n); vekk.forEach(function (x) { x.remove(); });
  d.querySelectorAll('script,style,iframe,form,button,input,svg,video,audio,object,embed,noscript,source').forEach(function (x) { x.remove(); });
  // Fra «Temaer i artikkelen» og nedover er det bare reklame for avisen selv.
  d.querySelectorAll('h2,h3,h4,p,strong').forEach(function (x) { if (!x.isConnected || !/^(temaer i artikkelen|emner|les mer om|mer om saken|flere saker|siste nytt|følg det du er interessert i.*)$/i.test(ren(x.textContent))) return; var y = x; while (y.parentElement && y.parentElement !== d.body && ren(y.parentElement.textContent).length < 260 && y.parentElement.querySelectorAll('p').length < 3) y = y.parentElement; y.remove(); });
  d.querySelectorAll('p,div,span,li,h2,h3').forEach(function (x) { if (/^(annonse|annonsørinnhold|les også:?.*|del|kopier lenke|innhold|innholdsfortegnelse|foto:?|vis mer|nyhetstips|vet du noe om saken\?.*|tilknyttede emner til denne saken|artikkelen er oppdatert|har du tips\?.*|har du tips, bilder eller video\?.*|logg inn på .* og finn artiklene på.*|saken fortsetter under annonsen\.?|artikkelen fortsetter under annonsen\.?)$/i.test(ren(x.textContent)) && ren(x.textContent).length < 160) x.remove(); });
  // Lister som bare er lenker, er menyer eller emner og ikke tekst.
  d.querySelectorAll('ul,ol').forEach(function (x) { var l = Array.from(x.querySelectorAll('a')).reduce(function (n, y) { return n + y.textContent.trim().length; }, 0); if (l > x.textContent.trim().length * .7) x.remove(); });
  d.querySelectorAll('h1').forEach(function (x) { x.remove(); });
  d.querySelectorAll('a').forEach(function (x) { x.replaceWith.apply(x, Array.from(x.childNodes)); });
  d.querySelectorAll('*').forEach(function (x) { Array.from(x.attributes).forEach(function (t) { if (['src', 'alt'].indexOf(t.name) < 0) x.removeAttribute(t.name); }); });
  // Tomme rester gir store hull, og overskrifter uten tekst under er løse ender.
  for (var r = 0; r < 4; r++) d.body.querySelectorAll('p,div,span,section,header,figure,figcaption,li,ul,strong,em,h2,h3,h4,blockquote').forEach(function (x) { if (!ren(x.textContent) && !x.querySelector('img')) x.remove(); });
  d.querySelectorAll('h2,h3,h4').forEach(function (x) { if (ren(x.textContent) === tittel) x.remove(); });
  // Ingressen: den avisen selv oppgir, eller første avsnitt. Vises større.
  var lik = function (s) { return ren(s).toLowerCase().replace(/[^a-zæøå0-9]/g, '').slice(0, 45); }, ing = meta('og:description') || meta('description'), avsnitt = Array.from(d.querySelectorAll('p')).filter(function (x) { return ren(x.textContent).length > 25; }), forste = avsnitt[0];
  if (ing.length < 30 || ing.length > 340 || /…$|\.\.\.$/.test(ing)) ing = '';
  var finnes = ing ? avsnitt.slice(0, 4).filter(function (x) { return lik(x.textContent) === lik(ing); })[0] : null, ingress = '';
  if (finnes) { ingress = ren(finnes.textContent); finnes.remove(); } else if (ing && lik(d.body.textContent).indexOf(lik(ing).slice(0, 30)) < 0 && lik(ing) !== lik(tittel)) ingress = ing;
  else if (forste && ren(forste.textContent).length < 340 && !forste.closest('figure')) { ingress = ren(forste.textContent); forste.remove(); }
  var bilde = meta('og:image'), ord = ren(d.body.textContent + ' ' + ingress);
  if (ord.length < 150) return { ok: false };
  try { bilde = new URL(bilde, base).href; } catch (e) { bilde = ''; }
  var navn = ren(a.byline || '').replace(/^(av|tekst|foto|journalist):?\s+/i, ''); if (/^(TV 2 AS|NRK|VG|VOL)$/i.test(navn)) navn = '';
  return { ok: true, tittel: tittel, ingress: ingress, forfatter: navn.slice(0, 120), html: d.body.innerHTML, ord: ord.split(/\s+/).length,
    bilde: (bilde && !d.querySelector('img') && !/logo|favicon|gfx\/|\/api\/og\/|\.svg/i.test(bilde)) ? bilde : '', harBilde: !!d.querySelector('img') };
}
function lesHtml(html, adresse) {
  try { var d = new DOMParser().parseFromString(html, 'text/html'), b = d.createElement('base'); b.href = adresse; d.head.insertBefore(b, d.head.firstChild); return JSON.stringify(lesArtikkel(d)); } catch (e) { return JSON.stringify({ ok: false }); }
}
