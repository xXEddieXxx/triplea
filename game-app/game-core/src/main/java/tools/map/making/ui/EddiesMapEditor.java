package tools.map.making.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.system.SystemProperties;
import java.awt.Component;
import java.io.IOException;
import java.lang.ProcessBuilder.Redirect;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.triplea.awt.OpenFileUtility;

/**
 * Eddie's Map Editor, a separate program that makes maps on one screen: starts it where its
 * installer put it, else opens its download page.
 */
@UtilityClass
@Slf4j
public class EddiesMapEditor {
  public static final String TITLE = "Eddie's Map Editor";
  public static final String DESCRIPTION =
      "Makes a map on one screen, from a picture or a blank sheet, without editing files by hand.";

  @VisibleForTesting
  static final String DOWNLOAD_PAGE =
      "https://github.com/xXEddieXxx/eddies-map-editor/releases/latest";

  /** Starts the installed editor, or opens its download page when it is not installed. */
  public static void open(final Component parent) {
    (SystemProperties.isMac()
            ? findOnMac(Files::exists)
            : findOnWindows(System.getenv("LOCALAPPDATA"), Files::exists))
        .ifPresentOrElse(
            command -> start(parent, command),
            () -> OpenFileUtility.openUrl(parent, DOWNLOAD_PAGE));
  }

  /** The command that starts the installed editor on macOS: its app in Applications. */
  @VisibleForTesting
  static Optional<List<String>> findOnMac(final Predicate<Path> exists) {
    final Path app = Path.of("/Applications", "Eddies Map Editor.app");
    return exists.test(app) ? Optional.of(List.of("open", "-a", app.toString())) : Optional.empty();
  }

  /**
   * The command that starts the installed editor on Windows: its program in the folder of its
   * installer, for the player alone under LOCALAPPDATA; none elsewhere, eg on Linux.
   */
  @VisibleForTesting
  static Optional<List<String>> findOnWindows(
      @Nullable final String localAppData, final Predicate<Path> exists) {
    return Optional.ofNullable(localAppData)
        .map(folder -> Path.of(folder, "Eddies Map Editor", "Eddies Map Editor.exe"))
        .filter(exists)
        .map(exe -> List.of(exe.toString()));
  }

  private static void start(final Component parent, final List<String> command) {
    try {
      // its output goes nowhere: unread pipes would stop the editor once they are full
      new ProcessBuilder(command)
          .redirectOutput(Redirect.DISCARD)
          .redirectError(Redirect.DISCARD)
          .start();
    } catch (final IOException e) {
      // its download page also tells how to install it again
      log.info("Could not start {}", command, e);
      OpenFileUtility.openUrl(parent, DOWNLOAD_PAGE);
    }
  }
}
