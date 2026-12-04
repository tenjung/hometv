/* 집TV 브라우저 광고 가리기(모든 프레임, 페이지 시작 때).
 * 1) 국내 광고 차단 목록(List-KR)의 사이트별·전체 숨김 규칙을 앱에서 받아 CSS로 넣는다.
 * 2) 목록에 없는 광고도 모양으로 찾아 숨긴다:
 *    - 다른 사이트로 가는 링크에 걸린 배너 그림(가로로 길쭉한 띠·세로로 긴 날개·움직이는 gif)
 *    - 화면 위에 떠서 내용을 가리는 고정 광고 상자(닫기 단추 대신 다른 사이트 링크만 있는 것)
 * 영상 플레이어(video·iframe 를 품은 요소)는 건드리지 않는다. 앱 메뉴에서 광고 차단을 끄면 아무것도 하지 않는다. */
(function () {
  if (window.__homeTvAds) return;
  window.__homeTvAds = true;
  var native = window.HomeTVNative;
  try { if (!native || !native.adblockOn || !native.adblockOn()) return; } catch (e) { return; }
  // The app's own catalog has no ads; do not inspect it after every React update.
  try { if (native.isHomeHost && native.isHomeHost(location.hostname)) return; } catch (e) {}

  var BASE = [
    'ins.adsbygoogle', '.adsbygoogle', '[id^="google_ads_"]', '[id^="div-gpt-ad"]', '[data-ad-slot]', '[data-ad-client]',
    'iframe[src*="doubleclick.net"]', 'iframe[src*="googlesyndication.com"]', 'iframe[id^="google_ads"]',
    'iframe[src*="adnxs.com"]', 'iframe[src*="exoclick"]', 'iframe[src*="mgid.com"]', 'iframe[src*="taboola.com"]',
    '.ad-banner', '.ad_banner', '.adBanner', '.banner-ad', '.ad-container', '.ads-container', '.ad-wrapper', '.ad-slot',
    '[id^="taboola-"]', '.trc_rbox_container', '.OUTBRAIN', '[id^="mgid_"]', 'a[href*="doubleclick.net"]'
  ].join(',') + '{display:none !important}';

  function addStyle(id, text) {
    if (!text || document.getElementById(id) || !document.documentElement) return;
    var s = document.createElement('style');
    s.id = id;
    s.textContent = text;
    (document.head || document.documentElement).appendChild(s);
  }

  var listCss = '';
  try { listCss = native.adCss ? String(native.adCss(location.hostname) || '') : ''; } catch (e) {}
  function styles() { addStyle('hometv-ads-base', BASE); addStyle('hometv-ads-list', listCss); }

  // ---- 모양으로 찾기 ----
  function site(h) {
    h = (h || '').toLowerCase().replace(/^www\./, '');
    var p = h.split('.');
    if (p.length <= 2) return h;
    var cc = p[p.length - 1].length === 2 && /^(co|or|go|ne|ac|re|pe|com|net|org|edu|gov)$/.test(p[p.length - 2]);
    return p.slice(cc ? -3 : -2).join('.');
  }
  var mySite = site(location.hostname);
  var GAMBLE = /(casino|toto|bet|slot|baccarat|powerball|카지노|토토|바카라|슬롯|파워볼|먹튀|배팅|베팅)/i;

  function external(a) {
    try {
      var u = new URL(a.href, location.href);
      if (!/^https?:$/.test(u.protocol)) return false;
      return site(u.hostname) !== mySite;
    } catch (e) { return false; }
  }

  function hasPlayer(el) { return !!(el.querySelector && el.querySelector('video,iframe[allowfullscreen],iframe[src*="player"],iframe[src*="embed"]')); }

  function hide(el) {
    if (!el || el.__homeTvHidden || el === document.body || el === document.documentElement || hasPlayer(el)) return;
    el.__homeTvHidden = true;
    el.style.setProperty('display', 'none', 'important');
  }

  // 배너처럼 생긴 그림인가: 가로 띠(가로/세로 ≥ 2.5), 세로 날개(세로/가로 ≥ 2.5), 흔한 광고 크기, 움직이는 gif
  function bannerish(img) {
    var w = img.naturalWidth || img.width, h = img.naturalHeight || img.height;
    if (w < 120 || h < 40) return false;
    var r = w / h, src = (img.currentSrc || img.src || '').toLowerCase();
    if (r >= 2.5 || r <= 0.4) return true;
    if (/\.gif(\?|$)/.test(src)) return true;
    var sizes = ['300x250', '336x280', '250x250', '200x200', '320x100', '320x50', '728x90', '970x90', '160x600', '120x600'];
    return sizes.indexOf(w + 'x' + h) >= 0;
  }

  function inspectLink(a) {
      if (a.__homeTvSeen) return;
      var img = a.querySelector('img, picture img');
      var text = (a.textContent || '') + ' ' + (a.href || '') + ' ' + (img ? (img.alt || '') + ' ' + (img.src || '') : '');
      if (!img) {
        if (GAMBLE.test(text) && external(a)) { a.__homeTvSeen = true; hide(a); }
        return;
      }
      if (!img.complete) {
        if (!img.__homeTvAdLoad) { img.__homeTvAdLoad = true; img.addEventListener('load', function () { enqueue(a); }, { once: true }); }
        return;
      }
      a.__homeTvSeen = true;
      if (external(a) && (bannerish(img) || GAMBLE.test(text))) hide(bannerBox(a));
  }

  // 배너 링크를 감싼 빈 칸(링크 하나만 든 작은 상자)까지 같이 숨긴다.
  function bannerBox(a) {
    var el = a;
    for (var i = 0; i < 2; i++) {
      var p = el.parentElement;
      if (!p || p === document.body || p.children.length !== 1 || (p.textContent || '').trim().length > 20) break;
      el = p;
    }
    return el;
  }

  // 화면을 덮는 고정 광고 상자: position fixed/sticky, 화면의 15% 이상, 다른 사이트 링크가 있고 영상은 없음
  function inspectOverlay(el) {
    var vw = innerWidth, vh = innerHeight;
      var cs = getComputedStyle(el);
      if (cs.position !== 'fixed' && cs.position !== 'sticky') return;
      var r = el.getBoundingClientRect();
      if (r.width * r.height < vw * vh * 0.15 && !(r.width > vw * 0.6 && r.height > 50)) return;
      if (hasPlayer(el)) return;
      var links = el.tagName === 'A' ? [el] : el.querySelectorAll('a[href]');
      var ext = 0;
      for (var j = 0; j < links.length; j++) if (external(links[j])) ext++;
      var text = (el.textContent || '');
      if ((ext > 0 && ext >= links.length / 2) || GAMBLE.test(text)) hide(el);
  }

  // Inspect added subtrees in short batches, rather than rescanning the whole page.
  var timer = 0, pending = [], queued = new WeakSet();
  function enqueue(el) {
    if (!el || el.nodeType !== 1 || queued.has(el) || /^hometv-/.test(el.id || '') || el.hasAttribute('data-tvnav')) return;
    queued.add(el); pending.push(el); schedule();
  }
  function collect(root) {
    if (!root) return;
    enqueue(root);
    if (root.querySelectorAll) {
      var list = root.querySelectorAll('a[href],div,section,aside');
      for (var i = 0; i < list.length; i++) enqueue(list[i]);
    }
    // A link added inside an existing overlay must recheck that overlay as well.
    for (var p = root.parentElement, depth = 0; p && p !== document.body && depth < 6; p = p.parentElement, depth++) enqueue(p);
  }
  function flush() {
    timer = 0;
    if (document.hidden) return;
    var start = Date.now(), count = 0;
    while (count < pending.length && count < 60 && Date.now() - start < 6) {
      var el = pending[count++]; queued.delete(el);
      if (!el.isConnected || el.__homeTvHidden) continue;
      try {
        if (el.matches('a[href]')) inspectLink(el);
        if (el.matches('div,section,aside,a')) inspectOverlay(el);
      } catch (e) {}
    }
    pending.splice(0, count);
    if (pending.length) schedule();
  }
  function schedule() {
    if (timer || document.hidden) return;
    timer = setTimeout(flush, 80);
  }

  function start() {
    styles();
    collect(document.body || document.documentElement);
    try { new MutationObserver(function (records) {
      for (var i = 0; i < records.length; i++) {
        var record = records[i];
        enqueue(record.target);
        for (var j = 0; j < record.addedNodes.length; j++) collect(record.addedNodes[j]);
      }
    }).observe(document.documentElement, { childList: true, subtree: true }); } catch (e) {}
    document.addEventListener('visibilitychange', function () {
      if (document.hidden) { clearTimeout(timer); timer = 0; } else if (pending.length) schedule();
    });
  }
  if (document.readyState === 'loading') { styles(); document.addEventListener('DOMContentLoaded', start); }
  else start();
})();
