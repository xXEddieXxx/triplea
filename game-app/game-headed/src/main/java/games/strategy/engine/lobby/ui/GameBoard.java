package games.strategy.engine.lobby.ui;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Strings;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.map.download.MapPreviews;
import games.strategy.engine.framework.map.file.system.loader.InstalledMap;
import games.strategy.engine.framework.map.file.system.loader.InstalledMapsListing;
import games.strategy.engine.lobby.ui.OnlineUi.Glyph;
import games.strategy.engine.lobby.ui.OnlineUi.Surface;
import games.strategy.engine.lobby.ui.OnlineUi.Tone;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import lombok.Builder;
import lombok.Singular;
import lombok.experimental.UtilityClass;

/**
 * The board in the middle of the {@link WarRoom}, sorted by what waits for the player: a tile per
 * game where it is the player's move (map picture, name, nations, settings as pills, the main
 * button), compact rows for the games that wait for others, and a table of the games to join with a
 * column per setting. Both online screens build their boards of these parts.
 */
@UtilityClass
public final class GameBoard {
  /** The widest the board gets; a wider middle leaves room on both sides. */
  public static final int MAX_WIDTH = 1120;

  private static final int GAP = 12;
  private static final int TILE_MIN_WIDTH = 420;
  private static final int TILE_HEIGHT = 140;
  private static final int TILE_PICTURE_WIDTH = 150;
  private static final int THUMB_WIDTH = 56;
  private static final int THUMB_HEIGHT = 34;
  private static final int CELL_WIDTH = 116;
  private static final int MIN_TITLE_WIDTH = 190;
  private static final int MIN_ACTIONS_WIDTH = 120;
  private static final int ROW_ARC = 12;
  private static final int PANEL_ARC = 16;

  /**
   * A game on the board. Texts left out are empty.
   *
   * @param picture The address of the map's picture; empty for none.
   * @param status What the game waits for, eg "bob to move" or "Hosted by bob".
   * @param line What the tile says below the name, eg the player's nations.
   * @param lineIcon Before that line, eg the flag of the player's nation.
   * @param chips The game's settings as pills, eg "Live" and "Rated".
   * @param cells The game's values in the columns of a table, eg its free seats.
   * @param locked Whether joining needs a password.
   * @param waiting Whether the game waits for the player: in the highlight's tint.
   * @param actions The buttons at the right end, eg Play or Join.
   * @param menu The game's menu, behind ⋮ and a right click; none without.
   * @param open What a click on the game does, eg open its page; none for a game without a page.
   * @param doubleClick What a double click does; none without.
   */
  @Builder
  public record Entry(
      String title,
      String picture,
      String status,
      String line,
      @Nullable Icon lineIcon,
      @Singular List<String> chips,
      @Singular List<String> cells,
      boolean locked,
      boolean waiting,
      @Singular List<JComponent> actions,
      @Nullable JPopupMenu menu,
      @Nullable Runnable open,
      @Nullable Runnable doubleClick) {

    public Entry {
      title = readableName(Strings.nullToEmpty(title));
      picture = Strings.nullToEmpty(picture);
      status = Strings.nullToEmpty(status);
      line = Strings.nullToEmpty(line);
    }
  }

  /**
   * A name of a game or map file as players read it: "WWII_Oil_and_Snow_April_1941" is "WWII Oil
   * and Snow April 1941".
   */
  public static String readableName(final String name) {
    return name.replace('_', ' ');
  }

  /** The heading of a group of games, with their number, eg "WAITING ON OTHERS · 3". */
  public static JLabel newHeading(final String text, final long count) {
    final JLabel heading = OnlineUi.newHeading(text + " · " + count);
    heading.setBorder(BorderFactory.createEmptyBorder(16, 2, 8, 2));
    return heading;
  }

  /** As {@link #newHeading}, in the highlight's color: the games that wait for the player. */
  public static JLabel newAccentHeading(final String text, final long count) {
    final JLabel heading = newHeading(text, count);
    heading.setForeground(OnlineUi.highlight());
    return heading;
  }

  /**
   * The games that wait for the player as tiles, as many side by side as the board's width holds.
   */
  public static JComponent newTiles(final MapPreviews previews, final List<Entry> games) {
    final JPanel grid = new JPanel(new TileLayout());
    grid.setOpaque(false);
    grid.setAlignmentX(Component.LEFT_ALIGNMENT);
    games.forEach(game -> grid.add(newTile(previews, game)));
    return grid;
  }

