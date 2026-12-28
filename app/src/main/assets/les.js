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
  // Ordforklaringer som er skjult på nettsiden: behold ordet, fjern forklaringen. Ellers limes den rett inn i setningen.
  doc.querySelectorAll('[role=tooltip],[class*="tooltip-popover"],[class*="tooltip-content"]').forEach(function (x) { x.remove(); });
  doc.querySelectorAll('p button,li button,[data-tooltip-anchor],[class*="tooltip-anchor"]').forEach(function (x) { var t = ren(x.textContent); if (t && t.length < 60 && x.closest('p,li')) x.replaceWith(doc.createTextNode(t)); });
  // Logoer, ikoner og småbilder skal ikke blåses opp.
  Array.from(dokument.querySelectorAll('img')).forEach(function (x, i) {
    var k = kopi[i]; if (!k) return;
    var u = bildeAdresse(x, base), b = x.naturalWidth || 0, w = parseInt(x.getAttribute('width')) || 0;
    if (!/^https:/.test(u) || (b > 1 && b < 300) || (w > 0 && w < 300) || /\.svg|logo|favicon|icon|ikon|avatar|byline|profil|teasers|gfx\//i.test(u)) k.remove();
    else { k.setAttribute('src', u); ['srcset', 'data-srcset', 'data-src', 'sizes', 'loading'].forEach(function (a) { k.removeAttribute(a); }); var p = k.closest('picture'); if (p) p.replaceWith(k); }
  });
  // Navnet på den som siteres ligger i bunnen av sitatet, og må merkes for ikke å bli ryddet bort.
  doc.querySelectorAll('blockquote').forEach(function (x) {
    var n = []; x.querySelectorAll('footer,cite,figcaption').forEach(function (y) { if (!y.isConnected || y.parentElement.closest('footer,cite')) return; var b = Array.from(y.querySelectorAll('p,span,div')).filter(function (z) { return !z.children.length && ren(z.textContent); }).map(function (z) { return ren(z.textContent); }); var t = b.length > 1 ? b.join(', ') : ren(y.textContent); if (t) n.push(t); y.remove(); });
    if (n.length) { var p = doc.createElement('p'); p.textContent = '¤¤' + n.join(', ').replace(/^[–—-]\s*/, ''); x.appendChild(p); }
    var o = x.closest('aside'); if (o && ren(o.textContent).length < 600) { var h = doc.createElement('div'); while (o.firstChild) h.appendChild(o.firstChild); o.replaceWith(h); }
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
  d.querySelectorAll('p,div,span,li,h2,h3').forEach(function (x) { if (/^(annonse|annonsørinnhold|les også:?.*|del|kopier lenke|innhold|innholdsfortegnelse|foto:?|vis mer|nyhe(i)?tstips|(vet|veit) du no(e|ko) om sak(en|a)\?.*|tv 2 play|tilknyttede emner til denne saken|artikkelen er oppdatert|har du tips\?.*|har du tips, bilder eller video\?.*|logg inn på .* og finn artiklene på.*|saken fortsetter under annonsen\.?|artikkelen fortsetter under annonsen\.?)$/i.test(ren(x.textContent)) && ren(x.textContent).length < 160) x.remove(); });
  // Lister som bare er lenker, er menyer eller emner og ikke tekst.
  d.querySelectorAll('ul,ol').forEach(function (x) { var l = Array.from(x.querySelectorAll('a')).reduce(function (n, y) { return n + y.textContent.trim().length; }, 0); if (l > x.textContent.trim().length * .7) x.remove(); });
  d.querySelectorAll('h1').forEach(function (x) { x.remove(); });
  d.querySelectorAll('a').forEach(function (x) { x.replaceWith.apply(x, Array.from(x.childNodes)); });
  d.querySelectorAll('*').forEach(function (x) { Array.from(x.attributes).forEach(function (t) { if (['src', 'alt'].indexOf(t.name) < 0) x.removeAttribute(t.name); }); });
  // Tomme rester gir store hull, og overskrifter uten tekst under er løse ender.
  for (var r = 0; r < 4; r++) d.body.querySelectorAll('p,div,span,section,header,figure,figcaption,li,ul,strong,em,h2,h3,h4,blockquote').forEach(function (x) { if (!ren(x.textContent) && !x.querySelector('img')) x.remove(); });
  d.querySelectorAll('h2,h3,h4').forEach(function (x) { if (ren(x.textContent) === tittel) x.remove(); });
  // «Hei! Har du tips?»-bokser fra journalisten.
  d.querySelectorAll('h2,h3').forEach(function (x) { if (!/^(hei!?|har du tips.*|tips oss.*|kontakt oss.*)$/i.test(ren(x.textContent))) return; var y = x; while (y.parentElement && y.parentElement !== d.body && ren(y.parentElement.textContent).length < 300) y = y.parentElement; y.remove(); });
  // Bildetekster og personkort som står løst i teksten, blir små bildetekster.
  var blad = function (x) { return Array.from(x.querySelectorAll('p,h2,h3,h4,span,figcaption,div')).filter(function (y) { return !y.querySelector('p,h2,h3,h4,span,figcaption,div') && ren(y.textContent); }); };
  Array.from(d.querySelectorAll('p,span,div')).forEach(function (x) {
    if (!x.isConnected || x.closest('figcaption') || x.querySelector('p,div,img') || ren(x.textContent).length > 350 || !/(^|\s)foto(montasje)?:\s?.{2,70}$/i.test(ren(x.textContent))) return;
    var y = x; while (y.parentElement && y.parentElement !== d.body && !y.parentElement.querySelector('img') && ren(y.parentElement.textContent).length < 250) y = y.parentElement;
    var deler = y === x ? [] : blad(y).map(function (z) { return ren(z.textContent); }), c = d.createElement('figcaption'), hel = ren(y.textContent);
    c.textContent = deler.length > 1 && deler.join('').replace(/\s/g, '').length === hel.replace(/\s/g, '').length ? deler.map(function (z) { return /[.!?:]$/.test(z) ? z : z + '.'; }).join(' ').replace(/\.$/, '') : hel; y.replaceWith(c);
  });
  // Mellomtitler som er satt som vanlige avsnitt.
  d.querySelectorAll('p').forEach(function (x) { var t = ren(x.textContent), e = x.nextElementSibling, f = x.previousElementSibling; if (t.length > 3 && t.length < 34 && !/[.!?:;,…»"]$/.test(t) && !/^[–-]/.test(t) && !/:/.test(t) && !x.querySelector('img') && f && e && e.tagName === 'P' && ren(e.textContent).length > 40 && !x.closest('li,figure,blockquote')) { var h = d.createElement('h2'); h.textContent = t; x.replaceWith(h); } });
  // Emneliste, løs henvisning eller «Hør mer:» helt til slutt, og en enslig stikktittel først.
  var ytterst = function (siste) { var l = Array.from(d.body.querySelectorAll('p,ul,ol,h2,h3,h4,img,figcaption')).filter(function (x) { return !x.closest('li') && (x.tagName === 'IMG' || ren(x.textContent)); }); return siste ? l[l.length - 1] : l[0]; };
  for (var q = 0; q < 3; q++) { var z = ytterst(true); if (!z) break; if (/^[UO]L$/.test(z.tagName) ? Array.from(z.children).every(function (y) { return ren(y.textContent).length < 26 && !/[.!?]$/.test(ren(y.textContent)); }) : /^H\d$/.test(z.tagName) || (z.tagName === 'P' && /:$/.test(ren(z.textContent)))) z.remove(); else break; }
  var y1 = ytterst(false); if (y1 && y1.tagName === 'P' && /:$/.test(ren(y1.textContent)) && ren(y1.textContent).length < 30) y1.remove();
  // Ingressen: den avisen selv oppgir, eller første avsnitt. Vises større.
  var lik = function (s) { return ren(s).toLowerCase().replace(/[^a-zæøå0-9]/g, '').slice(0, 45); }, ing = meta('og:description') || meta('description'), avsnitt = Array.from(d.querySelectorAll('p')).filter(function (x) { return ren(x.textContent).length > 25 && !x.closest('blockquote'); }), forste = avsnitt[0];
  if (ing.length < 30 || ing.length > 340 || /…$|\.\.\.$/.test(ing)) ing = '';
  // Noen saker har avisens faste omtale av seg selv der ingressen skal stå. En ekte ingress deler ord med saken.
  if (ing) { var innhold = (tittel + ' ' + ren(d.body.textContent)).toLowerCase(), viktige = (ing.toLowerCase().match(/[a-zæøå]{5,}/g) || []), felles = viktige.filter(function (w) { return innhold.indexOf(w.slice(0, 6)) >= 0; }).length; if (/også kjent som|holder til på|ansvarlig redaktør|nettavis|regionavis|lokalavis/i.test(ing) && felles < viktige.length * .5 || viktige.length > 5 && felles < viktige.length * .15) ing = ''; }
  var finnes = ing ? avsnitt.slice(0, 4).filter(function (x) { return lik(x.textContent) === lik(ing); })[0] : null, ingress = '';
  if (finnes) { ingress = ren(finnes.textContent); finnes.remove(); } else if (ing && lik(d.body.textContent).indexOf(lik(ing).slice(0, 30)) < 0 && lik(ing) !== lik(tittel)) ingress = ing;
  else if (forste && ren(forste.textContent).length < 340 && !forste.closest('figure')) { ingress = ren(forste.textContent); forste.remove(); }
  var bilde = meta('og:image'), ord = ren(d.body.textContent + ' ' + ingress);
  if (ord.length < 150) return { ok: false };
  try { bilde = new URL(bilde, base).href; } catch (e) { bilde = ''; }
  // Det første bildet løftes ut, så det kan stå ved siden av tittelen.
  var forst = d.querySelector('img'), bildetekst = '';
  if (forst) {
    bilde = forst.getAttribute('src'); var fig = forst.closest('figure');
    if (fig && fig.querySelectorAll('img').length === 1 && ren(fig.textContent).length < 400) { var ft = fig.querySelector('figcaption'); bildetekst = ren((ft || fig).textContent); fig.remove(); } else forst.remove();
    // Bildeteksten kan ligge utenfor bildet. Er det første i saken en bildetekst, hører den til her.
    var ff = ytterst(false); if (!bildetekst && ff && ff.tagName === 'FIGCAPTION') { bildetekst = ren(ff.textContent); ff.remove(); }
  } else if (/logo|favicon|gfx\/|\/api\/og\/|\.svg/i.test(bilde)) bilde = '';
  // Sitater blir egne kort. Står bildet rett foran sitatet, eller inni det, hører de sammen og vises side om side.
  Array.from(d.querySelectorAll('blockquote')).forEach(function (x) {
    var hvem = '', sagt = []; if (!x.querySelector('p')) { var pp = d.createElement('p'); pp.textContent = ren(x.textContent); if (!x.querySelector('img')) x.textContent = ''; x.appendChild(pp); }
    x.querySelectorAll('p').forEach(function (p) { var t = ren(p.textContent); if (/^¤¤/.test(t)) hvem = t.slice(2); else if (t) sagt.push(t); });
    var hel = sagt.join(' ').replace(/^[«"“”]\s*|\s*[»"“”]$/g, '').replace(/^[–—-]\s*/, ''); if (!hel) { x.remove(); return; }
    var enkelt = function (e) { if (!e || e.querySelectorAll('img').length !== 1 && e.tagName !== 'IMG' || e.querySelector('blockquote,.q')) return false; var c = e.querySelector('figcaption'); return ren(e.textContent) === (c ? ren(c.textContent) : ''); };
    var nabo = function (foran) { var y = x; while (y.parentElement && y !== d.body && !(foran ? y.previousElementSibling : y.nextElementSibling)) y = y.parentElement; return y === d.body ? null : foran ? y.previousElementSibling : y.nextElementSibling; };
    var kort = d.createElement('div'), b = null, etter = nabo(false), tekst = null; kort.className = 'q';
    if (x.querySelector('img')) b = x.querySelector('img'); else {
      var fo = nabo(true); if (fo && fo.tagName === 'FIGCAPTION' && enkelt(fo.previousElementSibling) && !fo.previousElementSibling.querySelector('figcaption')) { tekst = fo; fo = fo.previousElementSibling; }
      // Et bilde etter sitatet brukes bare når bildeteksten har navnet på den som siteres.
      if (enkelt(fo)) b = fo; else { tekst = null; var et = hvem.split(',')[0].split(' ').pop(); if (enkelt(etter) && et.length > 2 && ren(etter.textContent).indexOf(et) >= 0) b = etter; }
    }
    x.replaceWith(kort);
    if (b) { var bi = b.tagName === 'IMG' ? b : b.querySelector('img'), bt = tekst || (b.querySelector && b.querySelector('figcaption')), fi = d.createElement('figure'); fi.appendChild(bi); if (bt) { var fc = d.createElement('figcaption'); fc.textContent = ren(bt.textContent); fi.appendChild(fc); if (tekst) tekst.remove(); } if (b !== bi) b.remove(); kort.appendChild(fi); }
    var bq = d.createElement('blockquote'), p1 = d.createElement('p'); p1.textContent = '«' + hel + '»'; bq.appendChild(p1); if (hvem) { var na = d.createElement('footer'); na.textContent = hvem; bq.appendChild(na); } kort.appendChild(bq);
  });
  d.querySelectorAll('figcaption').forEach(function (x) { if (/foto:\s*foto:/i.test(x.textContent)) x.textContent = x.textContent.replace(/foto:\s*foto:/i, 'Foto:'); });
  var navn = ren(a.byline || '').replace(/^(av|tekst|foto|journalist):?\s+/i, ''); if (/^(TV 2 AS|NRK|VG|VOL)$/i.test(navn)) navn = '';
  return { ok: true, tittel: tittel, ingress: ingress, forfatter: navn.slice(0, 120), html: d.body.innerHTML, ord: ord.split(/\s+/).length,
    bilde: bilde, bildetekst: bildetekst };
}
function lesHtml(html, adresse) {
  try { var d = new DOMParser().parseFromString(html, 'text/html'), b = d.createElement('base'); b.href = adresse; d.head.insertBefore(b, d.head.firstChild); return JSON.stringify(lesArtikkel(d)); } catch (e) { return JSON.stringify({ ok: false }); }
}
