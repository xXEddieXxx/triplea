package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Profile;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import lombok.experimental.UtilityClass;
import org.triplea.swing.WrapLayout;

/**
 * The profile icons a player can pick, in the groups of the TripleA Mobile app: the units of each
 * nation under its name, then the flags and the neutral units. A nation's better units are locked
 * until the player has ended enough games against other players; a locked icon says what it needs.
 */
@UtilityClass
final class CrossplayIconPicker {
  private static final int ICON_SIZE = 44;
  private static final String FLAGS = "Flags";
  private static final String UNITS = "Units";

  /** The ids of the icons the server accepts, a copy of the list of the app. */
  static List<String> iconIds() {
    try (InputStream file = CrossplayIconPicker.class.getResourceAsStream("profile-icons.txt")) {
      return new String(file.readAllBytes(), StandardCharsets.UTF_8)
          .lines()
          .map(String::strip)
          .filter(line -> !line.isEmpty())
          .toList();
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * @param profile The player's own profile: its icon is the chosen one, its games unlock icons.
   * @param pick Gets the id of the icon the player picked.
   * @param say Gets what a locked icon needs when the player picks that.
   */
  static JPanel newPicker(
      final Profile profile,
      final List<String> iconIds,
      final Consumer<String> pick,
      final Consumer<String> say) {
    final List<JComponent> rows = new ArrayList<>();
    groups(iconIds)
        .forEach(
            (group, ids) -> {
              rows.add(CrossplayProfiles.newSection(group.isEmpty() ? "Icon" : group));
              lockHint(ids, profile).map(CrossplayProfiles::newNote).ifPresent(rows::add);
              final JPanel icons = new JPanel(new WrapLayout(FlowLayout.LEADING, 2, 2));
              ids.forEach(id -> icons.add(newIconButton(id, profile, pick, say)));
              rows.add(icons);
            });
    return CrossplayProfiles.newColumn(rows);
  }

  /** The icons by group: the default one, each nation's units, then the flags and other units. */
  @VisibleForTesting
  static Map<String, List<String>> groups(final List<String> iconIds) {
    final Map<String, List<String>> groups = new LinkedHashMap<>();
    iconIds.stream()
        // stable: the order of the list stays within these two halves
        .sorted(Comparator.comparing((String id) -> List.of(FLAGS, UNITS).contains(group(id))))
        .forEach(id -> groups.computeIfAbsent(group(id), added -> new ArrayList<>()).add(id));
    return groups;
  }

  /** The nation of a nation's unit, else "Flags" or "Units"; nothing for the default icon. */
  private static String group(final String icon) {
    if (icon.startsWith("flag:")) {
      return FLAGS;
    }
    if (!icon.startsWith("unit:")) {
      return "";
    }
    return icon.contains("/") ? icon.substring("unit:".length(), icon.indexOf('/')) : UNITS;
  }

  /**
   * The units of a group that unlock next, eg "Armour, fighter, transport: 1 game against players";
   * none when nothing of the group is locked.
   */
  @VisibleForTesting
  static Optional<String> lockHint(final List<String> ids, final Profile profile) {
    final OptionalInt next =
        ids.stream()
            .map(id -> lock(id, profile))
            .filter(OptionalInt::isPresent)
            .mapToInt(OptionalInt::getAsInt)
            .min();
    if (next.isEmpty()) {
      return Optional.empty();
    }
    final String units =
        ids.stream()
            .filter(id -> lock(id, profile).equals(next))
            .map(id -> id.substring(id.indexOf('/') + 1))
            .collect(Collectors.joining(", "));
    return Optional.of(
        units.substring(0, 1).toUpperCase(Locale.ROOT)
            + units.substring(1)
            + ": "
            + CrossplayAchievements.requirement(next.getAsInt()));
  }

  /**
   * The games against players an icon still needs before the player may pick it; none for an icon
   * that can be picked.
   */
  @VisibleForTesting
  static OptionalInt lock(final String icon, final Profile profile) {
    // an older server sends no counts: nothing is locked here, the server still decides; and the
    // icon the player has stays theirs, the server keeps it too
    return profile.winsByNation() == null
            || icon.equals(profile.icon())
            || CrossplayAchievements.isUnlocked(icon, profile.stats().played())
        ? OptionalInt.empty()
        : CrossplayAchievements.gamesNeeded(icon);
  }

  private static JButton newIconButton(
      final String icon,
      final Profile profile,
      final Consumer<String> pick,
      final Consumer<String> say) {
    final Optional<String> needs =
        lock(icon, profile).stream().mapToObj(CrossplayAchievements::requirement).findFirst();
    final boolean chosen = icon.equals(profile.icon());
    final JButton button =
        new JButton(
            new Marked(
                CrossplayIcons.avatar(profile.username(), icon, ICON_SIZE),
                needs.isPresent(),
                chosen));
    // the name tells the icons apart, the tool tip tells the player what the picture is
    button.setName(icon);
    final String label =
        CrossplayIcons.label(icon)
            + needs.map(text -> ", locked: " + text).orElse(chosen ? ", chosen" : "");
    button.setToolTipText(label);
    button.getAccessibleContext().setAccessibleName(label);
    LookAndFeel.setBorderlessButtonStyle(button);
    button.addActionListener(
        e -> needs.ifPresentOrElse(text -> say.accept("Locked: " + text), () -> pick.accept(icon)));
    return button;
  }

  /** An icon of the picker: dimmed under a lock while locked, in a ring when it is the player's. */
  private record Marked(Icon avatar, boolean locked, boolean chosen) implements Icon {
    private static final int RING = 3;

    @Override
    public int getIconWidth() {
      return avatar.getIconWidth() + 2 * RING;
    }

    @Override
    public int getIconHeight() {
      return avatar.getIconHeight() + 2 * RING;
    }

    @Override
    public void paintIcon(final Component component, final Graphics g, final int x, final int y) {
      final Graphics2D graphics = (Graphics2D) g.create();
      try {
        graphics.setRenderingHint(
            RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setStroke(new BasicStroke(2));
        if (chosen) {
          graphics.setColor(LookAndFeel.getAccentColor());
          graphics.drawOval(x + 1, y + 1, getIconWidth() - 2, getIconHeight() - 2);
        }
        if (locked) {
          graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.38f));
        }
        avatar.paintIcon(component, graphics, x + RING, y + RING);
        if (locked) {
          graphics.setComposite(AlphaComposite.SrcOver);
          paintLock(
              graphics,
              component.getBackground(),
              component.getForeground(),
              x + getIconWidth() - 16,
              y + getIconHeight() - 16);
        }
      } finally {
        graphics.dispose();
      }
    }

    /** A padlock of 12 by 14 on a dot in the color behind it, which sets it off from the icon. */
    private static void paintLock(
        final Graphics2D graphics,
        final Color behind,
        final Color color,
        final int x,
        final int y) {
      graphics.setColor(behind);
      graphics.fillOval(x - 4, y - 3, 20, 20);
      graphics.setColor(color);
      graphics.drawArc(x + 3, y + 1, 6, 10, 0, 180);
      graphics.fillRoundRect(x, y + 6, 12, 8, 3, 3);
    }
  }
}
