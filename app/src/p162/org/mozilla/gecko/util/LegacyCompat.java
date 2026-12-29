/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.gecko.util;

import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;
import java.util.Locale;

/** Replacements for platform methods that do not exist before Android 5.0-7.0. */
public final class LegacyCompat {
  private LegacyCompat() {}

  /** Locale.toLanguageTag() for all API levels. */
  public static String toLanguageTag(final Locale locale) {
    if (Build.VERSION.SDK_INT >= 21) {
      return locale.toLanguageTag();
    }
    String language = locale.getLanguage();
    // Old Java language codes.
    if ("iw".equals(language)) {
      language = "he";
    } else if ("in".equals(language)) {
      language = "id";
    } else if ("ji".equals(language)) {
      language = "yi";
    } else if (language.isEmpty()) {
      language = "und";
    }
    final String country = locale.getCountry();
    return country.isEmpty() ? language : language + "-" + country;
  }

  /** Locale.forLanguageTag() for all API levels. Scripts and variants are dropped before 21. */
  public static Locale forLanguageTag(final String tag) {
    if (Build.VERSION.SDK_INT >= 21) {
      return Locale.forLanguageTag(tag);
    }
    final String[] parts = tag.replace('_', '-').split("-");
    for (int i = 1; i < parts.length; i++) {
      if (parts[i].length() == 2 || (parts[i].length() == 3 && Character.isDigit(parts[i].charAt(0)))) {
        return new Locale(parts[0], parts[i]);
      }
      if (parts[i].length() == 1) {
        break;
      }
    }
    return new Locale(parts[0]);
  }

  /** The user's locales, most preferred first. */
  public static Locale[] getLocales() {
    if (Build.VERSION.SDK_INT < 24) {
      return new Locale[] {Locale.getDefault()};
    }
    final LocaleList list = LocaleList.getDefault();
    final Locale[] locales = new Locale[list.size()];
    for (int i = 0; i < locales.length; i++) {
      locales[i] = list.get(i);
    }
    return locales;
  }
}
