package com.hometv.app;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 광고 차단 필터 목록(Adblock Plus / uBlock Origin 문법)의 일부를 해석한다. 대상: List-KR 같은 국내 목록.
 * - 요청 규칙: ||도메인^, ||도메인/경로*, |주소, /정규식/, 와일드카드(*), 구분자(^), 예외(@@), 옵션 $domain= $third-party $1p.
 * - 화면 규칙: ##선택자(전체), 도메인##선택자, 도메인#@#선택자(예외), 도메인#$#CSS(스타일 넣기).
 * - 지원하지 않는 것(건너뜀): 스크립트 주입(##+js), 텍스트 기반 선택자(:has-text 등), $removeparam·$csp·$replace 같은 옵션.
 * 읽기는 한 번 만들어 둔 뒤 바꾸지 않으므로 여러 스레드에서 동시에 읽어도 된다.
 */
final class FilterList {
    private static final Set<String> SKIP_OPTIONS = new HashSet<>(java.util.Arrays.asList(
            "removeparam", "csp", "replace", "redirect-rule", "permissions", "header", "urltransform", "uritransform",
            "cookie", "stealth", "jsonprune", "hls", "network", "app", "badfilter", "popup", "elemhide", "generichide",
            "specifichide", "ehide", "ghide", "shide", "content", "extension", "jsinject", "urlblock", "document", "doc"));
    private static final Set<String> SECOND_LEVEL = new HashSet<>(java.util.Arrays.asList(
            "co", "or", "go", "ne", "ac", "re", "pe", "hs", "ms", "es", "sc", "kg", "com", "net", "org", "edu", "gov", "mil"));
    private static final Pattern PROCEDURAL = Pattern.compile(
            ":(has-text|upward|remove|style|matches-css|matches-css-before|matches-css-after|xpath|min-text-length|"
                    + "watch-attr|others|matches-path|matches-attr|matches-media|matches-prop|contains|-abp-|if|if-not|nth-ancestor|"
                    + "remove-attr|remove-class|properties)");

    static final class Rule {
        final String token;        // 빠른 거르기용 글자(주소에 없으면 검사 생략)
        final Pattern regex;
        final String[] domains;    // 이 사이트들에서만(없으면 모든 사이트)
        final String[] notDomains; // 이 사이트들에서는 제외
        final int party;           // 0=상관없음, 1=같은 사이트 요청만, 3=다른 사이트 요청만
        final Pattern[] domainRegex; // $domain=/정규식/ (페이지 호스트에 맞으면 적용)

        Rule(String token, Pattern regex, String[] domains, String[] notDomains, int party, Pattern[] domainRegex) {
            this.token = token;
            this.regex = regex;
            this.domains = domains;
            this.notDomains = notDomains;
            this.party = party;
            this.domainRegex = domainRegex;
        }
    }

    final List<Rule> block = new ArrayList<>();
    final List<Rule> allow = new ArrayList<>();
    /** ||도메인^ 처럼 도메인 통째로 막는 규칙(옵션 없음). 하위 도메인 포함. */
    final Set<String> hosts = new HashSet<>();
    final List<String> genericHide = new ArrayList<>();
    final Map<String, List<String>> siteHide = new HashMap<>();
    final Map<String, Set<String>> siteHideExceptions = new HashMap<>();
    final Map<String, List<String>> siteCss = new HashMap<>();
    int skipped;

    static FilterList parse(Iterable<String> lines) {
        FilterList f = new FilterList();
        for (String raw : lines) f.add(raw);
        return f;
    }

    private void add(String raw) {
        String line = raw.trim();
        if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return;
        int cos = cosmeticIndex(line);
        if (cos >= 0) {
            addCosmetic(line, cos);
            return;
        }
        if (line.startsWith("#") && !line.startsWith("##")) return; // 주석 형식
        addNetwork(line);
    }

    // ---------- 화면(요소 숨김) 규칙 ----------

    private static int cosmeticIndex(String line) {
        // 정규식 요청 규칙(/.../) 안의 # 은 무시
        if (line.startsWith("/") && line.lastIndexOf('/') > 0 && !line.contains("##")) return -1;
        int i = line.indexOf('#');
        while (i >= 0) {
            String rest = line.substring(i);
            if (rest.startsWith("##") || rest.startsWith("#@#") || rest.startsWith("#$#") || rest.startsWith("#?#")
                    || rest.startsWith("#@$#") || rest.startsWith("#@?#") || rest.startsWith("#%#") || rest.startsWith("#+js")) {
                return i;
            }
            i = line.indexOf('#', i + 1);
        }
        return -1;
    }

    private void addCosmetic(String line, int at) {
        String domainsPart = line.substring(0, at);
        String rest = line.substring(at);
        boolean exception = rest.startsWith("#@#");
        String body;
        if (rest.startsWith("##+js") || rest.startsWith("#%#") || rest.startsWith("#?#") || rest.startsWith("#@?#")
                || rest.startsWith("#@$#")) {
            skipped++;
            return;
        } else if (rest.startsWith("#$#")) {
            body = rest.substring(3).trim();
            if (body.isEmpty() || domainsPart.isEmpty() || body.contains("</") || body.contains("@import")) {
                skipped++;
                return;
            }
            for (String d : splitDomains(domainsPart)) if (!d.startsWith("~")) listFor(siteCss, d).add(body);
            return;
        } else {
            body = rest.substring(exception ? 3 : 2).trim();
        }
        if (body.isEmpty() || body.startsWith("+js") || PROCEDURAL.matcher(body).find() || body.contains("{")) {
            skipped++;
            return;
        }
        if (exception) {
            for (String d : splitDomains(domainsPart)) {
                if (d.startsWith("~")) continue;
                siteHideExceptions.computeIfAbsent(d, k -> new HashSet<>()).add(body);
            }
            return;
        }
        if (domainsPart.isEmpty()) {
            genericHide.add(body);
            return;
        }
        boolean any = false;
        for (String d : splitDomains(domainsPart)) {
            if (d.startsWith("~")) continue;
            listFor(siteHide, d).add(body);
            any = true;
        }
        if (!any) genericHide.add(body); // "~a.com##x" 같은 전체 규칙(예외 사이트는 무시하고 전체로 둔다)
    }

    private static List<String> listFor(Map<String, List<String>> map, String key) {
        return map.computeIfAbsent(key, k -> new ArrayList<>());
    }

    private static List<String> splitDomains(String s) {
        List<String> out = new ArrayList<>();
        for (String d : s.split(",")) {
            d = d.trim().toLowerCase(Locale.ROOT);
            if (!d.isEmpty() && !d.startsWith("/")) out.add(d);
        }
        return out;
    }

    /** 이 페이지(호스트)에 넣을 CSS. 사이트 규칙 + 전체 규칙 − 예외. 선택자마다 따로 적어 하나가 틀려도 나머지는 동작한다. */
    String cssFor(String host) {
        if (host == null) host = "";
        host = host.toLowerCase(Locale.ROOT);
        Set<String> except = new HashSet<>();
        List<String> selectors = new ArrayList<>();
        List<String> raw = new ArrayList<>();
        for (String key : hostKeys(host)) {
            Set<String> ex = siteHideExceptions.get(key);
            if (ex != null) except.addAll(ex);
            List<String> s = siteHide.get(key);
            if (s != null) selectors.addAll(s);
            List<String> c = siteCss.get(key);
            if (c != null) raw.addAll(c);
        }
        StringBuilder sb = new StringBuilder();
        for (String sel : genericHide) if (!except.contains(sel)) sb.append(sel).append("{display:none !important}\n");
        for (String sel : selectors) if (!except.contains(sel)) sb.append(sel).append("{display:none !important}\n");
        for (String css : raw) sb.append(css).append("\n");
        return sb.toString();
    }

    /** a.b.example.com → [a.b.example.com, b.example.com, example.com, a.b.example.*, b.example.*, example.*] */
    static List<String> hostKeys(String host) {
        List<String> keys = new ArrayList<>();
        String h = host;
        while (true) {
            keys.add(h);
            int dot = h.lastIndexOf('.');
            if (dot > 0) keys.add(h.substring(0, dot) + ".*"); // 엔티티 규칙(example.* = 모든 최상위 도메인)
            int i = h.indexOf('.');
            if (i < 0) break;
            h = h.substring(i + 1);
            if (h.indexOf('.') < 0) {
                keys.add(h); // 최상위 하나 남음(규칙에 거의 없지만 허용)
                break;
            }
        }
        return keys;
    }

    // ---------- 요청 규칙 ----------

    private void addNetwork(String line) {
        boolean exception = line.startsWith("@@");
        if (exception) line = line.substring(2);
        String pattern = line, options = "";
        int dollar = optionsIndex(line);
        if (dollar >= 0) {
            pattern = line.substring(0, dollar);
            options = line.substring(dollar + 1);
        }
        List<String> doms = new ArrayList<>(), notDoms = new ArrayList<>();
        List<Pattern> domRegex = new ArrayList<>();
        int party = 0;
        if (!options.isEmpty()) {
            for (String opt : options.split(",")) {
                String o = opt.trim().toLowerCase(Locale.ROOT);
                String name = o.contains("=") ? o.substring(0, o.indexOf('=')) : o;
                if (name.startsWith("~")) name = name.substring(1);
                if (SKIP_OPTIONS.contains(name)) {
                    skipped++;
                    return;
                }
                if (name.equals("domain") || name.equals("from")) {
                    for (String d : opt.substring(opt.indexOf('=') + 1).split("\\|")) {
                        d = d.trim().toLowerCase(Locale.ROOT);
                        if (d.length() > 2 && d.startsWith("/") && d.endsWith("/")) {
                            try {
                                domRegex.add(Pattern.compile(d.substring(1, d.length() - 1), Pattern.CASE_INSENSITIVE));
                            } catch (Exception e) {
                                // 해석 못 하는 정규식은 건너뜀
                            }
                            continue;
                        }
                        if (d.startsWith("~")) notDoms.add(d.substring(1));
                        else if (!d.isEmpty()) doms.add(d);
                    }
                    if (doms.isEmpty() && notDoms.isEmpty() && domRegex.isEmpty()) {
                        skipped++;
                        return;
                    }
                } else if (o.equals("third-party") || o.equals("3p")) party = 3;
                else if (o.equals("~third-party") || o.equals("first-party") || o.equals("1p")) party = 1;
                // 그 밖의 옵션(script, image, important, redirect= 등)은 무시하고 막는 쪽으로 둔다
            }
        }
        if (pattern.isEmpty() || pattern.equals("*")) {
            skipped++;
            return;
        }
        // 가장 흔한 형태: ||도메인^ (옵션 없음) → 도메인 집합
        if (!exception && doms.isEmpty() && notDoms.isEmpty() && domRegex.isEmpty() && party == 0) {
            String h = plainHost(pattern);
            if (h != null) {
                hosts.add(h);
                return;
            }
        }
        Pattern re;
        String token;
        try {
            if (pattern.length() > 2 && pattern.startsWith("/") && pattern.endsWith("/")) {
                re = Pattern.compile(pattern.substring(1, pattern.length() - 1), Pattern.CASE_INSENSITIVE);
                token = "";
            } else {
                re = Pattern.compile(toRegex(pattern), Pattern.CASE_INSENSITIVE);
                token = longestLiteral(pattern);
            }
        } catch (Exception e) {
            skipped++;
            return;
        }
        Rule r = new Rule(token.toLowerCase(Locale.ROOT), re, doms.toArray(new String[0]), notDoms.toArray(new String[0]), party,
                domRegex.toArray(new Pattern[0]));
        (exception ? allow : block).add(r);
    }

    private static int optionsIndex(String line) {
        if (line.startsWith("/")) {
            // /정규식/$옵션 : 정규식이 끝나는 "/$" (앞이 \ 가 아닌 것)을 찾는다. 옵션 안에 또 정규식이 있을 수 있다.
            for (int i = 1; i + 1 < line.length(); i++) {
                if (line.charAt(i) == '/' && line.charAt(i + 1) == '$' && line.charAt(i - 1) != '\\') return i + 1;
            }
            return -1;
        }
        return line.lastIndexOf('$');
    }

    private static String plainHost(String p) {
        if (!p.startsWith("||")) return null;
        String h = p.substring(2);
        if (h.endsWith("^")) h = h.substring(0, h.length() - 1);
        else if (h.endsWith("^|")) h = h.substring(0, h.length() - 2);
        if (h.isEmpty() || !h.matches("[a-z0-9.-]+") || h.indexOf('.') < 0) return null;
        return h.toLowerCase(Locale.ROOT);
    }

    static String toRegex(String p) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        if (p.startsWith("||")) {
            sb.append("^[a-z][a-z0-9+.-]*://([^/?#]*\\.)?");
            i = 2;
        } else if (p.startsWith("|")) {
            sb.append("^");
            i = 1;
        }
        boolean endAnchor = p.endsWith("|") && p.length() > i;
        int end = endAnchor ? p.length() - 1 : p.length();
        for (; i < end; i++) {
            char c = p.charAt(i);
            if (c == '*') sb.append(".*");
            else if (c == '^') sb.append("(?:[^\\w\\-.%]|$)");
            else if ("\\.+?()[]{}$|".indexOf(c) >= 0) sb.append('\\').append(c);
            else sb.append(c);
        }
        if (endAnchor) sb.append('$');
        return sb.toString();
    }

    private static String longestLiteral(String p) {
        String best = "";
        for (String part : p.replace("||", "").split("[*^|]")) if (part.length() > best.length()) best = part;
        return best;
    }

    /** 이 요청을 막을지. url=요청 주소, host=요청 호스트, page=페이지(맨 위 문서) 호스트. */
    boolean blocks(String url, String host, String page) {
        String u = url.toLowerCase(Locale.ROOT);
        Rule hit = null;
        for (Rule r : block) {
            if (matches(r, u, url, host, page)) {
                hit = r;
                break;
            }
        }
        if (hit == null) return false;
        for (Rule r : allow) if (matches(r, u, url, host, page)) return false;
        return true;
    }

    boolean allowed(String url, String host, String page) {
        String u = url.toLowerCase(Locale.ROOT);
        for (Rule r : allow) if (matches(r, u, url, host, page)) return true;
        return false;
    }

    private static boolean matches(Rule r, String lower, String url, String host, String page) {
        if (!r.token.isEmpty() && !lower.contains(r.token)) return false;
        if (r.party != 0 && page != null && host != null) {
            boolean third = !site(host).equals(site(page));
            if (r.party == 3 && !third) return false;
            if (r.party == 1 && third) return false;
        }
        if (r.domains.length > 0 || r.domainRegex.length > 0) {
            boolean on = page != null && r.domains.length > 0 && onAny(page, r.domains);
            if (!on && page != null) for (Pattern p : r.domainRegex) if (p.matcher(page).find()) { on = true; break; }
            if (!on) return false;
        }
        if (r.notDomains.length > 0 && page != null && onAny(page, r.notDomains)) return false;
        return r.regex.matcher(url).find();
    }

    private static boolean onAny(String page, String[] domains) {
        List<String> keys = hostKeys(page.toLowerCase(Locale.ROOT));
        for (String d : domains) if (keys.contains(d)) return true;
        return false;
    }

    /** 대략적인 "사이트" (등록 도메인): example.co.kr, example.com */
    static String site(String host) {
        if (host == null) return "";
        String h = host.toLowerCase(Locale.ROOT);
        String[] p = h.split("\\.");
        if (p.length <= 2) return h;
        // co.kr, or.kr, com.au 처럼 국가 도메인 아래 2단계 구분이 있으면 세 칸을 쓴다.
        boolean cc = p[p.length - 1].length() == 2 && SECOND_LEVEL.contains(p[p.length - 2]);
        int n = cc ? 3 : 2;
        StringBuilder sb = new StringBuilder();
        for (int i = p.length - n; i < p.length; i++) {
            if (sb.length() > 0) sb.append('.');
            sb.append(p[i]);
        }
        return sb.toString();
    }
}
