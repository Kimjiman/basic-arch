package com.basicarch.base.utils;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class NetworkUtils {

    private static final List<String> IP_HEADERS = Arrays.asList(
            "X-Forwarded-For",
            "Proxy-Client-IP",
            "WL-Proxy-Client-IP",
            "X-Real-IP"
    );

    private static final int MAX_BROWSER_INFO_LENGTH = 200;
    private static final String UNKNOWN_BROWSER_INFO = "기타";
    private static final String VERSION_EXPRESSION = "([0-9]+(?:\\.[0-9]+){0,4})";
    private static final Pattern CHROME_VERSION_PATTERN = browserPattern("\\bChrome/" + VERSION_EXPRESSION);
    // 브라우저 이름 → 버전 패턴. 위에서부터 먼저 맞는 것을 쓴다 (Chrome 토큰을 함께 가진 파생 브라우저가 앞).
    private static final List<Map.Entry<String, Pattern>> BROWSER_PATTERNS = List.of(
            browser("Edge", "\\b(?:EdgA|EdgiOS|Edg)/" + VERSION_EXPRESSION),
            browser("Opera", "\\bOpera/.*\\bVersion/" + VERSION_EXPRESSION),
            browser("Opera", "\\b(?:OPR|Opera Mini|Opera Mobi)/" + VERSION_EXPRESSION),
            browser("Samsung Internet", "\\bSamsungBrowser/" + VERSION_EXPRESSION),
            browser("Whale", "\\bWhale/" + VERSION_EXPRESSION),
            browser("Vivaldi", "\\bVivaldi/" + VERSION_EXPRESSION),
            browser("Yandex Browser", "\\bYaBrowser/" + VERSION_EXPRESSION),
            browser("DuckDuckGo", "\\bDuckDuckGo/" + VERSION_EXPRESSION),
            browser("Chrome", "\\b(?:Chrome|CriOS)/" + VERSION_EXPRESSION),
            browser("Firefox", "\\b(?:Firefox|FxiOS)/" + VERSION_EXPRESSION),
            browser("Safari", "\\bVersion/" + VERSION_EXPRESSION + ".*\\bSafari/"),
            browser("Internet Explorer", "\\bMSIE\\s+" + VERSION_EXPRESSION),
            browser("Internet Explorer", "\\bTrident/.*\\brv:" + VERSION_EXPRESSION)
    );

    public static HttpServletRequest getRequest() {
        ServletRequestAttributes attr = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        return attr.getRequest();
    }

    public static String getUserAgent(HttpServletRequest request) {
        return request.getHeader("User-Agent");
    }

    public static String getBrowser(HttpServletRequest request) {
        String userAgent = getUserAgent(request);
        String browser = "unknown";

        if (userAgent != null) {
            if (userAgent.contains("Edg")) { // Microsoft Edge (Chromium)
                browser = "Microsoft Edge";
            } else if (userAgent.contains("OPR")) { // Opera (Chrome 토큰도 함께 있어 Chrome보다 먼저 본다)
                browser = "Opera";
            } else if (userAgent.contains("Chrome")) { // Chrome
                browser = "Google Chrome";
            } else if (userAgent.contains("Firefox")) { // Firefox
                browser = "Mozilla Firefox";
            } else if (userAgent.contains("Safari")) { // Safari
                browser = "Apple Safari";
            } else if (userAgent.contains("Trident/7.0")) { // Internet Explorer 11
                browser = "Internet Explorer";
            } else if (userAgent.contains("MSIE")) { // Internet Explorer 10 이하
                browser = "Internet Explorer Old";
            }
        }
        return browser.toLowerCase();
    }

    /**
     * User-Agent에서 브라우저 이름과 버전을 "Chrome(151.0.0.0)" 형식으로 뽑는다. 알 수 없으면 "기타".
     */
    public static String getBrowserInfo(HttpServletRequest request) {
        return getBrowserInfo(getUserAgent(request));
    }

    /**
     * User-Agent 문자열에서 브라우저 이름과 버전을 뽑는다. 저장된 UA 원문을 풀 때 쓴다.
     */
    public static String getBrowserInfo(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return UNKNOWN_BROWSER_INFO;
        }

        String normalizedUserAgent = userAgent.trim();
        if (normalizedUserAgent.toLowerCase(Locale.ROOT).contains("; wv)")) {
            String webViewVersion = findVersion(CHROME_VERSION_PATTERN, normalizedUserAgent);
            return webViewVersion == null ? UNKNOWN_BROWSER_INFO : formatBrowserInfo("WebView", webViewVersion);
        }

        return BROWSER_PATTERNS.stream()
                .filter(entry -> findVersion(entry.getValue(), normalizedUserAgent) != null)
                .findFirst()
                .map(entry -> formatBrowserInfo(entry.getKey(), findVersion(entry.getValue(), normalizedUserAgent)))
                .orElse(UNKNOWN_BROWSER_INFO);
    }

    public static String getIpAddress(HttpServletRequest request) {
        for (String header : IP_HEADERS) {
            String ipAddress = request.getHeader(header);
            if (ipAddress != null && !ipAddress.isBlank() && !"unknown".equalsIgnoreCase(ipAddress.trim())) {
                return ipAddress.split(",")[0].trim();
            }
        }

        String remoteAddr = request.getRemoteAddr();
        if (remoteAddr == null) {
            return null;
        }
        int percentIndex = remoteAddr.indexOf('%');
        if (percentIndex != -1) {
            return remoteAddr.substring(0, percentIndex);
        }
        return remoteAddr;
    }

    /**
     * 클라이언트 IP를 구하고, IPv6 루프백은 127.0.0.1로, IPv4 매핑 주소(::ffff:)는 IPv4로 바꿔 돌려준다.
     */
    public static String getClientIp(HttpServletRequest request) {
        return normalizeClientIp(getIpAddress(request));
    }

    public static String getOs(HttpServletRequest request) {
        return getOs(getUserAgent(request));
    }

    public static String getOs(String userAgent) {
        String os = "unknown";

        if (userAgent != null) {
            userAgent = userAgent.toLowerCase();
            if (userAgent.contains("windows")) {
                os = "Windows";
            } else if (userAgent.contains("android")) { // Android에는 linux 토큰도 있어 Linux보다 먼저 본다
                os = "Android";
            } else if (userAgent.contains("iphone") || userAgent.contains("ipad") || userAgent.contains("ipod")) { // iOS에는 mac os 토큰도 있어 Mac보다 먼저 본다
                os = "IOS";
            } else if (userAgent.contains("macintosh") || userAgent.contains("mac os")) {
                os = "Mac OS";
            } else if (userAgent.contains("linux")) {
                os = "Linux";
            }
        }
        return os;
    }

    public static String getDevice(HttpServletRequest request) {
        return getDevice(getUserAgent(request));
    }

    public static String getDevice(String userAgent) {
        String device = "unknown";

        if (userAgent != null) {
            userAgent = userAgent.toLowerCase();
            // iPad UA에도 mobile 토큰이 있고, Android 태블릿은 mobile 토큰이 없어 Mobile보다 먼저 본다
            if (userAgent.contains("ipad") || userAgent.contains("tablet")
                    || (userAgent.contains("android") && !userAgent.contains("mobile"))) {
                device = "Tablet";
            } else if (userAgent.contains("mobile")) {
                device = "Mobile";
            } else {
                device = "Desktop";
            }
        }
        return device;
    }

    public static String getFullDomain() {
        return getScheme() + "://" + getServerName() + ":" + getServerPort();
    }

    public static String getScheme() {
        return getRequest().getScheme();
    }

    public static String getServerName() {
        return getRequest().getServerName();
    }

    public static int getServerPort() {
        return getRequest().getServerPort();
    }

    public static String getDomain(HttpServletRequest request) {
        String requestUrl = request.getRequestURL().toString();
        String requestUri = request.getRequestURI();
        return requestUrl.endsWith(requestUri)
                ? requestUrl.substring(0, requestUrl.length() - requestUri.length())
                : requestUrl;
    }

    public static String getReferer(HttpServletRequest request) {
        String refererHeader = request.getHeader("Referer");
        return refererHeader != null ? refererHeader.split("\\?")[0] : null;
    }

    public static boolean passReferer(HttpServletRequest request, String... refererArr) {
        if (request == null || refererArr == null || refererArr.length == 0) {
            return false;
        }

        String referer = getReferer(request);
        if (referer == null) {
            return false;
        }

        String domain = getDomain(request);

        return Stream.of(refererArr)
                .map(path -> domain + path)
                .anyMatch(referer::equals);
    }

    private static String normalizeClientIp(String ip) {
        if (ip == null) {
            return null;
        }

        String normalizedIp = ip.trim();

        if ("::1".equals(normalizedIp) || "0:0:0:0:0:0:0:1".equals(normalizedIp)) {
            return "127.0.0.1";
        }

        String compressedMappedPrefix = "::ffff:";
        String expandedMappedPrefix = "0:0:0:0:0:ffff:";
        String lowerCaseIp = normalizedIp.toLowerCase(Locale.ROOT);

        if (lowerCaseIp.startsWith(compressedMappedPrefix)) {
            return normalizedIp.substring(compressedMappedPrefix.length());
        }

        if (lowerCaseIp.startsWith(expandedMappedPrefix)) {
            return normalizedIp.substring(expandedMappedPrefix.length());
        }

        return normalizedIp;
    }

    private static Map.Entry<String, Pattern> browser(String name, String expression) {
        return Map.entry(name, browserPattern(expression));
    }

    private static Pattern browserPattern(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE);
    }

    private static String findVersion(Pattern pattern, String userAgent) {
        Matcher matcher = pattern.matcher(userAgent);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static String formatBrowserInfo(String browserName, String version) {
        String browserInfo = browserName + "(" + version + ")";
        return browserInfo.length() <= MAX_BROWSER_INFO_LENGTH
                ? browserInfo
                : browserInfo.substring(0, MAX_BROWSER_INFO_LENGTH);
    }
}
