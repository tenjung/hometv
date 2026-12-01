/* 집TV 브라우저: 전체화면으로 영상을 보는 동안 리모컨 입력이 없으면 사이트 플레이어의 조작 막대(재생 줄·버튼)를 숨긴다.
 * 모든 프레임(다른 사이트 플레이어 iframe 포함)에 페이지 시작 때 들어간다. 앱이 맨 위 프레임의 __homeTvBars(true/false)를
 * 부르면 postMessage 로 안쪽 프레임에도 전달한다. 막대를 지우지 않고 잠깐 투명하게만 한다(키를 누르면 바로 다시 보임). */
(function () {
  if (window.__homeTvBars) return;
  var SEL = [
    '.plyr__controls', '.vjs-control-bar', '.jw-controlbar', '.jw-controls-backdrop', '.art-bottom', '.art-mask',
    '.dplayer-controller', '.dplayer-controller-mask', '.ytp-chrome-bottom', '.ytp-gradient-bottom', '.ytp-chrome-top',
    '.ytp-gradient-top', '.xgplayer-controls', '.prism-controlbar', '.fp-ui', '.mejs__controls', '.shaka-controls-container',
    '.bmpui-ui-controlbar', '.clappr-media-control', '.media-control', '[class*="control-bar"]', '[class*="controlbar"]',
    '[class*="ControlBar"]', '[class*="controls"]', '[class*="Controls"]', '[class*="progress-bar"]', '[class*="ProgressBar"]'
  ];
  var hide = SEL.map(function (s) { return 'html.hometv-idle ' + s; }).join(',');
  var css = hide + '{opacity:0 !important;pointer-events:none !important;transition:opacity .25s !important}' +
    'html.hometv-idle video::-webkit-media-controls-enclosure,html.hometv-idle video::-webkit-media-controls-panel{display:none !important}' +
    'html.hometv-idle,html.hometv-idle *{cursor:none !important}';

  function style() {
    if (document.getElementById('hometv-idle-css')) return;
    var s = document.createElement('style');
    s.id = 'hometv-idle-css';
    s.textContent = css;
    (document.head || document.documentElement).appendChild(s);
  }

  function set(on) {
    if (!document.documentElement) return;
    style();
    document.documentElement.classList.toggle('hometv-idle', !!on);
    for (var i = 0; i < window.frames.length; i++) {
      try { window.frames[i].postMessage({ homeTvIdle: !!on }, '*'); } catch (e) {}
    }
  }

  window.addEventListener('message', function (e) {
    if (e.data && typeof e.data.homeTvIdle === 'boolean') set(e.data.homeTvIdle);
  });
  window.__homeTvBars = set;
})();
