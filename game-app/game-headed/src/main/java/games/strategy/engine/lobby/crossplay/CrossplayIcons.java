package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.io.IOException;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

/**
 * The profile icons of the TripleA Mobile players, drawn as the app draws them: the icon the player
 * picked, a flag or a unit of the engine's pictures ({@code assets/flags}, {@code assets/units}),
 * on a quiet disc, or the first letter of the name on one of the app's six colors while the player
 * has the default icon or it is not known.
 *
 * <p>An icon id is {@code flag:<nation>}, {@code unit:<nation>/<unit>}, {@code unit:<unit>} (the
 * neutral nation's) or {@link #DEFAULT}.
 */
@Slf4j
@UtilityClass
final class CrossplayIcons {
  /** The icon every account has until it picks one. */
  static final String DEFAULT = "emblem:default";

  /** The marks of a player who is online, who plays right now, and who is not there. */
  static final Color ONLINE = new Color(0x3EC46D);

  static final Color PLAYING = new Color(0xF0B429);
  static final Color OFFLINE = new Color(0x6B6873);

  /** How much of the disc a picture takes. */
  private static final float PICTURE_SHARE = 0.75f;

  private static final List<Color> LETTER_COLORS =
      List.of(
          new Color(0x5B4B8A),
          new Color(0x2F6F8F),
          new Color(0x8A5A2F),
          new Color(0x3B5A3B),
          new Color(0x8F2F5A),
          new Color(0x2F7F75));

  private static final Map<String, Optional<Image>> PICTURES = new ConcurrentHashMap<>();

  /** The pictures made smaller for a size on the screen, by icon and width in pixels. */
  private static final Map<String, Image> SCALED = new ConcurrentHashMap<>();

  /**
   * The round picture of a player.
   *
   * @param icon The player's icon id; none while it is not known.
   * @param size The diameter.
   * @return Equal for the same player, icon and size, so that entries which show it compare as
   *     equal.
   */
  static Icon avatar(final String username, final @Nullable String icon, final int size) {
    return avatar(username, icon, size, null);
  }

  /**
   * As {@link #avatar(String, String, int)}, with a dot at the bottom right, eg {@link #ONLINE}.
   */
  static Icon avatar(
      final String username,
      final @Nullable String icon,
      final int size,
      final @Nullable Color dot) {
    return new Avatar(username, icon == null ? DEFAULT : icon, size, dot);
  }

  /** How to call an icon, eg "flag Germans" or "Germans armour". */
  static String label(final String icon) {
    final String name = icon.substring(icon.indexOf(':') + 1).replace('/', ' ');
    return icon.startsWith("flag:") ? "flag " + name : name;
  }

  /** The files of an icon in the engine's assets, the first that exists is its picture. */
  @VisibleForTesting
  static List<String> paths(final String icon) {
    if (icon.startsWith("flag:")) {
      final String nation = icon.substring("flag:".length());
      return List.of("flags/" + nation + "_large.png", "flags/" + nation + ".png");
    }
    if (icon.startsWith("unit:")) {
      final String unit = icon.substring("unit:".length());
      return unit.contains("/")
          ? List.of("units/" + unit + ".png")
          : List.of("units/Neutral/" + unit + ".png", "units/Germans/" + unit + ".png");
    }
    return List.of();
  }

  /** The picture of an icon; none for the default icon and for one this client has no file of. */
  static Optional<Image> picture(final String icon) {
    return PICTURES.computeIfAbsent(icon, CrossplayIcons::readPicture);
  }

  private static Optional<Image> readPicture(final String icon) {
    return paths(icon).stream()
        .map(path -> CrossplayIcons.class.getResource("/assets/" + path))
        .filter(Objects::nonNull)
        .findFirst()
        .flatMap(CrossplayIcons::read);
  }

  private static Optional<Image> read(final URL file) {
    try {
      return Optional.ofNullable(ImageIO.read(file));
    } catch (final IOException e) {
      log.info("Could not read the profile icon {}", file, e);
      return Optional.empty();
    }
  }

  /** The color behind the first letter of a name: the app's, so a name looks the same there. */
  @VisibleForTesting
  static Color colorOf(final String username) {
    return LETTER_COLORS.get(Math.floorMod(username.hashCode(), LETTER_COLORS.size()));
  }

  /** The flag of a nation as the app shows it before the nation's name; a letter without one. */
  static Icon flag(final String nation, final int size) {
    return new Flag(nation, size);
  }

