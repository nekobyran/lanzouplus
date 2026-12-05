package cc.nkbr.lanzouplus;

import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/** A read-only record of sites that a user-visible page has actually verified. */
final class WafVerificationGate {
  private static final ConcurrentHashMap<String, Long> VERIFIED_AT = new ConcurrentHashMap<>();
  private static final long VERIFIED_TTL_MS = 40L * 60L * 1000L;

  private WafVerificationGate() {}

  static boolean isLanzouUrl(String raw) {
    try {
      URL url = new URL(raw == null ? "" : raw.trim());
      return LanzouCore.LANZOU_HOST.matcher(LanzouCore.completeLanzouHostAlias(url.getHost())).matches();
    } catch (Exception ignored) {
      return false;
    }
  }

  static String siteKey(String raw) {
    try {
      URL url = new URL(raw == null ? "" : raw.trim());
      String host = LanzouCore.completeLanzouHostAlias(url.getHost());
      if (host.isEmpty() || !LanzouCore.LANZOU_HOST.matcher(host).matches()) return "";
      return LanzouCore.lanzouSiteCookieKey(host).toLowerCase(Locale.ROOT);
    } catch (Exception ignored) {
      return "";
    }
  }

  static boolean recentlyVerified(String raw) {
    String key = siteKey(raw);
    if (key.isEmpty()) return false;
    return recentKey(key);
  }

  private static boolean recentKey(String key) {
    Long at = VERIFIED_AT.get(key);
    if (at == null) return false;
    if (System.currentTimeMillis() - at <= VERIFIED_TTL_MS) return true;
    VERIFIED_AT.remove(key, at);
    return false;
  }

  static void rememberVerified(String raw) {
    String key = siteKey(raw);
    if (key.isEmpty()) return;
    VERIFIED_AT.put(key, System.currentTimeMillis());
  }

  /** No network worker may create a WebView; only the foreground verification page may do that. */
  static boolean ensureVerified(String raw, long deadline) {
    return recentlyVerified(raw);
  }
}
