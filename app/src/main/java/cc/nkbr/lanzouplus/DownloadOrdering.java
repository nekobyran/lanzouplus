package cc.nkbr.lanzouplus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Pure presentation ordering for the download history list. */
final class DownloadOrdering {
  static final int SORT_NEWEST = 0;
  static final int SORT_OLDEST = 1;
  static final int SORT_RECENT_COMPLETED = 2;
  static final int SORT_NAME = 3;
  static final String[] LABELS = {"最新下载", "最早下载", "最近完成", "名称 A-Z"};

  private DownloadOrdering() {}

  static int normalizeMode(int mode) {
    return mode >= SORT_NEWEST && mode <= SORT_NAME ? mode : SORT_NEWEST;
  }

  static String label(int mode) {
    return LABELS[normalizeMode(mode)];
  }

  static Comparator<MainActivity.DownloadEntry> comparator(int mode) {
    final int selected = normalizeMode(mode);
    return (left, right) -> compare(left, right, selected);
  }

  static List<MainActivity.DownloadEntry> ordered(
      List<MainActivity.DownloadEntry> entries, int mode) {
    List<MainActivity.DownloadEntry> out = new ArrayList<>(entries);
    out.sort(comparator(mode));
    return out;
  }

  static int compare(MainActivity.DownloadEntry left, MainActivity.DownloadEntry right, int mode) {
    if (left == right) return 0;
    if (left == null) return 1;
    if (right == null) return -1;
    int selected = normalizeMode(mode);
    int byTime;
    if (selected == SORT_NEWEST || selected == SORT_OLDEST) {
      long leftTime = createdTime(left);
      long rightTime = createdTime(right);
      byTime = selected == SORT_NEWEST
          ? Long.compare(rightTime, leftTime)
          : Long.compare(leftTime, rightTime);
    } else if (selected == SORT_RECENT_COMPLETED) {
      byTime = Long.compare(completedTime(right), completedTime(left));
    } else {
      String leftName = safeName(left);
      String rightName = safeName(right);
      int byName = String.CASE_INSENSITIVE_ORDER.compare(leftName, rightName);
      if (byName != 0) return byName;
      byTime = Long.compare(createdTime(right), createdTime(left));
    }
    if (byTime != 0) return byTime;
    String leftName = safeName(left);
    String rightName = safeName(right);
    int byName = String.CASE_INSENSITIVE_ORDER.compare(leftName, rightName);
    if (byName != 0) return byName;
    String leftUrl = left.shareUrl == null ? "" : left.shareUrl;
    String rightUrl = right.shareUrl == null ? "" : right.shareUrl;
    return leftUrl.compareTo(rightUrl);
  }

  static long createdTime(MainActivity.DownloadEntry entry) {
    if (entry.createdAt > 0L) return entry.createdAt;
    if (entry.startedAt > 0L) return entry.startedAt;
    return entry.completedAt > 0L ? entry.completedAt : 0L;
  }

  static long completedTime(MainActivity.DownloadEntry entry) {
    if (entry.completedAt > 0L) return entry.completedAt;
    return createdTime(entry);
  }

  private static String safeName(MainActivity.DownloadEntry entry) {
    return entry.name == null ? "" : entry.name.toLowerCase(Locale.ROOT);
  }
}