  /**
   * Draws a picture into a box, as large as fits. A picture much larger than the box is first made
   * smaller with all its pixels counted: drawn in one step its lines would break up.
   */
  private static void paintFitted(
      final Graphics2D graphics, final String icon, final Image image, final Rectangle box) {
    final double scale =
        Math.min(box.getWidth() / image.getWidth(null), box.getHeight() / image.getHeight(null));
    final int width = (int) Math.round(image.getWidth(null) * scale);
    final int height = (int) Math.round(image.getHeight(null) * scale);
    // as many pixels as the screen shows for it
    final double screenScale = graphics.getTransform().getScaleX();
    final int pixels = (int) Math.ceil(width * screenScale);
    final Image fitted =
        pixels >= image.getWidth(null)
            ? image
            : SCALED.computeIfAbsent(
                icon + '@' + pixels,
                key ->
                    new ImageIcon(image.getScaledInstance(pixels, -1, Image.SCALE_SMOOTH))
                        .getImage());
    graphics.drawImage(
        fitted,
        box.x + (box.width - width) / 2,
        box.y + (box.height - height) / 2,
        width,
        height,
        null);
  }

  private static Graphics2D smooth(final Graphics g, final int x, final int y) {
    final Graphics2D graphics = (Graphics2D) g.create();
    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    graphics.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    graphics.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    graphics.translate(x, y);
    return graphics;
  }

  /** The first letter of a name in white on a disc. */
  private static void paintLetter(
      final Graphics2D graphics, final String name, final Color disc, final int size) {
    graphics.setColor(disc);
    graphics.fillOval(0, 0, size, size);
    final String letter =
        name.isBlank() ? "?" : name.strip().substring(0, 1).toUpperCase(Locale.ROOT);
    graphics.setFont(graphics.getFont().deriveFont(Font.PLAIN, size * 0.42f));
    final FontMetrics metrics = graphics.getFontMetrics();
    graphics.setColor(Color.WHITE);
    graphics.drawString(
        letter,
        (size - metrics.stringWidth(letter)) / 2,
        (size - metrics.getHeight()) / 2 + metrics.getAscent());
  }

  private record Avatar(String username, String icon, int size, @Nullable Color dot)
      implements Icon {
    @Override
    public int getIconWidth() {
      return size;
    }

    @Override
    public int getIconHeight() {
      return size;
    }

    @Override
    public void paintIcon(final Component component, final Graphics g, final int x, final int y) {
      final Graphics2D graphics = smooth(g, x, y);
      try {
        picture(icon)
            .ifPresentOrElse(
                image -> paintPicture(graphics, image),
                () -> paintLetter(graphics, username, colorOf(username), size));
        if (dot != null) {
          paintDot(graphics, component);
        }
      } finally {
        graphics.dispose();
      }
    }

    /** As the app: the picture, flag or unit, on a quiet disc that it does not fill. */
    private void paintPicture(final Graphics2D graphics, final Image image) {
      graphics.setColor(CrossplayUi.surfaceHigh());
      graphics.fillOval(0, 0, size, size);
      final int room = Math.round(size * PICTURE_SHARE);
      final int margin = (size - room) / 2;
      paintFitted(graphics, icon, image, new Rectangle(margin, margin, room, room));
    }

    private void paintDot(final Graphics2D graphics, final Component component) {
      final int diameter = Math.max(9, Math.round(size * 0.3f));
      final int corner = size - diameter;
      // a ring in the color behind the picture sets the dot off from it
      graphics.setColor(component == null ? CrossplayUi.surface() : component.getBackground());
      graphics.fillOval(corner - 2, corner - 2, diameter + 4, diameter + 4);
      graphics.setColor(dot);
      graphics.fillOval(corner, corner, diameter, diameter);
    }
  }

  private record Flag(String nation, int size) implements Icon {
    @Override
    public int getIconWidth() {
      return size;
    }

    @Override
    public int getIconHeight() {
      return size;
    }

    @Override
    public void paintIcon(final Component component, final Graphics g, final int x, final int y) {
      final Graphics2D graphics = smooth(g, x, y);
      try {
        final String icon = "flag:" + nation;
        picture(icon)
            .ifPresentOrElse(
                image -> paintFitted(graphics, icon, image, new Rectangle(0, 0, size, size)),
                () -> paintLetter(graphics, nation, CrossplayUi.surfaceHigh(), size));
      } finally {
        graphics.dispose();
      }
    }
  }
}
