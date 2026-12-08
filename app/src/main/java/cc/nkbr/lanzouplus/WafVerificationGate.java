package cc.nkbr.lanzouplus;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;

import java.net.URL;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Shared record of sites that actually passed a WAF challenge, plus a single automatic
 * verification transaction per site.
 *
 * <p>Verification cookies already live in {@link LanzouCore}; this gate adds the proof that the
 * whole page became usable, and keeps that proof across process restarts. A failed foreground
 * (manual) attempt must never erase an earlier successful one, so successes are only added here.</p>
 */
final class WafVerificationGate {
  private static final String PREFS = "verification-v1";
  private static final String VERIFIED_PREFIX = "verified:";
  private static final long VERIFIED_TTL_MS = 40L * 60L * 1000L;
  private static final long ATTEMPT_COOLDOWN_MS = 3L * 60L * 1000L;
  private static final ConcurrentHashMap<String, Long> VERIFIED_AT = new ConcurrentHashMap<>();
  private static final ConcurrentHashMap<String, Long> ATTEMPTED_AT = new ConcurrentHashMap<>();
  private static final ReentrantLock AUTO_LOCK = new ReentrantLock();
  private static volatile String AUTO_SITE = "";
  private static volatile boolean loaded;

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

  private static void ensureLoaded() {
    if (loaded) return;
    synchronized (WafVerificationGate.class) {
      if (loaded) return;
      Context context = LanzouCore.appContext;
      if (context == null) return;
      loaded = true;
      try {
        SharedPreferences preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
          String key = entry.getKey();
          if (key == null || !key.startsWith(VERIFIED_PREFIX) || !(entry.getValue() instanceof String)) continue;
          try {
            VERIFIED_AT.putIfAbsent(key.substring(VERIFIED_PREFIX.length()), Long.parseLong((String) entry.getValue()));
          } catch (NumberFormatException ignored) {}
        }
      } catch (Throwable ignored) {}
    }
  }

  static boolean recentlyVerified(String raw) {
    String key = siteKey(raw);
    if (key.isEmpty()) return false;
    ensureLoaded();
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
    ensureLoaded();
    long now = System.currentTimeMillis();
    VERIFIED_AT.put(key, now);
    Context context = LanzouCore.appContext;
    if (context != null) {
      try {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(VERIFIED_PREFIX + key, String.valueOf(now)).apply();
      } catch (Throwable ignored) {}
    }
    String origin = origin(raw);
    if (!origin.isEmpty()) LanzouCore.clearChallengedOrigin(origin);
  }

  private static String origin(String raw) {
    try {
      URL url = new URL(raw == null ? "" : raw.trim());
      String scheme = url.getProtocol().toLowerCase(Locale.ROOT);
      if (!scheme.equals("http") && !scheme.equals("https")) return "";
      return scheme + "://" + url.getAuthority().toLowerCase(Locale.ROOT);
    } catch (Exception ignored) {
      return "";
    }
  }

  /**
   * Runs at most one offscreen verification per site and reuses its cookie afterwards.
   * Returns false quickly when another site is already being verified or the site failed
   * recently, so a search worker never waits behind an unrelated challenge.
   */
  static boolean ensureVerified(String rawUrl, long deadline) {
    if (Looper.myLooper() == Looper.getMainLooper()) return false;
    if (rawUrl == null || rawUrl.trim().isEmpty() || !isLanzouUrl(rawUrl)) return false;
    if (recentlyVerified(rawUrl)) return true;
    String key = siteKey(rawUrl);
    if (key.isEmpty()) return false;
    long now = System.currentTimeMillis();
    Long attempted = ATTEMPTED_AT.get(key);
    if (attempted != null && now - attempted < ATTEMPT_COOLDOWN_MS) return false;
    long remainingNanos = deadline - System.nanoTime();
    if (remainingNanos < TimeUnit.SECONDS.toNanos(4L)) return false;
    boolean acquired = key.equals(AUTO_SITE)
        ? tryLockWithin(Math.min(remainingNanos, TimeUnit.SECONDS.toNanos(15L)))
        : AUTO_LOCK.tryLock();
    if (!acquired) return false;
    try {
      if (recentlyVerified(rawUrl)) return true;
      Long attemptAt = ATTEMPTED_AT.get(key);
      if (attemptAt != null && System.currentTimeMillis() - attemptAt < ATTEMPT_COOLDOWN_MS) return false;
      ATTEMPTED_AT.put(key, System.currentTimeMillis());
      AUTO_SITE = key;
      long autoDeadline = Math.min(deadline, System.nanoTime() + TimeUnit.SECONDS.toNanos(14L));
      boolean passed = LanzouNetworkEngine.renderWafVerificationPage(rawUrl.trim(), autoDeadline);
      if (passed) {
        rememberVerified(rawUrl);
        return true;
      }
      return false;
    } catch (Throwable ignored) {
      return false;
    } finally {
      AUTO_SITE = "";
      AUTO_LOCK.unlock();
    }
  }

  private static boolean tryLockWithin(long nanos) {
    try {
      return AUTO_LOCK.tryLock(Math.max(0L, nanos), TimeUnit.NANOSECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      return false;
    }
  }
}
