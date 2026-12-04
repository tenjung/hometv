// Only these user-supplied directories use numbered domains.
function directory(value) {
  try {
    const url = new URL(value);
    if (url.protocol !== 'https:' || url.username || url.password || url.port) return null;
    const match = /^(yugiyu|wdwd)([1-9]\d*)\.com$/.exec(url.hostname);
    if (!match || !Number.isSafeInteger(Number(match[2]))) return null;
    return {url, prefix:match[1], number:Number(match[2])};
  } catch { return null; }
}
export function nextDramaUrl(value) {
  const current = directory(value);
  if (!current || !Number.isSafeInteger(current.number + 1)) return null;
  current.url.hostname = `${current.prefix}${current.number + 1}.com`;
  return current.url.href;
}
export function savedDramaUrl(base, saved) {
  const original = directory(base), candidate = directory(saved);
  return original && candidate && original.prefix === candidate.prefix && candidate.number >= original.number && original.url.pathname === candidate.url.pathname && original.url.search === candidate.url.search && original.url.hash === candidate.url.hash ? candidate.url.href : base;
}
