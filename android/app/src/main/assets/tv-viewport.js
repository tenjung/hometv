// Top-level external TV pages use a 1280 CSS pixel canvas, fitted to the screen.
// The Java wrapper excludes HomeTV and player iframes.
(function () {
  if (window.__homeTvViewport) return;
  window.__homeTvViewport = true;
  function fit() {
    if (!document.head) return;
    var metas = document.head.querySelectorAll('meta[name="viewport" i]');
    if (!metas.length) {
      var meta = document.createElement('meta');
      meta.name = 'viewport';
      document.head.appendChild(meta);
      metas = [meta];
    }
    var content = 'width=1280, initial-scale=' + (screen.width / 1280);
    for (var i = 0; i < metas.length; i++) {
      if (metas[i].getAttribute('content') !== content) metas[i].setAttribute('content', content);
    }
  }
  var observer = new MutationObserver(fit);
  // Observe parsing until head exists, then only viewport changes inside head.
  var waiting = new MutationObserver(function () {
    if (!document.head) return;
    waiting.disconnect();
    observer.observe(document.head, {childList:true, subtree:true, attributes:true, attributeFilter:['content','name']});
    fit();
  });
  if (document.head) {
    observer.observe(document.head, {childList:true, subtree:true, attributes:true, attributeFilter:['content','name']});
    fit();
  } else waiting.observe(document, {childList:true, subtree:true});
})();
