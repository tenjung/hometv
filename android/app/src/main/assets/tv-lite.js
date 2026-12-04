/* TV only. Keep external player sizing/transform and JavaScript intact. */
(function () {
  if (window.__homeTvLite) return;
  window.__homeTvLite = true;
  function install() {
    if (!document.documentElement) return false;
    document.documentElement.classList.add('hometv-lite');
    if (document.getElementById('hometv-lite-css')) return true;
    var style = document.createElement('style');
    style.id = 'hometv-lite-css';
    style.textContent = 'html,html *,html *::before,html *::after{animation:none!important;transition:none!important;scroll-behavior:auto!important;backdrop-filter:none!important;-webkit-backdrop-filter:none!important;box-shadow:none!important}';
    (document.head || document.documentElement).appendChild(style);
    return true;
  }
  if (!install()) {
    var observer = new MutationObserver(function () { if (install()) observer.disconnect(); });
    observer.observe(document, { childList: true, subtree: true });
  }
})();
