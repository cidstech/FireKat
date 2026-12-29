/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.gecko.util;

import android.os.Bundle;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.mozilla.gecko.annotation.ReflectionTarget;

// Raptor writes a *-config.yaml file to specify Gecko runtime settings (e.g.
// the profile dir). This file gets deserialized into a DebugConfig object.
// Yaml uses reflection to create this class so we have to tell PG to keep it.
@ReflectionTarget
public class DebugConfig {
  private static final String LOGTAG = "GeckoDebugConfig";

  protected Map<String, Object> prefs;
  protected Map<String, String> env;
  protected List<String> args;

  public static class ConfigException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public ConfigException(final String message) {
      super(message);
    }
  }

  public static @NonNull DebugConfig fromFile(final @NonNull File configFile)
      throws FileNotFoundException {
    // FireKat: SnakeYAML does not work before Android 5, and the only file ever read here is the one
    // FireKat writes itself: a "prefs:" line, then "  name: value" lines.
    final DebugConfig config = new DebugConfig();
    config.prefs = new HashMap<>();
    final BufferedReader in =
        new BufferedReader(new InputStreamReader(new FileInputStream(configFile), Charset.forName("UTF-8")));
    try {
      for (String line; (line = in.readLine()) != null; ) {
        final int colon = line.indexOf(": ");
        if (!line.startsWith("  ") || colon < 0) {
          continue;
        }
        config.prefs.put(line.substring(2, colon).trim(), parse(line.substring(colon + 2).trim()));
      }
    } catch (final IOException e) {
      throw new ConfigException(e.getMessage());
    } finally {
      try {
        in.close();
      } catch (final IOException e) {
      }
    }
    return config;
  }

  private static Object parse(final String value) {
    if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
      return value.substring(1, value.length() - 1);
    }
    if ("true".equals(value) || "false".equals(value)) {
      return Boolean.valueOf(value);
    }
    try {
      return Integer.valueOf(value);
    } catch (final NumberFormatException e) {
      return value;
    }
  }

  @Nullable
  public Bundle mergeIntoExtras(final @Nullable Bundle extras) {
    if (env == null) {
      return extras;
    }

    Log.d(LOGTAG, "Adding environment variables from debug config: " + env);

    final Bundle result = extras != null ? extras : new Bundle();

    int c = 0;
    while (result.getString("env" + c) != null) {
      c += 1;
    }

    for (final Map.Entry<String, String> entry : env.entrySet()) {
      result.putString("env" + c, entry.getKey() + "=" + entry.getValue());
      c += 1;
    }

    return result;
  }

  @Nullable
  public String[] mergeIntoArgs(final @Nullable String[] initArgs) {
    if (args == null) {
      return initArgs;
    }

    Log.d(LOGTAG, "Adding arguments from debug config: " + args);

    final ArrayList<String> combinedArgs = new ArrayList<>();
    if (initArgs != null) {
      combinedArgs.addAll(Arrays.asList(initArgs));
    }
    combinedArgs.addAll(args);

    return combinedArgs.toArray(new String[combinedArgs.size()]);
  }

  @Nullable
  public Map<String, Object> mergeIntoPrefs(final @Nullable Map<String, Object> initPrefs) {
    if (prefs == null) {
      return initPrefs;
    }

    Log.d(LOGTAG, "Adding prefs from debug config: " + prefs);

    final Map<String, Object> combinedPrefs = new HashMap<>();
    if (initPrefs != null) {
      combinedPrefs.putAll(initPrefs);
    }
    combinedPrefs.putAll(prefs);

    return Collections.unmodifiableMap(combinedPrefs);
  }
}
