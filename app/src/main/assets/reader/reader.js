(function () {
  if (window.Lume) return;
  var NS = 'http://www.w3.org/1999/xhtml';
  var S = null;           // configurações atuais
  var page = 0;           // página atual (modo paginado)
  var frac = 0;           // fração lida do capítulo
  var bridge = window.Android || { onProgress: function () {}, next: function () {}, prev: function () {}, toggleUi: function () {} };

  function el(tag) { return document.createElementNS(NS, tag); }
  function root() { return document.scrollingElement || document.documentElement; }
  function W() { return window.innerWidth; }
  function H() { return window.innerHeight; }

  var FONTS = [
    ['Literata', 'literata', true], ['Merriweather', 'merriweather', true],
    ['Atkinson Hyperlegible', 'atkinson-hyperlegible', true], ['Lexend', 'lexend', false],
    ['OpenDyslexic', 'opendyslexic', true]
  ];
  function fontFaces() {
    var css = '';
    FONTS.forEach(function (f) {
      var base = 'https://appassets.androidplatform.net/assets/reader/fonts/' + f[1] + '-latin-';
      css += "@font-face{font-family:'" + f[0] + "';font-weight:400;font-style:normal;src:url('" + base + "400-normal.woff2')}";
      css += "@font-face{font-family:'" + f[0] + "';font-weight:700;font-style:normal;src:url('" + base + "700-normal.woff2')}";
      if (f[2]) {
        css += "@font-face{font-family:'" + f[0] + "';font-weight:400;font-style:italic;src:url('" + base + "400-italic.woff2')}";
        css += "@font-face{font-family:'" + f[0] + "';font-weight:700;font-style:italic;src:url('" + base + "700-italic.woff2')}";
      }
    });
    return css;
  }

  function buildCss(s) {
    var m = s.margin, vm = Math.max(28, Math.round(m * 1.2));
    var c = fontFaces();
    c += 'html{background:' + s.bg + ' !important;-webkit-text-size-adjust:none;}';
    c += 'body{background:transparent !important;color:' + s.fg + ' !important;font-size:' + s.size + '% !important;' +
      'line-height:' + s.lh + ' !important;word-wrap:break-word;-webkit-hyphens:auto;hyphens:auto;}';
    c += 'body *{color:inherit !important;background-color:transparent !important;border-color:' + s.fg + '33 !important;}';
    c += 'p,li,blockquote,dd,div{line-height:inherit !important;}';
    if (s.font) c += 'body,body p,body div,body span,body li,body blockquote,body h1,body h2,body h3,body h4,body h5,body h6{font-family:' + s.font + ' !important;}';
    if (s.justify) c += 'p{text-align:justify !important;}';
    else c += 'p{text-align:left !important;}';
    c += 'a,a *{color:' + s.accent + ' !important;text-decoration:none !important;}';
    c += 'img,svg,video{max-width:100% !important;height:auto !important;}';
    c += '::selection{background:' + s.accent + '55;}';
    if (s.dark) c += 'img{opacity:.88;}';
    if (s.paged) {
      c += 'html{height:' + H() + 'px !important;overflow:hidden !important;}';
      c += 'body{margin:0 !important;box-sizing:border-box !important;height:' + H() + 'px !important;' +
        'padding:' + vm + 'px ' + m + 'px !important;' +
        '-webkit-column-width:' + (W() - 2 * m) + 'px !important;column-width:' + (W() - 2 * m) + 'px !important;' +
        '-webkit-column-gap:' + (2 * m) + 'px !important;column-gap:' + (2 * m) + 'px !important;column-fill:auto !important;' +
        'max-width:none !important;width:auto !important;}';
      c += 'img,svg{max-height:' + (H() - 2 * vm - 8) + 'px !important;object-fit:contain;break-inside:avoid;}';
      c += '#lume-end{display:none !important;}';
    } else {
      c += 'html{overflow-x:hidden !important;}';
      c += 'body{margin:0 !important;padding:' + vm + 'px ' + m + 'px ' + (vm + 24) + 'px !important;max-width:none !important;}';
      c += '#lume-end{display:block;margin:48px 0 24px;text-align:center;}';
      c += '#lume-end button{font:600 15px sans-serif;color:' + s.bg + ' !important;background:' + s.accent + ' !important;' +
        'border:0;border-radius:24px;padding:12px 24px;}';
    }
    return c;
  }

  function pages() {
    if (!S || !S.paged) return 1;
    return Math.max(1, Math.round(root().scrollWidth / W()));
  }

  function report() {
    var p = pages();
    if (S && S.paged) frac = p <= 1 ? 1 : page / (p - 1);
    else {
      var max = root().scrollHeight - H();
      frac = max <= 0 ? 1 : Math.min(1, Math.max(0, root().scrollTop / max));
    }
    try { bridge.onProgress(frac, page, p); } catch (e) {}
  }

  function goPage(n, smooth) {
    var p = pages();
    page = Math.max(0, Math.min(p - 1, n));
    var x = page * W();
    if (smooth && root().scrollTo) root().scrollTo({ left: x, behavior: 'smooth' });
    else root().scrollLeft = x;
    report();
  }

  function next() {
    if (S.paged) {
      if (page >= pages() - 1) bridge.next(); else goPage(page + 1, true);
    } else {
      var t = root().scrollTop, max = root().scrollHeight - H();
      if (t >= max - 4) bridge.next(); else root().scrollTo({ top: t + H() * 0.9, behavior: 'smooth' });
    }
  }
  function prev() {
    if (S.paged) {
      if (page <= 0) bridge.prev(); else goPage(page - 1, true);
    } else {
      var t = root().scrollTop;
      if (t <= 4) bridge.prev(); else root().scrollTo({ top: t - H() * 0.9, behavior: 'smooth' });
    }
  }

  function restore(f) {
    if (S.paged) goPage(Math.round(f * (pages() - 1)), false);
    else { root().scrollTop = f * (root().scrollHeight - H()); report(); }
  }

  function ensureNodes() {
    var head = document.head || document.getElementsByTagName('head')[0];
    if (!head) { head = el('head'); document.documentElement.insertBefore(head, document.body); }
    var st = document.getElementById('lume-style');
    if (!st) { st = el('style'); st.id = 'lume-style'; head.appendChild(st); }
    var meta = document.getElementById('lume-vp');
    if (!meta) {
      meta = el('meta'); meta.id = 'lume-vp'; meta.setAttribute('name', 'viewport');
      meta.setAttribute('content', 'width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no');
      head.appendChild(meta);
    }
    if (!document.getElementById('lume-end') && document.body) {
      var end = el('div'); end.id = 'lume-end';
      var b = el('button'); b.textContent = 'Próximo capítulo →';
      b.addEventListener('click', function (e) { e.stopPropagation(); bridge.next(); });
      end.appendChild(b); document.body.appendChild(end);
    }
    return st;
  }

  function apply(s, keep) {
    var f = keep === undefined ? frac : keep;
    S = s;
    ensureNodes().textContent = buildCss(s);
    // espera o layout recalcular
    requestAnimationFrame(function () { requestAnimationFrame(function () { restore(f); }); });
  }

  // ---------- gestos ----------
  var sx = 0, sy = 0, st0 = 0, moved = false;
  document.addEventListener('touchstart', function (e) {
    var t = e.touches[0]; sx = t.clientX; sy = t.clientY; st0 = Date.now(); moved = false;
  }, { passive: true });
  document.addEventListener('touchmove', function (e) {
    var t = e.touches[0];
    if (Math.abs(t.clientX - sx) > 10 || Math.abs(t.clientY - sy) > 10) moved = true;
    if (S && S.paged && e.cancelable) e.preventDefault();
  }, { passive: false });
  document.addEventListener('touchend', function (e) {
    if (!S || !S.paged) return;
    var t = e.changedTouches[0], dx = t.clientX - sx, dy = t.clientY - sy;
    if (Math.abs(dx) > 40 && Math.abs(dx) > Math.abs(dy) && Date.now() - st0 < 800) {
      if (dx < 0) next(); else prev();
    }
  }, { passive: true });

  document.addEventListener('click', function (e) {
    if (moved) return;
    var a = e.target.closest ? e.target.closest('a') : null;
    if (a && a.getAttribute('href')) return; // deixa o link funcionar
    var sel = window.getSelection && window.getSelection().toString();
    if (sel) return;
    var x = e.clientX, w = W();
    if (S && S.paged) {
      if (x < w * 0.28) prev(); else if (x > w * 0.72) next(); else bridge.toggleUi();
    } else bridge.toggleUi();
  }, true);

  var scrollTimer = null;
  window.addEventListener('scroll', function () {
    if (S && S.paged) return;
    clearTimeout(scrollTimer); scrollTimer = setTimeout(report, 150);
  }, { passive: true });

  window.addEventListener('resize', function () { if (S) apply(S, frac); });
  if (document.fonts && document.fonts.ready) document.fonts.ready.then(function () { if (S) apply(S, frac); });
  window.addEventListener('load', function () { if (S) apply(S, frac); });

  function goAnchor(id) {
    var t = document.getElementById(id) || document.getElementsByName(id)[0];
    if (!t) return;
    if (S.paged) {
      var left = t.getBoundingClientRect().left + root().scrollLeft;
      goPage(Math.floor(left / W()), false);
    } else { t.scrollIntoView(); report(); }
  }

  window.Lume = { apply: apply, restore: restore, next: next, prev: prev, goAnchor: goAnchor };
})();
