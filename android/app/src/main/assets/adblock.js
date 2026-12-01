/* 집TV 브라우저 광고 가리기(모든 프레임, 페이지 시작 때). 광고 서버 요청은 앱이 먼저 막고,
 * 여기서는 흔한 광고 자리(빈 틀·배너 칸)를 숨긴다. 앱 메뉴에서 광고 차단을 끄면 아무것도 하지 않는다. */
(function () {
  if (window.__homeTvAds) return;
  window.__homeTvAds = true;
  var native = window.HomeTVNative;
  try { if (!native || !native.adblockOn || !native.adblockOn()) return; } catch (e) { return; }
  var SEL = [
    'ins.adsbygoogle', '.adsbygoogle', '[id^="google_ads_"]', '[id^="div-gpt-ad"]', '[data-ad-slot]', '[data-ad-client]',
    'iframe[src*="doubleclick.net"]', 'iframe[src*="googlesyndication.com"]', 'iframe[src*="/ads/"]', 'iframe[id^="google_ads"]',
    'iframe[src*="adnxs.com"]', 'iframe[src*="exoclick"]', 'iframe[src*="mgid.com"]', 'iframe[src*="taboola.com"]',
    '.ad-banner', '.ad_banner', '.adBanner', '.banner-ad', '.ad-container', '.ads-container', '.ad-wrapper', '.ad-slot',
    '.adsbox', '.adbox', '#ad-banner', '#adBanner', '[id^="taboola-"]', '.trc_rbox_container', '.OUTBRAIN', '[id^="mgid_"]',
    'div[id*="ScriptRoot"]', 'a[href*="doubleclick.net"]', 'a[href*="//ad."]'
  ];
  var css = SEL.join(',') + '{display:none !important;visibility:hidden !important;height:0 !important;min-height:0 !important}';
  function add() {
    if (document.getElementById('hometv-ads-css') || !document.documentElement) return false;
    var s = document.createElement('style');
    s.id = 'hometv-ads-css';
    s.textContent = css;
    (document.head || document.documentElement).appendChild(s);
    return true;
  }
  if (!add()) document.addEventListener('DOMContentLoaded', add);
})();
