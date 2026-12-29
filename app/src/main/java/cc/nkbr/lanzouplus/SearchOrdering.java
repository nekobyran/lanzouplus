package cc.nkbr.lanzouplus;

import java.util.Calendar;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic ordering for search rows. Different software families are ordered by their
 * newest upload/update time, while releases of the same family put the higher version first
 * and use upload/update time to break ties between equal versions.
 */
final class SearchOrdering {
  private static final Pattern LABELED_VERSION = Pattern.compile(
      "(?iu)(?:^|[\\s_\\-\\[\\(\\{【（·|])(?:v(?:er(?:sion)?)?\\.?|版本|版)\\s*[:：_\\-]?\\s*[vV]?(\\d{1,4}(?:\\.\\d{1,4}){0,3})(?:[-_ ]?(alpha|beta|rc)[-_ ]?([0-9]{0,3}))?(?![0-9])");
  private static final Pattern BRACKETED_VERSION = Pattern.compile(
      "(?iu)[\\[\\(【（]\\s*[vV]?(\\d{1,4}(?:\\.\\d{1,4}){1,3})(?:[-_ ]?(alpha|beta|rc)[-_ ]?([0-9]{0,3}))?\\s*[\\]\\)】）]");
  private static final Pattern DOTTED_VERSION = Pattern.compile(
      "(?iu)(?<![0-9.])(\\d{1,4}(?:\\.\\d{1,4}){1,3})(?:[-_ ]?(alpha|beta|rc)[-_ ]?([0-9]{0,3}))?(?![0-9]|\\.\\d)");
  private static final Pattern RELATIVE_CN = Pattern.compile(
      "(\\d+)\\s*(秒|分钟|分|小时|时|天|日|周|星期|个月|月|年)\\s*前");
  private static final Pattern RELATIVE_EN = Pattern.compile(
      "(?i)(\\d+)\\s*(sec(?:ond)?|min(?:ute)?|hour|day|week|month|year)s?\\s+ago");
  private static final Pattern ABSOLUTE_DATE = Pattern.compile(
      "(?<!\\d)(\\d{4})\\s*[-/.年]\\s*(\\d{1,2})\\s*[-/.月]\\s*(\\d{1,2})\\s*日?(?:[ T]+(\\d{1,2})[:：](\\d{1,2})(?:[:：](\\d{1,2}))?)?");
  private static final Pattern MONTH_DAY = Pattern.compile(
      "(?<!\\d)(\\d{1,2})\\s*[-/月]\\s*(\\d{1,2})\\s*日?(?:[ T]+(\\d{1,2})[:：](\\d{1,2})(?:[:：](\\d{1,2}))?)?");
  private static final Pattern DAY_CLOCK = Pattern.compile(
      "(今天|昨天|前天)\\s*(\\d{1,2})[:：](\\d{1,2})(?:[:：](\\d{1,2}))?");
  private static final Pattern LEADING_DATE_TAG = Pattern.compile(
      "^\\s*[\\[\\(【（]\\s*\\d{1,4}\\s*[-/.]\\s*\\d{1,2}(?:\\s*[-/.]\\s*\\d{1,4})?\\s*[\\]\\)】）]\\s*");
  private static final Pattern FILE_EXTENSION = Pattern.compile(
      "(?iu)\\.(?:apk|apks|xapk|exe|zip|7z|rar|tar|gz|iso|bin|dmg|msi|pdf|epub)$");

  private SearchOrdering() {}

  static final class Key {
    final Version version;
    final long timeMillis;
    final String family;

    Key(Version version, long timeMillis, String family) {
      this.version = version;
      this.timeMillis = timeMillis;
      this.family = family == null ? "" : family;
    }
  }

  /** Per-sort snapshots; keeping family latest times here makes compare() a strict total order. */
  static final class Prepared {
    final IdentityHashMap<Models.Item, Key> keys;
    final Map<String, Long> familyLatest;

    Prepared(IdentityHashMap<Models.Item, Key> keys, Map<String, Long> familyLatest) {
      this.keys = keys;
      this.familyLatest = familyLatest;
    }
  }

  private static final class VersionMatch {
    final Version version;
    final int start, end;

    VersionMatch(Version version, int start, int end) {
      this.version = version;
      this.start = start;
      this.end = end;
    }
  }

  static final class Version implements Comparable<Version> {
    final int[] numbers;
    final int phase;
    final int phaseNumber;

