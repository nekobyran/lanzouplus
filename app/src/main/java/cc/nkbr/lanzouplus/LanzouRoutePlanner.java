package cc.nkbr.lanzouplus;

import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Keeps a small retry budget from being consumed by mirrors of one Lanzou site family.
 *
 * <p>Lanzou answers a challenged mirror with a verification page before the redirect to the
 * canonical host, so four {@code lanzouw.com} mirrors look like four different routes while being
 * one blocked site. The first pass below takes one origin per site; the canonical host is kept in
 * the first batch because it is the host that actually serves a real share page.
 */
final class LanzouRoutePlanner {
  private static final String CANONICAL_ORIGIN = "https://www.lanzoum.com";

  private LanzouRoutePlanner() {}

  static List<String> attemptOrder(List<String> origins, String referenceUrl, int limit,
      Set<String> takenSites) {
    LinkedHashSet<String> out = new LinkedHashSet<>();
    LinkedHashSet<String> sites = new LinkedHashSet<>();
    if (takenSites != null) {
      for (String site : takenSites) {
        if (site != null && !site.isEmpty()) sites.add(site.toLowerCase(Locale.ROOT));
      }
    }
    addHealthy(out, origins, originOf(referenceUrl), sites);
    addHealthy(out, origins, CANONICAL_ORIGIN, sites);
    for (String origin : origins) {
      if (out.size() >= limit) break;
      if (origin == null || origin.isEmpty() || LanzouCore.challengedOrigin(origin)) continue;
      String site = site(origin);
      if (site.isEmpty() || sites.add(site)) out.add(origin);
    }
    for (String origin : origins) {
      if (out.size() >= limit) break;
      if (origin != null && !origin.isEmpty()) out.add(origin);
    }
    return new ArrayList<>(out);
  }

  /** A verified browser session costs one request per folder; keep the canonical host first. */
  static List<String> verifiedOrder(List<String> origins, String referenceUrl, int limit,
      Set<String> takenSites) {
    LinkedHashSet<String> out = new LinkedHashSet<>();
    LinkedHashSet<String> sites = new LinkedHashSet<>();
    if (takenSites != null) {
      for (String site : takenSites) {
        if (site != null && !site.isEmpty()) sites.add(site.toLowerCase(Locale.ROOT));
      }
    }
    addHealthy(out, origins, CANONICAL_ORIGIN, sites);
    addHealthy(out, origins, originOf(referenceUrl), sites);
    for (String origin : origins) {
      if (out.size() >= limit) break;
      if (origin == null || origin.isEmpty() || LanzouCore.challengedOrigin(origin)) continue;
      String site = site(origin);
      if (site.isEmpty() || sites.add(site)) out.add(origin);
    }
    return new ArrayList<>(out);
  }

  static String site(String origin) {
    try {
      String host = new URL(origin).getHost();
      return host == null || host.isEmpty()
          ? "" : LanzouCore.lanzouSiteCookieKey(host).toLowerCase(Locale.ROOT);
    } catch (Exception ignored) {
      return "";
    }
  }

  private static void addHealthy(LinkedHashSet<String> out, List<String> origins, String origin,
      LinkedHashSet<String> sites) {
    if (origin.isEmpty() || !origins.contains(origin) || LanzouCore.challengedOrigin(origin)) {
      return;
    }
    String site = site(origin);
    if (!site.isEmpty() && !sites.add(site)) return;
    out.add(origin);
  }

  private static String originOf(String raw) {
    try {
      URL url = new URL(raw == null ? "" : raw.trim());
      String scheme = url.getProtocol().toLowerCase(Locale.ROOT);
      if (!scheme.equals("http") && !scheme.equals("https")) return "";
      return scheme + "://" + url.getAuthority().toLowerCase(Locale.ROOT);
    } catch (Exception ignored) {
      return "";
    }
  }
}
