package games.strategy.engine.data.properties;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.I18nResourceBundle;
import java.util.Comparator;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.ResourceBundle.Control;
import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.NonNls;

/**
 * Short explanations of the game options the engine knows, eg "Low Luck", for new players; keyed by
 * the option's name in {@code options.properties}. A key starting with "*" stands for options whose
 * names end with the rest, eg {@code "* bid"} for "Germans bid"; of several such keys the longest,
 * most specific one wins. Options a map adds on its own have none.
 */
@UtilityClass
public class GameOptionDescriptions {
  @NonNls
  private static final String BUNDLE_PATH = "i18n.games.strategy.engine.data.properties.options";

  private static final @NonNls String ANY_PREFIX = "*";

  // without fallback: English is the base file, so a German system does not show German texts
  // when the client is in English
  private static final ResourceBundle BUNDLE =
      ResourceBundle.getBundle(
          BUNDLE_PATH,
          I18nResourceBundle.getLocale(),
          Control.getNoFallbackControl(Control.FORMAT_PROPERTIES));

  /** The explanation of the option of this name, if the engine knows it. */
  public static Optional<String> find(final String optionName) {
    return find(optionName, BUNDLE);
  }

  @VisibleForTesting
  static Optional<String> find(final String optionName, final ResourceBundle texts) {
    if (texts.containsKey(optionName)) {
      return Optional.of(texts.getString(optionName));
    }
    // the bundle's keys come in hash order; the longest match is the same on every run
    return texts.keySet().stream()
        .filter(key -> key.startsWith(ANY_PREFIX) && optionName.endsWith(key.substring(1)))
        .max(Comparator.comparingInt(String::length))
        .map(texts::getString);
  }
}
