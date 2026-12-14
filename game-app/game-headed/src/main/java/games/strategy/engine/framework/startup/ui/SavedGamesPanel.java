package games.strategy.engine.framework.startup.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Suppliers;
import games.strategy.engine.framework.AutoSaveFileUtils;
import games.strategy.engine.framework.GameDataFileUtils;
import games.strategy.engine.framework.GameDataManager;
import games.strategy.engine.framework.I18nEngineFramework;
import games.strategy.engine.framework.I18nResourceBundle;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.map.download.MapBrowserView;
import games.strategy.engine.framework.map.download.MapPreviewBox;
import games.strategy.engine.framework.map.download.MapPreviews;
import games.strategy.engine.framework.map.download.MapPreviews.Size;
import games.strategy.engine.framework.map.download.MapViewSwitch;
import games.strategy.engine.framework.map.file.system.loader.InstalledMap;
import games.strategy.engine.framework.map.file.system.loader.InstalledMapsListing;
import games.strategy.engine.framework.startup.ui.SaveDetails.Nation;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.GameFileSelector;
import games.strategy.engine.framework.ui.MainWindowPages;
import games.strategy.engine.framework.ui.SelectionBar;
import games.strategy.triplea.settings.ClientSetting;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.io.Serial;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FileUtils;
import org.triplea.java.Interruptibles;
import org.triplea.java.function.ThrowingConsumer;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.JLabelBuilder;
import org.triplea.swing.ScrollableJPanel;
import org.triplea.swing.SwingAction;
import org.triplea.swing.SwingComponents;
import org.triplea.swing.TrashIcon;
import org.triplea.swing.WrapLayout;
import org.triplea.swing.WrappingText;
import org.triplea.swing.jpanel.GridBagConstraintsAnchor;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsFill;
import org.triplea.swing.jpanel.JPanelBuilder;

/**
 * The saved games of the player: those of the saved games folder and the auto saves, newest first
 * or by name, in the views of the map browser (list, list with the map's pictures, tiles). A search
 * finds a save by name. Click, ctrl-click and shift-click choose one or several saves; the details
 * on the right show the lead one, read from the save in the background: the map's picture, game and
 * map, round and step, how the game is played and who plays each nation. A double click, Enter or
 * Continue goes on with it; Rename, Show in folder and Delete (also the Delete key) manage the
 * files; "Other file..." picks a save elsewhere. The folders are read in the background, a folder
 * with many saves must not freeze the menu.
 */
@Slf4j
public final class SavedGamesPanel extends JPanel {
  @Serial private static final long serialVersionUID = -6203385245541212736L;

  private static final String LIST = "list";
  private static final String MESSAGE = "message";
  private static final String PREFIX = "startup.LoadGamePanel.";
  private static final String SEPARATOR = "  ·  ";
  private static final int LIST_WIDTH = 560;
  private static final int PADDING = 8;
  // the most names a question to delete lists; it counts the others
  private static final int NAMES_ASKED = 10;
  // characters a file name cannot have on one of the systems TripleA runs on
  private static final Pattern INVALID_NAME = Pattern.compile("[\\\\/:*?\"<>|]");
  // the chosen save is read apart from the rows, so it never waits behind a long list
  private static final ExecutorService CHOSEN_READER = newReader("Saved game reader");
  @VisibleForTesting static final ExecutorService ROW_READER = newReader("Saved games list reader");

  private final List<SavedGame> allSavedGames = new ArrayList<>();
  private final DefaultListModel<SavedGame> shownSavedGames = new DefaultListModel<>();
  private final JList<SavedGame> list = new JList<>(shownSavedGames);
  private final JTextField searchField = new JTextField();
  private final JComboBox<String> sortChoice;
  private final JLabel count = new JLabel();
  private final JLabel message = new JLabel("", SwingConstants.CENTER);
  private final CardLayout cards = new CardLayout();
  private final JPanel content = new JPanel(cards);
  private final I18nResourceBundle bundle;
  private final JPanel summary = new JPanel(new GridBagLayout());
  private final JPanel more = new JPanel(new GridBagLayout());
  private final JPanel details = new ScrollableJPanel();
  private final JScrollPane detailsScroll = SwingComponents.newJScrollPane(details);
  private final JButton load;
  private final JButton rename;
  private final JButton showInFolder;
  private final JButton delete;
  private final JButton deleteSelected = new JButton(new TrashIcon());
  private final SelectionBar selectionBar;
  private final transient MapPreviews rowPictures = new MapPreviews(Size.ROW);
  private final transient MapPreviews tilePictures = new MapPreviews(Size.TILE);
  private final transient MapPreviews detailsPictures = new MapPreviews(Size.DETAILS);
  // what each save tells, empty for one that cannot be read; all on the Swing thread
  private final transient Map<SavedGame, Optional<SaveDetails>> read = new HashMap<>();
  private final transient Set<SavedGame> readingChosen = new HashSet<>();
  private final transient Set<SavedGame> readingRows = new HashSet<>();
  // the installed maps for the pictures, read once when first needed, again on refresh
  private transient volatile Supplier<InstalledMapsListing> installedMaps = newInstalledMaps();
  private @Nullable MapPreviewBox picture;
  // the newest reading of the folders; an older one that ends later is ignored
  private transient @Nullable SwingWorker<List<SavedGame>, Void> search;