    Version(int[] numbers, String phaseText, String phaseNumberText) {
      this.numbers = numbers;
      String phaseLabel = phaseText == null ? "" : phaseText.toLowerCase(Locale.ROOT);
      this.phase = phaseLabel.equals("alpha") ? 0 : phaseLabel.equals("beta") ? 1 : phaseLabel.equals("rc") ? 2 : 3;
      int number = 0;
      if (phaseText != null && phaseNumberText != null && !phaseNumberText.isEmpty()) {
        try {
          number = Integer.parseInt(phaseNumberText);
        } catch (NumberFormatException ignored) {
          number = 0;
        }
      }
      this.phaseNumber = number;
    }

    @Override public int compareTo(Version other) {
      int length = Math.max(numbers.length, other.numbers.length);
      for (int i = 0; i < length; i++) {
        int left = i < numbers.length ? numbers[i] : 0;
        int right = i < other.numbers.length ? other.numbers[i] : 0;
        if (left != right) return Integer.compare(left, right);
      }
      if (phase != other.phase) return Integer.compare(phase, other.phase);
      return Integer.compare(phaseNumber, other.phaseNumber);
    }
  }

  enum Mode {
    SMART, NEWEST, OLDEST, VERSION, LARGEST, SMALLEST, NAME_ASC, NAME_DESC
  }

  private static final class SortValue {
    final String title, url;
    final long number;
    final Version version;

    SortValue(Models.Item item, Mode mode, long now, java.util.function.ToLongFunction<String> bytes) {
      title = item.title;
      url = item.url;
      VersionMatch match = mode == Mode.VERSION ? versionMatch(title) : null;
      version = match == null ? null : match.version;
      switch (mode) {
        case LARGEST: case SMALLEST:
          number = item.folder || item.size == null || item.size.trim().isEmpty()
              || !Character.isDigit(item.size.trim().charAt(0)) ? -1 : bytes.applyAsLong(item.size);
          break;
        case NAME_ASC: case NAME_DESC:
          number = 0;
          break;
        default:
          long time = parseTime(item.time, now);
          number = time == 0 ? -1 : time;
      }
    }

    int compare(SortValue other, Mode mode) {
      if (mode == Mode.VERSION) {
        if (version == null && other.version != null) return 1;
        if (version != null && other.version == null) return -1;
        if (version != null) {
          int order = other.version.compareTo(version);
          if (order != 0) return order;
        }
      }
      if (number != other.number) {
        if (number < 0 || other.number < 0) return number < 0 ? 1 : -1;
        return mode == Mode.OLDEST || mode == Mode.SMALLEST
            ? Long.compare(number, other.number) : Long.compare(other.number, number);
      }
      int name = mode == Mode.NAME_DESC ? other.title.compareToIgnoreCase(title)
          : title.compareToIgnoreCase(other.title);
      return name != 0 ? name : url.compareTo(other.url);
    }
  }

  static void sortExplicit(java.util.List<Models.Item> items, Mode mode, long now,
      java.util.function.ToLongFunction<String> bytes) {
    IdentityHashMap<Models.Item, SortValue> values = new IdentityHashMap<>(items.size());
    for (Models.Item item : items) values.put(item, new SortValue(item, mode, now, bytes));
    items.sort((a,b) -> values.get(a).compare(values.get(b), mode));
  }

  static Key keyOf(Models.Item item, long nowMillis) {
    if (item == null) return new Key(null, 0L, "");
    VersionMatch match = versionMatch(item.title);
    return new Key(match == null ? null : match.version,
        parseTime(item.time, nowMillis), familyOf(item.title, match));
  }

  static Prepared prepare(Collection<Models.Item> items, long nowMillis) {
    int size = Math.max(16, items == null ? 0 : items.size() * 2);
    IdentityHashMap<Models.Item, Key> keys = new IdentityHashMap<>(size);
    Map<String, Long> familyLatest = new HashMap<>();
    if (items != null) {
      for (Models.Item item : items) {
        if (item == null) continue;
        Key key = keyOf(item, nowMillis);
        keys.put(item, key);
        if (!key.family.isEmpty()) {
          Long previous = familyLatest.get(key.family);
          if (previous == null || key.timeMillis > previous) {
            familyLatest.put(key.family, key.timeMillis);
          }
        }
      }
    }
    return new Prepared(keys, familyLatest);
  }

