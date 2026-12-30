package dev.apkjadx.core;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Opt-in HTTPS update checker against GitHub Releases.
 * Never transmits user/project data and never auto-installs unverified binaries.
 */
public final class UpdateChecker {
    public static final String RELEASES_API = "https://api.github.com/repos/andreiminca/ApkSpy/releases";
    private static final int MAX_RESPONSE_BYTES = 262_144; // 256 KB cap
    private static final Pattern TAG_PAT = Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern URL_PAT = Pattern.compile("\"html_url\"\\s*:\\s*\"(https://github\\.com/andreiminca/ApkSpy/releases/tag/[^\"]+)\"");
    private static final Pattern PRE_PAT = Pattern.compile("\"prerelease\"\\s*:\\s*(true|false)");

    public record UpdateInfo(boolean updateAvailable, String currentVersion, String latestTag, String releaseUrl, boolean prerelease) {}

    private UpdateChecker() {}

    public static UpdateInfo checkOptIn(String currentVersion, boolean includePrerelease) throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(RELEASES_API + "?per_page=5"))
                .timeout(Duration.ofSeconds(8))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ApkSpy-UpdateChecker")
                .GET()
                .build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() == 403 || resp.statusCode() == 429) {
            throw new IllegalStateException("GitHub API rate limit reached (HTTP " + resp.statusCode() + "). Try again later.");
        }
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("GitHub Releases API returned HTTP " + resp.statusCode());
        }
        String body = resp.body();
        if (body != null && body.length() > MAX_RESPONSE_BYTES) {
            body = body.substring(0, MAX_RESPONSE_BYTES);
        }
        return parseReleasesJson(body == null ? "" : body, currentVersion, includePrerelease);
    }

    static UpdateInfo parseReleasesJson(String json, String currentVersion, boolean includePrerelease) {
        Matcher tm = TAG_PAT.matcher(json);
        Matcher um = URL_PAT.matcher(json);
        Matcher pm = PRE_PAT.matcher(json);
        while (tm.find()) {
            String tag = tm.group(1);
            String url = um.find() ? um.group(1) : "https://github.com/andreiminca/ApkSpy/releases";
            boolean pre = pm.find() && Boolean.parseBoolean(pm.group(1));
            if (pre && !includePrerelease) continue;
            boolean newer = compareVersions(tag, currentVersion) > 0;
            return new UpdateInfo(newer, currentVersion, tag, url, pre);
        }
        return new UpdateInfo(false, currentVersion, currentVersion, "https://github.com/andreiminca/ApkSpy/releases", false);
    }

    public static int compareVersions(String a, String b) {
        int[] va = parseParts(a);
        int[] vb = parseParts(b);
        for (int i = 0; i < 3; i++) {
            if (va[i] != vb[i]) return Integer.compare(va[i], vb[i]);
        }
        boolean aPre = a != null && a.contains("-");
        boolean bPre = b != null && b.contains("-");
        if (aPre == bPre) return 0;
        return aPre ? -1 : 1; // stable > prerelease for same major.minor.patch
    }

    private static int[] parseParts(String v) {
        int[] out = new int[3];
        if (v == null) return out;
        String clean = v.trim().replaceFirst("^[vV]", "").split("-", 2)[0];
        String[] parts = clean.split("\\.");
        for (int i = 0; i < Math.min(3, parts.length); i++) {
            try { out[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", "")); } catch (NumberFormatException ignored) {}
        }
        return out;
    }
}