  SavedGamesPanel(
      final I18nResourceBundle bundle, final Consumer<Path> loadSave, final Runnable otherFile) {
    super(new BorderLayout());
    this.bundle = bundle;
    final Runnable continueChosen = () -> chosen().ifPresent(save -> loadSave.accept(save.file()));
    load =
        new JButtonBuilder(bundle.getText(PREFIX + "Load") + "  ›")
            .actionListener(continueChosen)
            .build();
    rename = newAction(bundle.getText(PREFIX + "Rename"), this::renameChosen);
    showInFolder = newAction(bundle.getText(PREFIX + "ShowInFolder"), this::showChosenInFolder);
    // a trash can: the text is its tool tip and accessible name
    delete = newAction("", this::deleteChosen);
    delete.setIcon(new TrashIcon());
    deleteSelected.addActionListener(e -> deleteChosen());
    selectionBar =
        new SelectionBar(
            bundle.getText(PREFIX + "SelectHint"),
            chosenCount -> bundle.getText(PREFIX + "Chosen", chosenCount),
            new JButtonBuilder(bundle.getText(PREFIX + "Clear"))
                .actionListener(
                    () -> chosen().ifPresent(save -> list.setSelectedValue(save, false)))
                .build(),
            deleteSelected);
    sortChoice =
        new JComboBox<>(
            new String[] {
              bundle.getText(PREFIX + "SortNewest"), bundle.getText(PREFIX + "SortName")
            });
    sortChoice.addActionListener(e -> showMatching());

    list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
    list.addListSelectionListener(
        e -> {
          if (!e.getValueIsAdjusting()) {
            showChosen();
          }
        });
    list.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(final MouseEvent e) {
            if (e.getClickCount() == 2) {
              continueChosen.run();
            }
          }
        });
    bindKey(KeyEvent.VK_ENTER, "load", continueChosen);
    bindKey(KeyEvent.VK_DELETE, "delete", this::deleteChosen);
    message.setForeground(LookAndFeel.getSecondaryTextColor());
    content.add(SwingComponents.newJScrollPane(list), LIST);
    content.add(message, MESSAGE);

    // the saves on the left, the chosen one with its actions on the right; both give way in a
    // small window, the details scroll
    final JSplitPane split =
        new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, newListColumn(otherFile), newDetails());
    split.setResizeWeight(0.55);
    split.setContinuousLayout(true);
    split.setBorder(BorderFactory.createEmptyBorder());
    add(split, BorderLayout.CENTER);
    showChosen();
  }

  /**
   * A small button for the chosen saves, plain until the mouse is over it; shown while one is
   * chosen.
   */
  private static JButton newAction(final String text, final Runnable action) {
    final JButton button = new JButton(text);
    button.addActionListener(e -> action.run());
    LookAndFeel.setBorderlessButtonStyle(button);
    LookAndFeel.setSmallStyle(button);
    button.setVisible(false);
    return button;
  }

  private void bindKey(final int key, final String name, final Runnable action) {
    list.getInputMap().put(KeyStroke.getKeyStroke(key, 0), name);
    list.getActionMap().put(name, SwingAction.of(name, action));
  }

  /** Search, order and view above the saves, "Other file..." and their number below. */
  private JComponent newListColumn(final Runnable otherFile) {
    searchField.putClientProperty(
        FlatClientProperties.PLACEHOLDER_TEXT, bundle.getText(PREFIX + "Search"));
    searchField.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
    searchField.setPreferredSize(new Dimension(200, searchField.getPreferredSize().height + 8));
    searchField
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(final DocumentEvent e) {
                showMatching();
              }

              @Override
              public void removeUpdate(final DocumentEvent e) {
                showMatching();
              }

              @Override
              public void changedUpdate(final DocumentEvent e) {
                showMatching();
              }
            });
    // the views of the map browser, one choice for maps, games and saves
    final MapBrowserView view = ClientSetting.mapBrowserView.getValueOrThrow();
    showView(view);
    final MapViewSwitch viewSwitch =
        new MapViewSwitch(
            view,
            chosen -> {
              ClientSetting.mapBrowserView.setValueAndFlush(chosen);
              showView(chosen);
            });
    final JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    tools.add(sortChoice);
    tools.add(viewSwitch);
    count.setForeground(LookAndFeel.getSecondaryTextColor());
    final JButton other =
        new JButtonBuilder(bundle.getText(PREFIX + "OtherFile")).actionListener(otherFile).build();
    LookAndFeel.setBorderlessButtonStyle(other);

    final JPanel listColumn = new JPanel(new BorderLayout(0, 12));
    // as in the map browser: the bar how to select several, with Delete for them
    final JPanel top = new JPanel(new BorderLayout(0, 8));
    top.add(
        new JPanelBuilder().borderLayout().addCenter(searchField).addEast(tools).build(),
        BorderLayout.NORTH);
    top.add(selectionBar, BorderLayout.SOUTH);
    listColumn.add(top, BorderLayout.NORTH);
    listColumn.add(content, BorderLayout.CENTER);
    listColumn.add(
        new JPanelBuilder().borderLayout().addWest(other).addEast(count).build(),
        BorderLayout.SOUTH);
    listColumn.setPreferredSize(new Dimension(LIST_WIDTH, 0));
    listColumn.setMinimumSize(new Dimension(280, 0));
    return listColumn;
  }

  /**
   * Shows the saves in the view: rows of text, rows with the map's picture, or tiles in rows that
   * wrap at the width of the list. The views with pictures have cells of one size, so the list
   * measures, and reads, only the saves it shows.
   */
  private void showView(final MapBrowserView view) {
    final SavedGameRenderer renderer = new SavedGameRenderer(view);
    list.setCellRenderer(renderer);
    list.setLayoutOrientation(
        view == MapBrowserView.TILES ? JList.HORIZONTAL_WRAP : JList.VERTICAL);
    list.setVisibleRowCount(view == MapBrowserView.TILES ? -1 : 8);
    final Dimension cell =
        view == MapBrowserView.LIST ? new Dimension(-1, -1) : renderer.getCellSize();
    list.setFixedCellWidth(cell.width);
    list.setFixedCellHeight(cell.height);
    list.ensureIndexIsVisible(Math.max(0, list.getSelectedIndex()));
  }

  /**
   * The chosen save: its map's picture, its name large, where the game is and how it is played,
   * Continue and the other actions, then the nations and the file; it scrolls when it is longer
   * than the window.
   */
  private JComponent newDetails() {
    LookAndFeel.setPrimaryButtonStyle(load);
    // hidden, not greyed out, while no save is chosen: a button that does nothing confuses
    load.setVisible(false);
    final JPanel actions = new JPanel(new WrapLayout(FlowLayout.LEFT, 0, 8));
    actions.add(load);
    actions.add(Box.createHorizontalStrut(12));
    actions.add(rename);
    actions.add(showInFolder);
    actions.add(delete);

    details.setLayout(new GridBagLayout());
    details.setBorder(BorderFactory.createEmptyBorder(4, 32, 16, 16));
    details.add(summary, detailsRow(0, 0));
    details.add(actions, detailsRow(1, 16));
    details.add(more, detailsRow(2, 20));
    details.add(
        new JPanel(),
        new GridBagConstraintsBuilder(0, 3).weightY(1).fill(GridBagConstraintsFill.BOTH).build());
    detailsScroll.setBorder(BorderFactory.createEmptyBorder());
    detailsScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    detailsScroll.setMinimumSize(new Dimension(240, 0));
    // the picture is as wide as the column
    detailsScroll
        .getViewport()
        .addComponentListener(
            new ComponentAdapter() {
              @Override
              public void componentResized(final ComponentEvent e) {
                if (picture != null) {
                  picture.resize(pictureWidth());
                }
              }
            });
    return detailsScroll;
  }

  private static GridBagConstraints detailsRow(final int row, final int spaceAbove) {
    return new GridBagConstraintsBuilder(0, row)
        .weightX(1)
        .fill(GridBagConstraintsFill.HORIZONTAL)
        .anchor(GridBagConstraintsAnchor.WEST)
        .insets(spaceAbove, 0, 0, 0)
        .build();
  }

  /** The width of the details column, at most that of the pictures. */
  private int pictureWidth() {
    final int available =
        detailsScroll.getViewport().getWidth()
            - details.getInsets().left
            - details.getInsets().right;
    return available <= 0 ? 480 : Math.min(Size.DETAILS.getWidth(), available);
  }

  /** The save the details show: the one clicked last of those chosen. */
  private Optional<SavedGame> chosen() {
    final int lead = list.getLeadSelectionIndex();
    return lead >= 0 && lead < shownSavedGames.size() && list.isSelectedIndex(lead)
        ? Optional.of(shownSavedGames.get(lead))
        : Optional.ofNullable(list.getSelectedValue());
  }

  /** Shows the chosen save and the actions for the chosen ones, eg after a click. */
  private void showChosen() {
    final Optional<SavedGame> chosen = chosen();
    final int chosenCount = list.getSelectedIndices().length;
    Stream.of(load, rename, showInFolder, delete)
        .forEach(button -> button.setVisible(chosen.isPresent()));
    // one name for several saves would overwrite them
    rename.setEnabled(chosenCount < 2);
    final String deleteText =
        chosenCount >= 2
            ? bundle.getText(PREFIX + "DeleteCount", chosenCount)
            : bundle.getText(PREFIX + "Delete");
    delete.setToolTipText(deleteText);
    delete.getAccessibleContext().setAccessibleName(deleteText);
    deleteSelected.setText(deleteText);
    selectionBar.showSelected(chosenCount);
    count.setText(bundle.getText(PREFIX + "Count", shownSavedGames.size()));
    summary.removeAll();
    more.removeAll();
    picture = null;
    chosen.ifPresent(
        save -> {
          requestDetails(save, CHOSEN_READER, readingChosen, chosenSave -> true);
          fillSummary(save);
          fillMore(save);
        });
    details.revalidate();
    details.repaint();
  }

  /**
   * Reads what the save tells in the background, once, then shows it.
   *
   * @param reading The saves the reader has yet to read, so none is asked for twice.
   * @param stillWanted Asked on the Swing thread when the reader comes to the save: whether it is
   *     still to be read, eg a row still in view; one that is not is left for a later request.
   */
  private void requestDetails(
      final SavedGame save,
      final ExecutorService reader,
      final Set<SavedGame> reading,
      final Predicate<SavedGame> stillWanted) {
    // a save the chosen reader is reading is not read again for its row
    if (read.containsKey(save) || readingChosen.contains(save) || !reading.add(save)) {
      return;
    }
    final Supplier<InstalledMapsListing> maps = installedMaps;
    reader.execute(
        () -> {
          final boolean wanted =
              Interruptibles.awaitResult(
                      () ->
                          SwingAction.invokeAndWaitResult(
                              () -> !read.containsKey(save) && stillWanted.test(save)))
                  .result
                  .orElse(false);
          if (!wanted) {
            SwingUtilities.invokeLater(() -> reading.remove(save));
            return;
          }
          final Optional<SaveDetails> saveDetails =
              readDetails(save.file(), mapName -> previewUrl(maps, mapName));
          SwingUtilities.invokeLater(
              () -> {
                reading.remove(save);
                read.put(save, saveDetails);
                list.repaint();
                if (chosen().filter(save::equals).isPresent()) {
                  showChosen();
                }
              });
        });
  }

  /** Whether the save's row is in view on a page that shows, so reading it is still of use. */
  private boolean isRowInView(final SavedGame save) {
    final int index = shownSavedGames.indexOf(save);
    return isShowing()
        && index >= 0
        && index >= list.getFirstVisibleIndex()
        && index <= list.getLastVisibleIndex();
  }

  @VisibleForTesting
  boolean wasRead(final SavedGame save) {
    return read.containsKey(save);
  }

  /**
   * What the save tells, read without a dialog if it cannot be read: the page says so instead.
   *
   * @param previewUrlOfMap The preview picture of a map by its name, "" if it has none.
   */
  @VisibleForTesting
  static Optional<SaveDetails> readDetails(
      final Path save, final UnaryOperator<String> previewUrlOfMap) {
    try {
      return Optional.of(SaveDetails.of(GameDataManager.loadGameOrThrow(save), previewUrlOfMap));
    } catch (final IOException | RuntimeException | Error e) {
      // info: the page says that it cannot be read, a dialog for each save would be too much.
      // The loader fails with an IOException only; a RuntimeException comes from SaveDetails on
      // odd data (eg a game without steps), an Error from a save too large or too deep to read:
      // without a result the page would show "Reading" forever
      log.info("Could not read the save {}", save, e);
      return Optional.empty();
    }
  }

  private static String previewUrl(
      final Supplier<InstalledMapsListing> maps, final String mapName) {
    try {
      return maps.get()
          .findInstalledMapByName(mapName)
          .flatMap(InstalledMap::findPreviewImage)
          .map(file -> file.toUri().toString())
          .orElse("");
    } catch (final RuntimeException e) {
      // info: without the picture the save is still shown
      log.info("Could not look for the picture of the map {}", mapName, e);
      return "";
    }
  }

  private static Supplier<InstalledMapsListing> newInstalledMaps() {
    return Suppliers.memoize(InstalledMapsListing::parseMapFiles);
  }

  /** Picture, name, round and step, game and map, how it is played. */
  private void fillSummary(final SavedGame save) {
    final Optional<SaveDetails> saveDetails = read.getOrDefault(save, Optional.empty());
    saveDetails
        .map(SaveDetails::previewUrl)
        .filter(url -> !url.isEmpty())
        .ifPresent(
            url -> {
              final MapPreviewBox box = new MapPreviewBox(detailsPictures, url);
              box.resize(pictureWidth());
              picture = box;
              addRow(summary, box, 0);
            });
    final WrappingText name = new WrappingText(save.displayName());
    name.setFont(name.getFont().deriveFont(Font.BOLD, 26f));
    addRow(summary, name, summary.getComponentCount() == 0 ? 0 : 16);
    if (!read.containsKey(save)) {
      addRow(summary, newText(bundle.getText(PREFIX + "Reading")), 8);
      return;
    }
    saveDetails.ifPresentOrElse(
        known -> {
          final WrappingText where = new WrappingText(whereOf(known));
          where.setFont(where.getFont().deriveFont(Font.BOLD, where.getFont().getSize2D() + 4));
          addRow(summary, where, 10);
          addRow(summary, newText(gameOf(known)), 6);
          addRow(summary, newText(howPlayed(known)), 4);
        },
        () -> addRow(summary, newText(bundle.getText(PREFIX + "Unreadable")), 8));
  }

  private static void addRow(final JPanel panel, final JComponent row, final int spaceAbove) {
    panel.add(row, detailsRow(panel.getComponentCount(), spaceAbove));
  }

  private static WrappingText newText(final String text) {
    final WrappingText wrapping = new WrappingText(text);
    wrapping.setForeground(LookAndFeel.getSecondaryTextColor());
    return wrapping;
  }

  /** "Round 3 · Germans · Combat Move" */
  private String whereOf(final SaveDetails saveDetails) {
    return Stream.of(
            bundle.getText(PREFIX + "Round", saveDetails.round()),
            saveDetails.playerOnTurn(),
            saveDetails.step())
        .filter(part -> !part.isBlank())
        .reduce((left, right) -> left + SEPARATOR + right)
        .orElse("");
  }

  /** "World War II Global 1940 · Map: World War II Global" */
  private String gameOf(final SaveDetails saveDetails) {
    return saveDetails.mapName().isEmpty()
        ? saveDetails.gameName()
        : saveDetails.gameName()
            + SEPARATOR
            + bundle.getText(PREFIX + "Map", saveDetails.mapName());
  }

  /** "Game by email · anna@example.org bob@example.org" */
  private String howPlayed(final SaveDetails saveDetails) {
    final String kind = bundle.getText(PREFIX + "Kind." + saveDetails.kind().name());
    return saveDetails.postedTo().isBlank() ? kind : kind + SEPARATOR + saveDetails.postedTo();
  }

  /** The nations with who plays them, the one on turn in bold, then the file. */
  private void fillMore(final SavedGame save) {
    read.getOrDefault(save, Optional.empty())
        .filter(known -> !known.nations().isEmpty())
        .ifPresent(
            known -> {
              addRow(more, LookAndFeel.newSectionLabel(bundle.getText(PREFIX + "Nations")), 0);
              addRow(more, newNations(known), 8);
            });
    addRow(
        more,
        LookAndFeel.newSectionLabel(bundle.getText(PREFIX + "File")),
        more.getComponentCount() == 0 ? 0 : 20);
    addRow(more, newText(detailsOf(save)), 8);
    addRow(more, newText(save.file().toAbsolutePath().toString()), 4);
  }

  private JComponent newNations(final SaveDetails saveDetails) {
    final JPanel nations = new JPanel(new GridBagLayout());
    final List<Nation> all = saveDetails.nations();
    for (int row = 0; row < all.size(); row++) {
      final Nation nation = all.get(row);
      final JLabel name = new JLabel(nation.name());
      if (nation.name().equals(saveDetails.playerOnTurn())) {
        name.setFont(name.getFont().deriveFont(Font.BOLD));
      }
      final JLabel playedBy =
          new JLabel(
              nation.playedBy().equals(SaveDetails.NETWORK_PLAYER)
                  ? bundle.getText(PREFIX + "NetworkPlayer")
                  : nation.playedBy());
      playedBy.setForeground(LookAndFeel.getSecondaryTextColor());
      nations.add(
          name,
          new GridBagConstraintsBuilder(0, row)
              .anchor(GridBagConstraintsAnchor.WEST)
              .insets(3, 0, 3, 24)
              .build());
      nations.add(
          playedBy,
          new GridBagConstraintsBuilder(1, row)
              .weightX(1)
              .anchor(GridBagConstraintsAnchor.WEST)
              .insets(3, 0, 3, 0)
              .build());
    }
    return nations;
  }

  /** "Auto save · Today, 18:33 · 85 KB" */
  private String detailsOf(final SavedGame savedGame) {
    final String when =
        whenSaved(
            bundle, savedGame.modified().toInstant(), LocalDate.now(), ZoneId.systemDefault());
    final String size = FileUtils.byteCountToDisplaySize(savedGame.size());
    return savedGame.kind() == SaveKind.AUTO_SAVE
        ? bundle.getText(PREFIX + "AutoSave") + SEPARATOR + when + SEPARATOR + size
        : when + SEPARATOR + size;
  }

  /** Asks whether to delete the chosen saves, naming them, and deletes them. */
  private void deleteChosen() {
    final List<SavedGame> chosen = list.getSelectedValuesList();
    if (chosen.isEmpty()) {
      return;
    }
    final String where =
        canMoveToTrash()
            ? bundle.getText(PREFIX + "DeleteToTrash")
            : bundle.getText(PREFIX + "DeleteForGood");
    final int answer =
        JOptionPane.showConfirmDialog(
            this,
            deleteQuestion(bundle, chosen) + "\n\n" + where,
            bundle.getText(PREFIX + "DeleteTitle"),
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.WARNING_MESSAGE);
    if (answer == JOptionPane.OK_OPTION) {
      delete(chosen, SavedGamesPanel::moveToTrashOrDelete);
    }
  }

  /**
   * "Delete 3 saved games?" with their names below, or for one save "Delete the saved game "Pacific
   * round 1"?".
   */
  @VisibleForTesting
  static String deleteQuestion(final I18nResourceBundle bundle, final List<SavedGame> saves) {
    if (saves.size() < 2) {
      return bundle.getText(PREFIX + "DeleteQuestionOne", saves.getFirst().displayName());
    }
    final String names =
        saves.stream()
            .limit(NAMES_ASKED)
            .map(save -> "    " + save.displayName())
            .reduce((above, below) -> above + "\n" + below)
            .orElse("");
    final String others =
        saves.size() > NAMES_ASKED
            ? "\n    " + bundle.getText(PREFIX + "DeleteMore", saves.size() - NAMES_ASKED)
            : "";
    return bundle.getText(PREFIX + "DeleteQuestion", saves.size()) + "\n\n" + names + others;
  }

  private static boolean canMoveToTrash() {
    return Desktop.isDesktopSupported()
        && Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH);
  }

  /** To the system's trash where it has one, so a save deleted by mistake can be restored. */
  private static void moveToTrashOrDelete(final Path file) throws IOException {
    if (!canMoveToTrash()) {
      Files.delete(file);
    } else if (!Desktop.getDesktop().moveToTrash(file.toFile())) {
      throw new IOException("The trash did not take " + file);
    }
  }

  /**
   * Removes the files of the saves and the saves from the list; says which could not be removed.
   */
  @VisibleForTesting
  void delete(final List<SavedGame> saves, final ThrowingConsumer<Path, IOException> remove) {
    final List<SavedGame> deleted = new ArrayList<>();
    final List<String> failed = new ArrayList<>();
    for (final SavedGame save : saves) {
      try {
        remove.accept(save.file());
        deleted.add(save);
      } catch (final IOException | RuntimeException e) {
        log.info("Could not delete the save {}", save.file(), e);
        failed.add(save.displayName());
      }
    }
    allSavedGames.removeAll(deleted);
    showMatching();
    if (!failed.isEmpty()) {
      JOptionPane.showMessageDialog(
          this,
          bundle.getText(PREFIX + "DeleteFailed", String.join(", ", failed)),
          bundle.getText(PREFIX + "DeleteTitle"),
          JOptionPane.WARNING_MESSAGE);
    }
  }

  /** Asks for a new name of the chosen save and renames its file. */
  private void renameChosen() {
    final Optional<SavedGame> chosen = chosen();
    if (chosen.isEmpty() || list.getSelectedIndices().length >= 2) {
      return;
    }
    final SavedGame save = chosen.get();
    final Object answer =
        JOptionPane.showInputDialog(
            this,
            bundle.getText(PREFIX + "RenameQuestion"),
            bundle.getText(PREFIX + "Rename"),
            JOptionPane.PLAIN_MESSAGE,
            null,
            null,
            save.name());
    if (answer == null || answer.toString().strip().equals(save.name())) {
      return;
    }
    try {
      final SavedGame renamed =
          SavedGame.of(rename(bundle, save.file(), answer.toString()), save.kind());
      allSavedGames.set(allSavedGames.indexOf(save), renamed);
      showMatching();
      list.setSelectedValue(renamed, true);
    } catch (final IllegalArgumentException e) {
      JOptionPane.showMessageDialog(
          this, e.getMessage(), bundle.getText(PREFIX + "Rename"), JOptionPane.WARNING_MESSAGE);
    } catch (final IOException e) {
      log.info("Could not rename the save {}", save.file(), e);
      JOptionPane.showMessageDialog(
          this,
          bundle.getText(PREFIX + "RenameFailed", e.getMessage()),
          bundle.getText(PREFIX + "Rename"),
          JOptionPane.WARNING_MESSAGE);
    }
  }

  /**
   * Gives the save file the name, in the same folder and with the save ending.
   *
   * @return The renamed file.
   * @throws IllegalArgumentException With the reason for the player, if the name is empty, has a
   *     character a file name cannot have or another save has it.
   */
  @VisibleForTesting
  static Path rename(final I18nResourceBundle bundle, final Path file, final String newName)
      throws IOException {
    final String name = newName.strip();
    if (name.isEmpty() || INVALID_NAME.matcher(name).find()) {
      throw new IllegalArgumentException(bundle.getText(PREFIX + "RenameInvalid"));
    }
    final Path renamed = file.resolveSibling(name + GameDataFileUtils.getExtension());
    // the same file, eg only the case changed on Windows, may be renamed
    if (Files.exists(renamed) && !Files.isSameFile(file, renamed)) {
      throw new IllegalArgumentException(bundle.getText(PREFIX + "RenameExists", name));
    }
    if (!Files.exists(renamed)
        || file.getFileName().toString().equals(renamed.getFileName().toString())) {
      return Files.move(file, renamed);
    }
    // only the case changed, eg on Windows: a move to the same file would do nothing
    final Path between =
        Files.createTempFile(
            file.toAbsolutePath().getParent(), "rename", GameDataFileUtils.getExtension());
    return Files.move(Files.move(file, between, StandardCopyOption.REPLACE_EXISTING), renamed);
  }

  /** Opens the folder of the chosen save in the system's file manager, the save selected. */
  private void showChosenInFolder() {
    chosen()
        .map(SavedGame::file)
        .ifPresent(
            file -> {
              try {
                if (Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE_FILE_DIR)) {
                  Desktop.getDesktop().browseFileDirectory(file.toFile());
                } else if (Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                  Desktop.getDesktop().open(file.toAbsolutePath().getParent().toFile());
                } else {
                  // no file manager to open: the player can still look it up
                  JOptionPane.showMessageDialog(this, file.toAbsolutePath().toString());
                }
              } catch (final IOException | RuntimeException e) {
                log.info("Could not open the folder of {}", file, e);
                JOptionPane.showMessageDialog(this, file.toAbsolutePath().toString());
              }
            });
  }

  /**
   * Lets the player choose a saved game on a page of the main window, as Load game of the main menu
   * does, eg for Load game on a setup screen; the page closes before the save goes to {@code load}.
   * Without the main window on screen, a file chooser asks instead.
   */
  public static void choose(final Component parent, final Consumer<Path> load) {
    MainWindowPages.getVisibleMainWindow()
        .ifPresentOrElse(
            window -> {
              final I18nResourceBundle bundle = I18nEngineFramework.get();
              final Consumer<Path> chosen =
                  save -> {
                    window.closePage();
                    load.accept(save);
                  };
              final SavedGamesPanel page =
                  new SavedGamesPanel(
                      bundle,
                      chosen,
                      () -> GameFileSelector.selectSavedGame(parent).ifPresent(chosen));
              page.setBorder(BorderFactory.createEmptyBorder(16, 32, 16, 32));
              window.showPage(
                  bundle.getText("startup.MetaSetupPanel.LoadGame"),
                  page,
                  window::closePage,
                  () -> {});
              page.refresh();
            },
            () -> GameFileSelector.selectSavedGame(parent).ifPresent(load));
  }

  /** Reads the saved games again, eg each time the page is shown. */
  void refresh() {
    showMessage(bundle.getText(PREFIX + "Searching"));
    // the rows asked for before are read only if they are in view again, then asked for again
    readingRows.clear();
    // maps installed meanwhile have their pictures
    installedMaps = newInstalledMaps();
    final Path savesFolder = ClientSetting.saveGamesFolderPath.getValueOrThrow();
    final Path autoSaveFolder = AutoSaveFileUtils.getAutoSaveFolder();
    search =
        new SwingWorker<>() {
          @Override
          protected List<SavedGame> doInBackground() {
            return findSavedGames(savesFolder, autoSaveFolder);
          }

          @Override
          protected void done() {
            if (search != this) {
              // the page was shown again meanwhile, the newer search shows its result
              return;
            }
            try {
              show(get());
            } catch (final InterruptedException e) {
              Thread.currentThread().interrupt();
            } catch (final ExecutionException e) {
              log.warn("Could not list the saved games", e);
              show(List.of());
            }
          }
        };
    search.execute();
  }

  @VisibleForTesting
  void show(final List<SavedGame> found) {
    allSavedGames.clear();
    allSavedGames.addAll(found);
    // only what the saves still on the disk tell is kept
    read.keySet().retainAll(found);
    showMatching();
    if (!shownSavedGames.isEmpty()) {
      list.requestFocusInWindow();
    }
  }

  /** Shows and counts the saves found by the search in the chosen order, the first one chosen. */
  private void showMatching() {
    final List<SavedGame> matching =
        sorted(
            matching(allSavedGames, searchField.getText()),
            SortOrder.values()[Math.max(0, sortChoice.getSelectedIndex())]);
    shownSavedGames.clear();
    shownSavedGames.addAll(matching);
    if (matching.isEmpty()) {
      showChosen();
    } else {
      list.setSelectedIndex(0);
    }
    if (allSavedGames.isEmpty()) {
      showMessage(bundle.getText(PREFIX + "Empty"));
    } else {
      cards.show(content, LIST);
    }
  }

  /** The saves whose name contains the searched text, ignoring case and surrounding spaces. */
  @VisibleForTesting
  static List<SavedGame> matching(final List<SavedGame> savedGames, final String searched) {
    final String text = searched.strip().toLowerCase(Locale.ROOT);
    return savedGames.stream()
        .filter(savedGame -> savedGame.displayName().toLowerCase(Locale.ROOT).contains(text))
        .toList();
  }

  /** The orders of the sort choice, in its order. */
  enum SortOrder {
    NEWEST,
    NAME
  }

  /** The saves newest first, or by name ignoring case, the newest first of one name. */
  @VisibleForTesting
  static List<SavedGame> sorted(final List<SavedGame> savedGames, final SortOrder order) {
    final Comparator<SavedGame> newest = Comparator.comparing(SavedGame::modified).reversed();
    return savedGames.stream()
        .sorted(
            order == SortOrder.NAME
                ? Comparator.comparing(
                        (SavedGame savedGame) -> savedGame.displayName().toLowerCase(Locale.ROOT))
                    .thenComparing(newest)
                : newest)
        .toList();
  }

  private void showMessage(final String text) {
    message.setText(text);
    cards.show(content, MESSAGE);
  }

  /** The saves of this version in both folders, newest first. */
  @VisibleForTesting
  static List<SavedGame> findSavedGames(final Path savesFolder, final Path autoSaveFolder) {
    return Stream.concat(
            listSaves(savesFolder).map(file -> SavedGame.of(file, SaveKind.SAVED)),
            listSaves(autoSaveFolder).map(file -> SavedGame.of(file, SaveKind.AUTO_SAVE)))
        .sorted(Comparator.comparing(SavedGame::modified).reversed())
        .toList();
  }

  private static Stream<Path> listSaves(final Path folder) {
    try (Stream<Path> files = Files.list(folder)) {
      // only saves of this version, not eg an old .svg save or a picture with that ending
      return files
          .filter(Files::isRegularFile)
          .filter(
              file ->
                  file.getFileName()
                      .toString()
                      .toLowerCase(Locale.ROOT)
                      .endsWith(GameDataFileUtils.getExtension()))
          .toList()
          .stream();
    } catch (final IOException e) {
      // no such folder yet: nothing has been saved
      return Stream.empty();
    }
  }

  /**
   * When a game was saved, as a player says it: "Today, 18:33", "Yesterday, 9:05", else the date
   * and time.
   */
  @VisibleForTesting
  static String whenSaved(
      final I18nResourceBundle bundle,
      final Instant saved,
      final LocalDate today,
      final ZoneId zone) {
    final ZonedDateTime savedAt = saved.atZone(zone);
    final String time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(savedAt);
    if (savedAt.toLocalDate().equals(today)) {
      return bundle.getText(PREFIX + "Today", time);
    }
    if (savedAt.toLocalDate().equals(today.minusDays(1))) {
      return bundle.getText(PREFIX + "Yesterday", time);
    }
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .format(savedAt);
  }

  private static ExecutorService newReader(final String name) {
    return Executors.newSingleThreadExecutor(
        runnable -> {
          final Thread thread = new Thread(runnable, name);
          thread.setDaemon(true);
          return thread;
        });
  }

  enum SaveKind {
    SAVED,
    AUTO_SAVE
  }

  /** A save file, when it was written, how large it is and whether the game saved it itself. */
  record SavedGame(Path file, FileTime modified, long size, SaveKind kind) {
    static SavedGame of(final Path file, final SaveKind kind) {
      return new SavedGame(file, lastModified(file), size(file), kind);
    }

    private static FileTime lastModified(final Path file) {
      try {
        return Files.getLastModifiedTime(file);
      } catch (final IOException e) {
        return FileTime.fromMillis(0);
      }
    }

    private static long size(final Path file) {
      try {
        return Files.size(file);
      } catch (final IOException e) {
        return 0;
      }
    }

    /** The file name without the save game extension, eg "Global 1940" of "Global 1940.tsvg". */
    String name() {
      final String fileName = file.getFileName().toString();
      return fileName.substring(0, fileName.length() - GameDataFileUtils.getExtension().length());
    }

    /**
     * The name to show: an auto save's file name says when it was saved, in words, eg "Before end
     * turn" for "autosaveBeforeEndTurn"; the player's own saves keep their name.
     */
    String displayName() {
      return kind == SaveKind.AUTO_SAVE ? readableAutoSaveName(name()) : name();
    }
  }

  /** "autosaveAfterGermansCombatMove" becomes "After germans combat move". */
  @VisibleForTesting
  static String readableAutoSaveName(final String autoSaveName) {
    final String words =
        autoSaveName
            .replaceAll("(?i)autosave", " ")
            .replaceAll("([a-z])([A-Z])", "$1 $2")
            .replace('_', ' ')
            .strip()
            .replaceAll("\\s+", " ")
            .toLowerCase(Locale.ROOT);
    return words.isEmpty()
        ? autoSaveName
        : Character.toUpperCase(words.charAt(0)) + words.substring(1);
  }

  /**
   * A save in the view: in the list its name large and bold with when, how and how large it was
   * saved below; with pictures and as a tile also its map's picture and the game and round, once
   * the save is read (only those the list paints are read).
   */
  private final class SavedGameRenderer implements ListCellRenderer<SavedGame> {
    private final MapBrowserView view;
    private final MapPreviews pictures;
    private final JLabel name;
    private final JLabel game = new JLabel();
    private final JLabel when = new JLabel();
    private final Picture cellPicture;
    private final JPanel cell;

    SavedGameRenderer(final MapBrowserView view) {
      this.view = view;
      pictures = view == MapBrowserView.TILES ? tilePictures : rowPictures;
      cellPicture = new Picture();
      name = new JLabelBuilder().bold().adjustFontSize(view == MapBrowserView.LIST ? 0 : 1).build();
      cell = view == MapBrowserView.LIST ? newSlimRow() : newCellWithPicture();
    }

    /**
     * As the map browser's compact list: one slim line, the name on the left, when, how and how
     * large it was saved on the right.
     */
    private JPanel newSlimRow() {
      final JPanel row = new JPanel(new BorderLayout(16, 0));
      row.add(name, BorderLayout.CENTER);
      row.add(when, BorderLayout.EAST);
      row.setBorder(
          BorderFactory.createCompoundBorder(
              BorderFactory.createMatteBorder(0, 0, 1, 0, LookAndFeel.getSeparatorColor()),
              BorderFactory.createEmptyBorder(PADDING, 12, PADDING, 12)));
      return row;
    }

    /** The map's picture with the name, the game and when it was saved beside or below it. */
    private JPanel newCellWithPicture() {
      final JPanel texts = new JPanel(new GridLayout(0, 1, 0, 4));
      texts.setOpaque(false);
      texts.add(name);
      texts.add(game);
      texts.add(when);
      final JPanel withPicture =
          new JPanel(
              view == MapBrowserView.TILES ? new BorderLayout(0, 6) : new BorderLayout(14, 0));
      withPicture.add(
          cellPicture, view == MapBrowserView.TILES ? BorderLayout.NORTH : BorderLayout.WEST);
      withPicture.add(texts, BorderLayout.CENTER);
      withPicture.setBorder(
          view == MapBrowserView.TILES
              ? BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, PADDING)
              : BorderFactory.createCompoundBorder(
                  BorderFactory.createMatteBorder(0, 0, 1, 0, LookAndFeel.getSeparatorColor()),
                  BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, 18)));
      return withPicture;
    }

    /** The size of every cell of the views with pictures. */
    Dimension getCellSize() {
      name.setText(" ");
      game.setText(" ");
      when.setText(" ");
      return cell.getPreferredSize();
    }

    @Override
    public Component getListCellRendererComponent(
        final JList<? extends SavedGame> jlist,
        final SavedGame savedGame,
        final int index,
        final boolean isSelected,
        final boolean cellHasFocus) {
      name.setText(savedGame.displayName());
      when.setText(detailsOf(savedGame));
      if (view != MapBrowserView.LIST) {
        requestDetails(savedGame, ROW_READER, readingRows, SavedGamesPanel.this::isRowInView);
        final Optional<SaveDetails> known = read.getOrDefault(savedGame, Optional.empty());
        // a space keeps the row's height while the save is read
        game.setText(
            known
                .map(
                    saveDetails ->
                        saveDetails.gameName()
                            + SEPARATOR
                            + bundle.getText(PREFIX + "Round", saveDetails.round()))
                .orElse(" "));
        cellPicture.showPicture(known.map(SaveDetails::previewUrl).orElse(""));
      }
      final Color secondary =
          isSelected ? jlist.getSelectionForeground() : LookAndFeel.getSecondaryTextColor();
      cell.setBackground(isSelected ? jlist.getSelectionBackground() : jlist.getBackground());
      name.setForeground(isSelected ? jlist.getSelectionForeground() : jlist.getForeground());
      game.setForeground(secondary);
      when.setForeground(secondary);
      return cell;
    }

    /**
     * The map's picture in the size of the view's previews; one for all cells, as a renderer paints
     * each cell with the same components.
     */
    private final class Picture extends JComponent {
      @Serial private static final long serialVersionUID = 1L;
      private String url = "";

      Picture() {
        setPreferredSize(
            new Dimension(pictures.getSize().getWidth(), pictures.getSize().getHeight()));
      }

      /** The picture of the next cell to paint, as a URL for the previews; "" for none. */
      void showPicture(final String pictureUrl) {
        url = pictureUrl;
      }

      @Override
      protected void paintComponent(final Graphics g) {
        MapPreviewBox.paintPreview(
            (Graphics2D) g,
            pictures,
            url,
            new Rectangle(0, 0, getWidth(), getHeight()),
            list::repaint);
      }
    }
  }
}