  static int compare(
      Models.Item left,
      Models.Item right,
      Prepared prepared,
      Map<Models.Item, Integer> ranks) {
    int byFolder = Boolean.compare(right.folder, left.folder);
    if (byFolder != 0) return byFolder;
    Key leftKey = prepared == null ? null : prepared.keys.get(left);
    Key rightKey = prepared == null ? null : prepared.keys.get(right);
    if (leftKey != null && rightKey != null) {
      boolean sameFamily = !leftKey.family.isEmpty() && leftKey.family.equals(rightKey.family);
      if (sameFamily) {
        if (leftKey.version != null && rightKey.version != null) {
          int byVersion = rightKey.version.compareTo(leftKey.version);
          if (byVersion != 0) return byVersion;
        } else if (leftKey.version != null || rightKey.version != null) {
          return leftKey.version != null ? -1 : 1;
        }
        int byTime = Long.compare(rightKey.timeMillis, leftKey.timeMillis);
        if (byTime != 0) return byTime;
      } else {
        long leftGroupTime = leftKey.family.isEmpty()
            ? leftKey.timeMillis
            : prepared.familyLatest.getOrDefault(leftKey.family, leftKey.timeMillis);
        long rightGroupTime = rightKey.family.isEmpty()
            ? rightKey.timeMillis
            : prepared.familyLatest.getOrDefault(rightKey.family, rightKey.timeMillis);
        int byGroupTime = Long.compare(rightGroupTime, leftGroupTime);
        if (byGroupTime != 0) return byGroupTime;
        int byFamily = leftKey.family.compareTo(rightKey.family);
        if (byFamily != 0) return byFamily;
      }
    }
    int leftRank = rank(ranks, left);
    int rightRank = rank(ranks, right);
    int byRank = Integer.compare(leftRank, rightRank);
    if (byRank != 0) return byRank;
    String leftTitle = left.title == null ? "" : left.title;
    String rightTitle = right.title == null ? "" : right.title;
    int byTitle = String.CASE_INSENSITIVE_ORDER.compare(leftTitle, rightTitle);
    if (byTitle != 0) return byTitle;
    String leftUrl = left.url == null ? "" : left.url;
    String rightUrl = right.url == null ? "" : right.url;
    return leftUrl.compareTo(rightUrl);
  }

  private static int rank(Map<Models.Item, Integer> ranks, Models.Item item) {
    if (ranks == null) return 9999;
    Integer value = ranks.get(item);
    return value == null || value < 0 ? 9999 : value;
  }

  static Version parseVersion(String title) {
    VersionMatch match = versionMatch(title);
    return match == null ? null : match.version;
  }

  private static VersionMatch versionMatch(String title) {
    if (title == null || title.isEmpty()) return null;
    VersionMatch value = matchVersion(LABELED_VERSION, title, false);
    if (value != null) return value;
    value = matchVersion(BRACKETED_VERSION, title, true);
    if (value != null) return value;
    Matcher matcher = DOTTED_VERSION.matcher(title);
    while (matcher.find()) {
      String raw = matcher.group(1);
      if (looksLikeDate(raw) || looksLikeLeadingDateTag(title, matcher.start(), raw)) continue;
      int start = attachedVersionLabelStart(title, matcher.start());
      return new VersionMatch(versionFrom(matcher, 1), start, matcher.end());
    }
    return null;
  }

  /** Includes an attached v/V label in the version span so it cannot pollute the family key. */
  private static int attachedVersionLabelStart(String title, int numberStart) {
    if (numberStart <= 0) return numberStart;
    char letter = title.charAt(numberStart - 1);
    if (letter != 'v' && letter != 'V') return numberStart;
    if (numberStart == 1) return 0;
    char before = title.charAt(numberStart - 2);
    boolean asciiWord = before >= '0' && before <= '9'
        || before >= 'a' && before <= 'z' || before >= 'A' && before <= 'Z';
    if (!asciiWord || letter == 'V' && before >= 'a' && before <= 'z') return numberStart - 1;
    return numberStart;
  }

  private static VersionMatch matchVersion(Pattern pattern, String title, boolean bracketed) {
    Matcher matcher = pattern.matcher(title);
    while (matcher.find()) {
      String raw = matcher.group(1);
      if (looksLikeDate(raw)) continue;
      if (bracketed && looksLikeLeadingDateTag(title, matcher.start(), raw)) continue;
      return new VersionMatch(versionFrom(matcher, 1), matcher.start(), matcher.end());
    }
    return null;
  }

  private static Version versionFrom(Matcher matcher, int numberGroup) {
    String[] cells = matcher.group(numberGroup).split("\\.");
    int[] numbers = new int[cells.length];
    for (int i = 0; i < cells.length; i++) {
      numbers[i] = Integer.parseInt(cells[i]);
    }
    String phase = matcher.groupCount() >= numberGroup + 1 ? matcher.group(numberGroup + 1) : null;
    String phaseNumber = matcher.groupCount() >= numberGroup + 2 ? matcher.group(numberGroup + 2) : null;
    return new Version(numbers, phase, phaseNumber);
  }

