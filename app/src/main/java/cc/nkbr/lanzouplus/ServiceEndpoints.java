package cc.nkbr.lanzouplus;

import android.content.Context;

/** The public catalog remains on GitHub. Interactive requests go directly to Madabase. */
final class ServiceEndpoints {
  static final String MADABASE_BASE = "https://matabase.nkbr.cc";
  static final String MADABASE_ADMIN = MADABASE_BASE + "/admin/";

  private ServiceEndpoints() {}

  static String currentBase(Context context) {
    return MADABASE_BASE;
  }
}
