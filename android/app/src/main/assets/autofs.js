/* 집TV 브라우저: 외부 사이트에서 영상이 재생되면 화면 전체로 키운다(자동 전체화면).
 * 다른 사이트 플레이어(iframe)는 안쪽을 건드릴 수 없으므로, 바깥 iframe 요소 자체를 화면 크기로 늘린다.
 * 앱이 window.__homeTvFs.on() / off() 를 부른다. 원래 스타일은 그대로 저장했다가 되돌린다. */
(function () {
  if (window.__homeTvFs) return;
  var saved = [];
  var target = null;
  var tokens = new WeakMap(), tokenCount = 0;
  var tokenPrefix = Date.now().toString(36) + Math.random().toString(36).slice(2) + ':';
  function token(el) {
    if (!tokens.has(el)) tokens.set(el, tokenPrefix + (++tokenCount));
    return tokens.get(el);
  }

  function area(el) {
    var r = el.getBoundingClientRect();
    if (r.width < 240 || r.height < 135) return 0;
    var cs = getComputedStyle(el);
    if (cs.visibility === 'hidden' || cs.display === 'none' || +cs.opacity === 0) return 0;
    return r.width * r.height;
  }

  function audible(v) { return !v.paused && !v.ended && !v.muted && v.volume > 0; }

  function pick() {
    // 1) 프레임 도우미가 알려 준 "소리 나는 영상이 있는 iframe"
    var marked = window.__homeTvPlayingFrame;
    if (marked && marked.isConnected && area(marked)) return marked;
    // 2) 이 문서에서 소리 내며 재생 중인 가장 큰 video
    var vids = document.querySelectorAll('video'), best = null, bestArea = 0;
    for (var i = 0; i < vids.length; i++) {
      var a = audible(vids[i]) ? area(vids[i]) : 0;
      if (a > bestArea) { best = vids[i]; bestArea = a; }
    }
    if (best) return best;
    // 모든 프레임에 도우미가 들어가 있는데도 못 찾았으면 엉뚱한 요소(광고·지도)를 키우지 않는다(앱이 __homeTvStrict 를 정함).
    if (window.__homeTvStrict) return null;
    return largest();
  }

  // 도우미가 없는 오래된 WebView 용: 화면의 30% 이상을 차지하는 가장 큰 영상·iframe
  function largest() {
    var best = null, bestScore = window.innerWidth * window.innerHeight * 0.3;
    var list = document.querySelectorAll('video, iframe, embed, object');
    for (var i = 0; i < list.length; i++) {
      var el = list[i], a = area(el);
      if (!a) continue;
      // 재생 중인 video 를 가장 먼저, 그다음 큰 플레이어 iframe
      var score = a * (el.tagName === 'VIDEO' && !el.paused ? 4 : 1);
      if (score > bestScore) { best = el; bestScore = score; }
    }
    return best;
  }

  function keep(el, css) {
    saved.push([el, el.getAttribute('style')]);
    el.style.cssText += ';' + css;
  }

  function on(selected) {
    if (target) return 'already';
    var el = selected || pick();
    if (!el) return 'none';
    target = el;
    keep(el, 'position:fixed !important;left:0 !important;top:0 !important;right:auto !important;bottom:auto !important;' +
      'width:100vw !important;height:100vh !important;max-width:none !important;max-height:none !important;' +
      'margin:0 !important;border:0 !important;z-index:2147483646 !important;background:#000 !important;transform:none !important');
    if (el.tagName === 'VIDEO') el.style.setProperty('object-fit', 'contain', 'important');
    // 위쪽 요소의 transform·overflow 가 fixed 위치를 가두지 않도록 푼다.
    for (var p = el.parentElement; p && p !== document.documentElement; p = p.parentElement) {
      var cs = getComputedStyle(p);
      if (cs.transform !== 'none' || cs.filter !== 'none' || cs.contain !== 'none' || cs.overflow !== 'visible' || cs.zIndex !== 'auto')
        keep(p, 'transform:none !important;filter:none !important;contain:none !important;overflow:visible !important;z-index:2147483646 !important');
    }
    keep(document.documentElement, 'overflow:hidden !important');
    if (document.body) keep(document.body, 'overflow:hidden !important');
    window.scrollTo(0, 0);
    return 'on';
  }

  function off() {
    for (var i = saved.length - 1; i >= 0; i--) {
      var el = saved[i][0], s = saved[i][1];
      if (s === null) el.removeAttribute('style'); else el.setAttribute('style', s);
    }
    saved = [];
    var had = !!target;
    target = null;
    return had ? 'off' : 'none';
  }

  // 커서 아래(또는 자동 이동으로 선택한) 플레이어만 확대한다.
  function playerAt(x, y, focused, allowPaused) {
    var el = focused && window.__tvnav ? window.__tvnav.current() : document.elementFromPoint(x * innerWidth, y * innerHeight);
    var px = x * innerWidth, py = y * innerHeight;
    if (focused && el) { var r = el.getBoundingClientRect(); px = r.left + r.width / 2; py = r.top + r.height / 2; }
    for (var parent = el; parent && parent !== document.body && parent !== document.documentElement; parent = parent.parentElement) {
      var list = /^(VIDEO|IFRAME)$/.test(parent.tagName) ? [parent] : parent.querySelectorAll('video,iframe');
      for (var i = 0; i < list.length; i++) {
        var v = list[i], rect = v.getBoundingClientRect();
        if (px < rect.left || px > rect.right || py < rect.top || py > rect.bottom || !area(v)) continue;
        if (!allowPaused && v.tagName === 'VIDEO' && (v.paused || v.ended)) continue;
        return v;
      }
    }
    return null;
  }

  function probeAt(x, y, focused) {
    var el = playerAt(x, y, focused, true);
    return el ? token(el) : 'none';
  }
  function onAt(x, y, focused, allowPaused, expected) {
    var el = playerAt(x, y, focused, allowPaused);
    if (!el || (expected && token(el) !== expected)) return 'none';
    return on(el);
  }
  function offIf(expected) { return target && token(target) === expected ? off() : 'none'; }

  window.__homeTvFs = { on: on, onAt: onAt, probeAt: probeAt, offIf: offIf, off: off, active: function () { return !!target; } };
})();