  private static boolean looksLikeDate(String raw) {
    String[] cells = raw.split("\\.");
    if (cells.length == 2) {
      int year = Integer.parseInt(cells[0]);
      int month = Integer.parseInt(cells[1]);
      return year >= 1900 && year <= 2100 && month >= 1 && month <= 12;
    }
    if (cells.length != 3) return false;
    int year = Integer.parseInt(cells[0]);
    int month = Integer.parseInt(cells[1]);
    int day = Integer.parseInt(cells[2]);
    return year >= 1900 && year <= 2100 && month >= 1 && month <= 12 && day >= 1 && day <= 31;
  }

  private static boolean looksLikeLeadingDateTag(String title, int start, String raw) {
    if (raw == null) return false;
    String before = title.substring(0, start).trim();
    for (int i = 0; i < before.length(); i++) {
      char ch = before.charAt(i);
      if (!Character.isWhitespace(ch) && "[(（【{".indexOf(ch) < 0) return false;
    }
    String[] cells = raw.split("\\.");
    if (cells.length != 2) return false;
    int month = Integer.parseInt(cells[0]);
    int day = Integer.parseInt(cells[1]);
    return month >= 1 && month <= 12 && day >= 1 && day <= 31;
  }

  /**
   * Builds a family key by removing the release suffix and decorative separators. This keeps
   * releases such as "App_1.2_正式版", "App[1.3]" and "App v1.4" in one comparable group.
   */
  static String familyOf(String title) {
    return familyOf(title, versionMatch(title));
  }

  private static String familyOf(String title, VersionMatch match) {
    if (title == null || title.isEmpty()) return "";
    String base = title;
    if (match != null) {
      String before = normalizeFamilyText(title.substring(0, match.start));
      base = before.isEmpty() ? title.substring(match.end) : title.substring(0, match.start);
    }
    base = LEADING_DATE_TAG.matcher(base).replaceFirst("");
    if (match == null) base = FILE_EXTENSION.matcher(base).replaceFirst("");
    return normalizeFamilyText(base);
  }

  private static String normalizeFamilyText(String value) {
    if (value == null || value.isEmpty()) return "";
    String lower = value.toLowerCase(Locale.ROOT);
    StringBuilder out = new StringBuilder(lower.length());
    for (int i = 0; i < lower.length(); ) {
      int codePoint = lower.codePointAt(i);
      i += Character.charCount(codePoint);
      if (Character.isLetterOrDigit(codePoint)) out.appendCodePoint(codePoint);
    }
    return out.toString();
  }

  static long parseTime(String raw, long nowMillis) {
    if (raw == null) return 0L;
    String value = raw.trim().replace('\u00a0', ' ').replaceAll("\\s+", " ");
    if (value.isEmpty()) return 0L;
    if (value.matches("\\d{10}")) {
      try { return Long.parseLong(value) * 1000L; } catch (NumberFormatException ignored) { return 0L; }
    }
    if (value.matches("\\d{13}")) {
      try { return Long.parseLong(value); } catch (NumberFormatException ignored) { return 0L; }
    }
    Matcher relative = RELATIVE_CN.matcher(value);
    if (relative.find()) return relativeTime(relative.group(1), relative.group(2), nowMillis);
    relative = RELATIVE_EN.matcher(value);
    if (relative.find()) return relativeTime(relative.group(1), relative.group(2), nowMillis);
    Matcher dayClock = DAY_CLOCK.matcher(value);
    if (dayClock.find()) {
      return dayClockTime(dayClock.group(1), dayClock.group(2), dayClock.group(3),
          dayClock.group(4), nowMillis);
    }
    if (value.contains("刚刚")) return Math.max(1L, nowMillis);
    if (value.contains("昨天")) return Math.max(1L, nowMillis - 24L * 60L * 60L * 1000L);
    if (value.contains("前天")) return Math.max(1L, nowMillis - 48L * 60L * 60L * 1000L);
    Matcher absolute = ABSOLUTE_DATE.matcher(value);
    if (absolute.find()) return calendarTime(absolute, 1);
    Matcher monthDay = MONTH_DAY.matcher(value);
    if (monthDay.find()) {
      Calendar now = Calendar.getInstance();
      now.setTimeInMillis(nowMillis);
      int month = Integer.parseInt(monthDay.group(1));
      int day = Integer.parseInt(monthDay.group(2));
      if (month < 1 || month > 12 || day < 1 || day > 31) return 0L;
      Calendar candidate = Calendar.getInstance();
      candidate.clear();
      candidate.setLenient(false);
      candidate.set(now.get(Calendar.YEAR), month - 1, day,
          part(monthDay.group(3), 0), part(monthDay.group(4), 0), part(monthDay.group(5), 0));
      try {
        long millis = candidate.getTimeInMillis();
        if (millis > nowMillis + 24L * 60L * 60L * 1000L) candidate.add(Calendar.YEAR, -1);
        return candidate.getTimeInMillis();
      } catch (IllegalArgumentException invalid) {
        return 0L;
      }
    }
    return 0L;
  }

