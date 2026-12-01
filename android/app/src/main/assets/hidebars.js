/* 집TV 브라우저 프레임 도우미. 모든 프레임(다른 사이트 플레이어 iframe 포함)에 페이지 시작 때 들어간다.
 * 1) 소리 나는 영상 재생 여부를 앱에 알린다(HomeTVNative.media). 다른 앱 소리·음소거 광고에는 반응하지 않는다.
 * 2) 재생 중인 프레임을 부모 문서에 알려, 자동 전체화면이 그 iframe 을 고르게 한다(window.__homeTvPlayingFrame).
 * 3) 전체화면 중 입력이 없으면 사이트 플레이어의 조작 막대를 잠깐 투명하게 한다(__homeTvBars, 안쪽 프레임에도 전달). */
(function () {
  if (window.__homeTvBars) return;
  var native = window.HomeTVNative;
  var frameId = Math.random().toString(36).slice(2) + Date.now().toString(36);

  // ---- 조작 막대 숨김 ----
  var SPECIFIC = [
    '.plyr__controls', '.vjs-control-bar', '.jw-controlbar', '.jw-controls-backdrop', '.art-bottom', '.art-mask',
    '.dplayer-controller', '.dplayer-controller-mask', '.ytp-chrome-bottom', '.ytp-gradient-bottom', '.ytp-chrome-top',
    '.ytp-gradient-top', '.xgplayer-controls', '.prism-controlbar', '.fp-ui', '.mejs__controls', '.shaka-controls-container',
    '.bmpui-ui-controlbar', '.clappr-media-control', '.media-control'
  ];
  // 이름만 보고 고르는 막대: 영상·플레이어 틀을 통째로 숨기지 않도록 video·iframe 을 품은 요소는 뺀다(:has 미지원이면 이 규칙만 무시됨).
  var GENERIC = ['[class*="control-bar"]', '[class*="controlbar"]', '[class*="ControlBar"]', '[class*="controls"]',
    '[class*="Controls"]', '[class*="progress-bar"]', '[class*="ProgressBar"]'].map(function (s) {
    return s + ':not(video):not(iframe):not(:has(video)):not(:has(iframe))';
  });
  var HIDE = '{opacity:0 !important;pointer-events:none !important;transition:opacity .25s !important}';
  function rule(list) { return list.map(function (s) { return 'html.hometv-idle ' + s; }).join(',') + HIDE; }
  var css = rule(SPECIFIC) + '\n' + rule(GENERIC) + '\n' +
    'html.hometv-idle video::-webkit-media-controls-enclosure,html.hometv-idle video::-webkit-media-controls-panel{display:none !important}\n' +
    'html.hometv-idle,html.hometv-idle *{cursor:none !important}';

  function style() {
    if (document.getElementById('hometv-idle-css') || !document.documentElement) return;
    var s = document.createElement('style');
    s.id = 'hometv-idle-css';
    s.textContent = css;
    (document.head || document.documentElement).appendChild(s);
  }

  function setBars(on) {
    if (!document.documentElement) return;
    style();
    document.documentElement.classList.toggle('hometv-idle', !!on);
    for (var i = 0; i < window.frames.length; i++) {
      try { window.frames[i].postMessage({ homeTvIdle: !!on }, '*'); } catch (e) {}
    }
  }

  // ---- 재생 감지 ----
  var playing = [];
  var reported = false;
  function audible(v) { return v.tagName === 'VIDEO' && v.isConnected && !v.paused && !v.ended && !v.muted && v.volume > 0; }
  function onMedia(e) {
    var v = e.target;
    if (!v || v.tagName !== 'VIDEO') return;
    playing = playing.filter(function (x) { return x !== v && audible(x); });
    if (audible(v)) playing.push(v);
    var now = playing.length > 0;
    if (now === reported) return;
    reported = now;
    if (native && native.media) { try { native.media(frameId, now); } catch (err) {} }
    if (now && window.parent !== window) { try { window.parent.postMessage({ homeTvPlaying: true }, '*'); } catch (err) {} }
  }
  ['playing', 'play', 'pause', 'ended', 'emptied', 'volumechange'].forEach(function (t) {
    document.addEventListener(t, onMedia, true);
  });
  window.addEventListener('pagehide', function () {
    if (reported && native && native.media) { try { native.media(frameId, false); } catch (err) {} }
    reported = false;
  });

  window.addEventListener('message', function (e) {
    var d = e.data;
    if (!d) return;
    if (typeof d.homeTvIdle === 'boolean') { setBars(d.homeTvIdle); return; }
    if (d.homeTvPlaying === true) {
      // 어느 iframe 에서 왔는지 찾아 기억하고, 한 단계씩 위로 전달한다.
      var list = document.querySelectorAll('iframe,frame');
      for (var i = 0; i < list.length; i++) {
        if (list[i].contentWindow === e.source) { window.__homeTvPlayingFrame = list[i]; break; }
      }
      if (window.parent !== window) { try { window.parent.postMessage({ homeTvPlaying: true }, '*'); } catch (err) {} }
    }
  });

  window.__homeTvBars = setBars;
})();