  private static JComponent newTile(final MapPreviews previews, final Entry game) {
    final Surface tile =
        new Surface(
            new BorderLayout(14, 0),
            game.waiting() ? OnlineUi.primaryContainer() : OnlineUi.surface(),
            PANEL_ARC);
    tile.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 12));
    withClicks(tile, game);
    tile.add(
        OnlineUi.newMapPicture(previews, game.picture(), TILE_PICTURE_WIDTH, TILE_HEIGHT - 16),
        BorderLayout.WEST);

    final JPanel texts = new JPanel();
    texts.setOpaque(false);
    texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
    final JLabel title = OnlineUi.newTitle(game.title());
    title.setFont(title.getFont().deriveFont(title.getFont().getSize2D() + 2f));
    title.setIcon(game.locked() ? OnlineUi.newIcon(Glyph.LOCK, 16) : null);
    title.setHorizontalTextPosition(JLabel.LEADING);
    addLine(texts, title);
    if (!game.line().isEmpty()) {
      final JLabel line = OnlineUi.newQuietText(game.line());
      line.setIcon(game.lineIcon());
      line.setIconTextGap(6);
      addLine(texts, line);
    }
    if (!game.chips().isEmpty()) {
      addLine(texts, newChips(game.chips()));
    }

    final JPanel footer = new JPanel(new BorderLayout(8, 0));
    footer.setOpaque(false);
    footer.add(OnlineUi.newText(game.status()), BorderLayout.CENTER);
    footer.add(newActions(game), BorderLayout.EAST);

    final JPanel body = new JPanel(new BorderLayout());
    body.setOpaque(false);
    body.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
    body.add(texts, BorderLayout.NORTH);
    body.add(footer, BorderLayout.SOUTH);
    tile.add(body, BorderLayout.CENTER);
    return tile;
  }

  private static void addLine(final JPanel texts, final JComponent line) {
    line.setAlignmentX(Component.LEFT_ALIGNMENT);
    texts.add(line);
    texts.add(Box.createVerticalStrut(5));
  }

  private static JComponent newChips(final List<String> chips) {
    final JPanel row = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
    row.setOpaque(false);
    chips.forEach(
        chip -> {
          row.add(OnlineUi.newPill(chip, Tone.QUIET));
          row.add(Box.createHorizontalStrut(6));
        });
    return row;
  }

  /**
   * Games one below the other on one panel, a compact row each: picture, name and what it waits
   * for, the values of its columns, its buttons.
   */
  public static JComponent newRows(final MapPreviews previews, final List<Entry> games) {
    return newPanel(previews, null, games);
  }

  /**
   * As {@link #newRows}, under a header that names the columns: the first one names the game, the
   * others its {@link Entry#cells}. A narrow board leaves out the last columns.
   */
  public static JComponent newTable(
      final MapPreviews previews, final List<String> headers, final List<Entry> games) {
    return newPanel(previews, headers, games);
  }

  private static JComponent newPanel(
      final MapPreviews previews, final @Nullable List<String> headers, final List<Entry> games) {
    final List<JComponent> actions = games.stream().map(GameBoard::newActions).toList();
    // the buttons of all rows in one column, of one width at least, so that boards line up
    final int actionsWidth =
        Math.max(
            MIN_ACTIONS_WIDTH,
            actions.stream().mapToInt(action -> action.getPreferredSize().width).max().orElse(0));
    final Surface panel = new Surface(null, OnlineUi.surface(), PANEL_ARC);
    panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
    panel.setAlignmentX(Component.LEFT_ALIGNMENT);
    panel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
    if (headers != null) {
      panel.add(newHeader(headers, actionsWidth));
    }
    for (int i = 0; i < games.size(); i++) {
      panel.add(newRow(previews, games.get(i), actions.get(i), actionsWidth, i > 0));
    }
    return panel;
  }

  private static JComponent newHeader(final List<String> headers, final int actionsWidth) {
    final JPanel header = new JPanel(new RowLayout(actionsWidth));
    header.setOpaque(false);
    header.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
    header.add(Box.createRigidArea(new Dimension(THUMB_WIDTH, 1)));
    headers.forEach(text -> header.add(newColumnName(text)));
    header.add(Box.createRigidArea(new Dimension(actionsWidth, 1)));
    return header;
  }

  private static JLabel newColumnName(final String text) {
    final JLabel name = LookAndFeel.newSectionLabel(text);
    name.putClientProperty("html.disable", Boolean.TRUE);
    return name;
  }

  private static JComponent newRow(
      final MapPreviews previews,
      final Entry game,
      final JComponent actions,
      final int actionsWidth,
      final boolean ruled) {
    final Surface row = new Surface(new RowLayout(actionsWidth), OnlineUi.surface(), ROW_ARC);
    if (game.waiting()) {
      row.setBackground(OnlineUi.primaryContainer());
    }
    final Color rule = LookAndFeel.getSeparatorColor();
    row.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(ruled ? 1 : 0, 0, 0, 0, rule),
            BorderFactory.createEmptyBorder(7, 10, 7, 10)));
    withClicks(row, game);
    row.add(OnlineUi.newMapPicture(previews, game.picture(), THUMB_WIDTH, THUMB_HEIGHT));
    final JLabel title = OnlineUi.newText(game.title());
    title.setFont(title.getFont().deriveFont(Font.BOLD));
    title.setIcon(game.locked() ? OnlineUi.newIcon(Glyph.LOCK, 14) : null);
    title.setHorizontalTextPosition(JLabel.LEADING);
    final JPanel texts = new JPanel(new BorderLayout(0, 2));
    texts.setOpaque(false);
    texts.add(title, BorderLayout.NORTH);
    if (!game.status().isEmpty()) {
      texts.add(OnlineUi.newQuietText(game.status()), BorderLayout.CENTER);
    }
    row.add(texts);
    game.cells().forEach(cell -> row.add(OnlineUi.newQuietText(cell)));
    row.add(actions);
    return row;
  }

  /** A click opens the game, a double click and the menu do what the game says. */
  private static void withClicks(final Surface surface, final Entry game) {
    if (game.open() != null) {
      surface.withAction("Open " + game.title(), game.open());
    }
    if (game.menu() != null) {
      surface.setComponentPopupMenu(game.menu());
    }
    final Runnable doubleClick = game.doubleClick();
    if (doubleClick != null) {
      surface.addMouseListener(
          new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent event) {
              if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event)) {
                doubleClick.run();
              }
            }
          });
    }
  }

  private static JComponent newActions(final Entry game) {
    final JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
    actions.setOpaque(false);
    game.actions().forEach(actions::add);
    final JPopupMenu menu = game.menu();
    if (menu != null) {
      final JButton more = OnlineUi.newIconButton(Glyph.MORE, "More for " + game.title());
      more.addActionListener(e -> menu.show(more, 0, more.getHeight()));
      actions.add(more);
    }
    return actions;
  }

  /** The preview pictures of the installed maps by the normalized names of maps and their games. */
  public static Map<String, String> installedMapPictures() {
    final Map<String, String> urls = new HashMap<>();
    for (final InstalledMap map : InstalledMapsListing.parseMapFiles().getInstalledMaps()) {
      map.findPreviewImage()
          .map(file -> file.toUri().toString())
          .ifPresent(
              url ->
                  Stream.concat(Stream.of(map.getMapName()), map.getGameNames().stream())
                      .forEach(
                          name -> urls.putIfAbsent(InstalledMapsListing.normalizeName(name), url)));
    }
    return urls;
  }

  /** The picture of the first of the names that is an installed map or game; empty for none. */
  public static String pictureOf(final Map<String, String> pictures, final String... names) {
    return Stream.of(names)
        .filter(Objects::nonNull)
        .map(InstalledMapsListing::normalizeName)
        .map(pictures::get)
        .filter(Objects::nonNull)
        .findFirst()
        .orElse("");
  }

  /** How many columns of tiles a board of this width holds. */
  @VisibleForTesting
  static int tileColumns(final int width) {
    return Math.max(1, (width + GAP) / (TILE_MIN_WIDTH + GAP));
  }

  /** How many of a row's columns fit beside its name, from the left. */
  @VisibleForTesting
  static int fittingCells(final int width, final int cells, final int actionsWidth) {
    final int forCells = width - THUMB_WIDTH - actionsWidth - 2 * GAP - MIN_TITLE_WIDTH;
    return Math.clamp(forCells / (CELL_WIDTH + GAP), 0, cells);
  }

  /** Tiles of one width side by side, wrapping into rows; the board scrolls, not the tiles. */
  private static final class TileLayout implements LayoutManager {
    @Override
    public void addLayoutComponent(final String name, final Component comp) {
      // the tiles are the children
    }

    @Override
    public void removeLayoutComponent(final Component comp) {
      // the tiles are the children
    }

    /** The width the tiles share: the board's, read from its column, which is laid out first. */
    private static int widthOf(final Container grid) {
      final Container column = grid.getParent();
      if (column == null || column.getWidth() == 0) {
        return grid.getWidth();
      }
      final Insets insets = column.getInsets();
      return column.getWidth() - insets.left - insets.right;
    }

    @Override
    public Dimension preferredLayoutSize(final Container grid) {
      final int count = grid.getComponentCount();
      final int columns = tileColumns(widthOf(grid));
      final int rows = (count + columns - 1) / columns;
      return new Dimension(TILE_MIN_WIDTH, Math.max(0, rows * (TILE_HEIGHT + GAP) - GAP));
    }

    @Override
    public Dimension minimumLayoutSize(final Container grid) {
      return preferredLayoutSize(grid);
    }

    @Override
    public void layoutContainer(final Container grid) {
      final int columns = tileColumns(grid.getWidth());
      final int tileWidth = (grid.getWidth() - (columns - 1) * GAP) / columns;
      for (int i = 0; i < grid.getComponentCount(); i++) {
        grid.getComponent(i)
            .setBounds(
                (i % columns) * (tileWidth + GAP),
                (i / columns) * (TILE_HEIGHT + GAP),
                tileWidth,
                TILE_HEIGHT);
      }
    }
  }

  /**
   * A row of a board: the picture, the name taking what is left, the columns of one width each, the
   * buttons in a column of the width of the widest buttons of the board, so that all rows and the
   * header line up. What does not fit beside the name is left out, from the last column on.
   */
  private static final class RowLayout implements LayoutManager {
    private final int actionsWidth;

    RowLayout(final int actionsWidth) {
      this.actionsWidth = actionsWidth;
    }

    @Override
    public void addLayoutComponent(final String name, final Component comp) {
      // picture, name, columns, buttons, in that order
    }

    @Override
    public void removeLayoutComponent(final Component comp) {
      // picture, name, columns, buttons, in that order
    }

    @Override
    public Dimension preferredLayoutSize(final Container row) {
      final Insets insets = row.getInsets();
      int height = THUMB_HEIGHT;
      for (final Component part : row.getComponents()) {
        height = Math.max(height, part.getPreferredSize().height);
      }
      final int cells = Math.max(0, row.getComponentCount() - 3);
      return new Dimension(
          THUMB_WIDTH + MIN_TITLE_WIDTH + cells * (CELL_WIDTH + GAP) + actionsWidth + 2 * GAP,
          height + insets.top + insets.bottom);
    }

    @Override
    public Dimension minimumLayoutSize(final Container row) {
      return new Dimension(0, preferredLayoutSize(row).height);
    }

    @Override
    public void layoutContainer(final Container row) {
      final Insets insets = row.getInsets();
      final int width = row.getWidth() - insets.left - insets.right;
      final int height = row.getHeight() - insets.top - insets.bottom;
      final int count = row.getComponentCount();
      if (count < 3) {
        return;
      }
      final int cells = count - 3;
      final int shown = fittingCells(width, cells, actionsWidth);
      final int titleWidth =
          width - THUMB_WIDTH - GAP - shown * (CELL_WIDTH + GAP) - GAP - actionsWidth;
      int x = insets.left;
      place(row.getComponent(0), x, insets.top, THUMB_WIDTH, height);
      x += THUMB_WIDTH + GAP;
      place(row.getComponent(1), x, insets.top, titleWidth, height);
      x += titleWidth + GAP;
      for (int cell = 0; cell < cells; cell++) {
        final Component part = row.getComponent(2 + cell);
        if (cell < shown) {
          place(part, x, insets.top, CELL_WIDTH, height);
          x += CELL_WIDTH + GAP;
        } else {
          part.setBounds(0, 0, 0, 0);
        }
      }
      place(
          row.getComponent(count - 1),
          insets.left + width - actionsWidth,
          insets.top,
          actionsWidth,
          height);
    }

    /** In the middle of the row's height, at most as high as the part wants to be. */
    private static void place(
        final Component part, final int x, final int top, final int width, final int height) {
      final int partHeight = Math.min(height, part.getPreferredSize().height);
      part.setBounds(x, top + (height - partHeight) / 2, width, partHeight);
    }
  }
}