  /**
   * Resolves "昨天11:55" or "3 天前" against an index build timestamp instead of the current
   * clock, so an imported snapshot keeps a stable order as days pass.
   */
  static String normalizeCapturedTime(String raw, long referenceMillis) {
    if (raw == null || referenceMillis <= 0L) return raw;
    String value = raw.trim();
    if (value.isEmpty() || value.matches("\\d{10}|\\d{13}")) return raw;
    boolean relative = value.contains("前") || value.contains("刚刚")
        || value.contains("昨天") || value.contains("前天") || value.contains("今天");
    if (!relative) return raw;
    long millis = parseTime(value, referenceMillis);
    if (millis <= 0L) return raw;
    Calendar calendar = Calendar.getInstance();
    calendar.setTimeInMillis(millis);
    return String.format(Locale.ROOT, "%04d-%02d-%02d %02d:%02d",
        calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1,
        calendar.get(Calendar.DAY_OF_MONTH), calendar.get(Calendar.HOUR_OF_DAY),
        calendar.get(Calendar.MINUTE));
  }

  private static long dayClockTime(
      String dayText, String hourText, String minuteText, String secondText, long nowMillis) {
    Calendar calendar = Calendar.getInstance();
    calendar.setTimeInMillis(nowMillis);
    int daysBack = "前天".equals(dayText) ? 2 : "昨天".equals(dayText) ? 1 : 0;
    calendar.add(Calendar.DAY_OF_YEAR, -daysBack);
    calendar.set(Calendar.HOUR_OF_DAY, Math.min(23, Math.max(0, part(hourText, 0))));
    calendar.set(Calendar.MINUTE, Math.min(59, Math.max(0, part(minuteText, 0))));
    calendar.set(Calendar.SECOND, Math.min(59, Math.max(0, part(secondText, 0))));
    calendar.set(Calendar.MILLISECOND, 0);
    return calendar.getTimeInMillis();
  }

  private static long calendarTime(Matcher matcher, int start) {
    try {
      Calendar calendar = Calendar.getInstance();
      calendar.clear();
      calendar.setLenient(false);
      calendar.set(
          Integer.parseInt(matcher.group(start)),
          Integer.parseInt(matcher.group(start + 1)) - 1,
          Integer.parseInt(matcher.group(start + 2)),
          part(matcher.group(start + 3), 0),
          part(matcher.group(start + 4), 0),
          part(matcher.group(start + 5), 0));
      return calendar.getTimeInMillis();
    } catch (RuntimeException invalid) {
      return 0L;
    }
  }

  private static int part(String value, int fallback) {
    if (value == null || value.isEmpty()) return fallback;
    try { return Integer.parseInt(value); } catch (NumberFormatException ignored) { return fallback; }
  }

  private static long relativeTime(String amountText, String unitText, long nowMillis) {
    long amount;
    try { amount = Math.max(0L, Long.parseLong(amountText)); } catch (NumberFormatException ignored) { return 0L; }
    String unit = unitText == null ? "" : unitText.toLowerCase(Locale.ROOT);
    long seconds;
    if (unit.startsWith("秒") || unit.startsWith("sec")) seconds = 1L;
    else if (unit.startsWith("分钟") || unit.equals("分") || unit.startsWith("min")) seconds = 60L;
    else if (unit.startsWith("小时") || unit.equals("时") || unit.startsWith("hour")) seconds = 60L * 60L;
    else if (unit.startsWith("天") || unit.equals("日") || unit.startsWith("day")) seconds = 24L * 60L * 60L;
    else if (unit.startsWith("周") || unit.startsWith("星期") || unit.startsWith("week")) seconds = 7L * 24L * 60L * 60L;
    else if (unit.startsWith("个月") || unit.startsWith("月") || unit.startsWith("month")) seconds = 30L * 24L * 60L * 60L;
    else if (unit.startsWith("年") || unit.startsWith("year")) seconds = 365L * 24L * 60L * 60L;
    else return 0L;
    return Math.max(1L, nowMillis - amount * seconds * 1000L);
  }
}
