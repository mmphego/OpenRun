package android.text;

/** Allows host tests to use RaceData.digest without emulating HTML rendering. */
public final class Html {
  public static final int FROM_HTML_MODE_LEGACY = 0;

  public static CharSequence fromHtml(String source, int flags) {
    throw new UnsupportedOperationException("HTML rendering requires Android");
  }
}
