package games.strategy.engine.lobby.client.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.map.download.MapPreviewBox;
import games.strategy.engine.framework.map.download.MapPreviews;
import games.strategy.engine.framework.map.download.MapPreviews.Size;
import games.strategy.engine.framework.map.file.system.loader.InstalledMap;
import games.strategy.engine.framework.map.file.system.loader.InstalledMapsListing;
import games.strategy.engine.framework.startup.ui.Pill;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.Serial;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import lombok.extern.slf4j.Slf4j;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.JLabelBuilder;
import org.triplea.swing.SwingComponents;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;

/**
 * A list of {@link LobbyCard}s in sections, each under a heading with the number of its entries, eg
 * "OPEN GAMES · 3" above "RUNNING · 12": the games of the lobby, and the games, friends and nations
 * of the cross-platform server. A list of several sections has a bar above it with a search and one
 * filter per section, and one to hide the entries that need a password while there are any. The
 * selected entry stays selected when the entries change, as lobbies update all the time.
 */
@Slf4j
public final class CardList extends JPanel {
  @Serial private static final long serialVersionUID = 3924407151837602219L;

  private static final String LIST = "list";
  private static final String EMPTY = "empty";
  private static final String NO_MATCH = "noMatch";

  /** Smaller than in the maps window: the entries of a lobby are many and change often. */
  private static final Dimension PICTURE_SIZE = new Dimension(96, 54);

  private final List<String> sections;
  private final transient @Nullable MapPreviews previews;
  private final DefaultListModel<LobbyCard> model = new DefaultListModel<>();
  private final JList<LobbyCard> list = new JList<>(model);
  private final transient CardRenderer renderer;
  private final JTextField search = new JTextField(16);
  private final List<JToggleButton> sectionFilters;
  private final JToggleButton hidePassworded = newFilter("Hide password games");
  private final CardLayout pages = new CardLayout();
  private final JPanel content = new JPanel(pages);
  private final transient List<Consumer<Optional<LobbyCard>>> selectionListeners =
      new ArrayList<>();
  private transient List<LobbyCard> cards = List.of();
  private transient List<LobbyCard> shown = List.of();
  private transient Map<Integer, Long> sectionSizes = Map.of();
  // the pictures of the installed maps by the name of the map and of its games
  private transient Map<String, String> pictureUrls = Map.of();
  private @Nullable String selectedId;
  // the list empties and fills again whenever an entry changes; that is no selection by the player
  private boolean listChanging;

  private CardList(
      final List<String> sections, final String emptyText, final @Nullable MapPreviews previews) {
    super(new BorderLayout(0, 8));
    this.sections = List.copyOf(sections);
    this.previews = previews;
    // after the previews, which its picture reads
    renderer = new CardRenderer();
    sectionFilters = sections.stream().map(CardList::newFilter).toList();
    sectionFilters.forEach(filter -> filter.setSelected(true));

    list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    list.setCellRenderer(renderer);
    list.addListSelectionListener(
        e -> {
          if (!listChanging) {
            selectedId = getSelected().map(LobbyCard::id).orElse(null);
            fireSelection();
          }
        });
    // a search and filters only for a list of several sections
    if (sections.size() >= 2) {
      add(newFilterBar(), BorderLayout.NORTH);
    }
    content.add(SwingComponents.newJScrollPane(list), LIST);
    content.add(newMessage(emptyText), EMPTY);
    content.add(newNoMatch(), NO_MATCH);
    add(content, BorderLayout.CENTER);
    showCards();
  }

  /**
   * A list whose entries show the picture of their map, eg games.
   *
   * @param pictureUrls Reads the pictures of the installed maps, by the names of the maps and their
   *     games as {@link InstalledMapsListing#normalizeName} writes them; called in the background.
   */
  public static CardList newWithPictures(
      final List<String> sections,
      final String emptyText,
      final Supplier<Map<String, String>> pictureUrls) {
    final CardList cardList = new CardList(sections, emptyText, new MapPreviews(Size.ROW));
    CompletableFuture.supplyAsync(pictureUrls)
        .whenComplete(
            (urls, error) -> {
              if (error == null) {
                SwingUtilities.invokeLater(() -> cardList.showPictures(urls));
              } else {
                log.info("The installed maps could not be read, the list shows no pictures", error);
              }
            });
    return cardList;
  }

  /** A list whose entries have no picture, eg friends. */
  public static CardList newPlain(final List<String> sections, final String emptyText) {
    return new CardList(sections, emptyText, null);
  }

  /** The preview pictures of the installed maps, for {@link #newWithPictures}. */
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

  private void showPictures(final Map<String, String> urls) {
    pictureUrls = urls;
    list.repaint();
  }

  /** Shows these entries, in the order given within each section. */
  public void setCards(final List<LobbyCard> newCards) {
    cards = List.copyOf(newCards);
    showCards();
  }

  private void showCards() {
    final List<LobbyCard> matching = filter().apply(cards);
    hidePassworded.setVisible(
        hidePassworded.isSelected() || cards.stream().anyMatch(LobbyCard::passworded));
    pages.show(content, cards.isEmpty() ? EMPTY : matching.isEmpty() ? NO_MATCH : LIST);
    if (matching.equals(shown)) {
      return;
    }
    shown = matching;
    sectionSizes =
        shown.stream().collect(Collectors.groupingBy(LobbyCard::section, Collectors.counting()));
    listChanging = true;
    try {
      model.clear();
      model.addAll(shown);
      IntStream.range(0, shown.size())
          .filter(index -> shown.get(index).id().equals(selectedId))
          .findFirst()
          .ifPresentOrElse(
              list::setSelectedIndex,
              () -> {
                // the selected entry is gone
                list.clearSelection();
                selectedId = null;
              });
    } finally {
      listChanging = false;
    }
    fireSelection();
  }

  private Filter filter() {
    return new Filter(
        search.getText(),
        IntStream.range(0, sectionFilters.size())
            .filter(section -> !sectionFilters.get(section).isSelected())
            .boxed()
            .collect(Collectors.toSet()),
        hidePassworded.isSelected());
  }

  /** What the player wants to see of the entries; they come back section by section. */
  @VisibleForTesting
  record Filter(String search, Set<Integer> hiddenSections, boolean hidePassworded) {
    List<LobbyCard> apply(final List<LobbyCard> cards) {
      return cards.stream()
          .filter(card -> !hiddenSections.contains(card.section()))
          .filter(card -> !(hidePassworded && card.passworded()))
          .filter(card -> card.matches(search))
          .sorted(Comparator.comparingInt(LobbyCard::section))
          .toList();
    }
  }

  private void fireSelection() {
    final Optional<LobbyCard> selected = getSelected();
    selectionListeners.forEach(listener -> listener.accept(selected));
  }

  /** Calls the listener with the selected entry whenever it changes, also when only its texts. */
  public void addSelectionListener(final Consumer<Optional<LobbyCard>> listener) {
    selectionListeners.add(listener);
  }

  public Optional<LobbyCard> getSelected() {
    return Optional.ofNullable(list.getSelectedValue());
  }

  /** The list itself, eg for the mouse: a double click, a menu. */
  public JList<LobbyCard> getList() {
    return list;
  }

  /**
   * The entry at a point of the list, eg of a click; none on the heading of a section, which is
   * painted with the first entry below it, and none below the last entry.
   */
  Optional<LobbyCard> cardAt(final Point point) {
    final int index = list.locationToIndex(point);
    if (index < 0) {
      return Optional.empty();
    }
    final Rectangle card = list.getCellBounds(index, index);
    final int headingHeight = isFirstOfSection(index) ? renderer.headingHeight() : 0;
    return new Rectangle(card.x, card.y + headingHeight, card.width, card.height - headingHeight)
            .contains(point)
        ? Optional.of(model.get(index))
        : Optional.empty();
  }

  private boolean isFirstOfSection(final int index) {
    return index <= 0 || model.get(index - 1).section() != model.get(index).section();
  }

  private JComponent newFilterBar() {
    search.putClientProperty("JTextField.placeholderText", "Search");
    search.putClientProperty("JTextField.showClearButton", true);
    search.setMaximumSize(search.getPreferredSize());
    search
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(final DocumentEvent e) {
                showCards();
              }

              @Override
              public void removeUpdate(final DocumentEvent e) {
                showCards();
              }

              @Override
              public void changedUpdate(final DocumentEvent e) {
                showCards();
              }
            });
    final Box bar = Box.createHorizontalBox();
    bar.add(search);
    Stream.concat(sectionFilters.stream(), Stream.of(hidePassworded))
        .forEach(
            filter -> {
              filter.addActionListener(e -> showCards());
              bar.add(Box.createHorizontalStrut(8));
              bar.add(filter);
            });
    bar.add(Box.createHorizontalGlue());
    return bar;
  }

  private static JToggleButton newFilter(final String text) {
    final JToggleButton filter = new JToggleButton(text);
    filter.putClientProperty("JButton.buttonType", "roundRect");
    LookAndFeel.setSmallStyle(filter);
    filter.setFocusPainted(false);
    return filter;
  }

  private static JLabel newMessage(final String text) {
    final JLabel message = new JLabel(text, SwingConstants.CENTER);
    message.setForeground(LookAndFeel.getSecondaryTextColor());
    return message;
  }

  /** Entries there are, but the search and the filters hide them all: says so, with the way out. */
  private JComponent newNoMatch() {
    final JButton reset = new JButtonBuilder("Reset filters").actionListener(this::reset).build();
    final JPanel noMatch = new JPanel(new GridBagLayout());
    noMatch.add(
        newMessage("Nothing matches the search and the filters."),
        new GridBagConstraintsBuilder(0, 0).build());
    noMatch.add(reset, new GridBagConstraintsBuilder(0, 1).insets(10, 0, 0, 0).build());
    return noMatch;
  }

  private void reset() {
    sectionFilters.forEach(filter -> filter.setSelected(true));
    hidePassworded.setSelected(false);
    search.setText("");
    showCards();
  }

  /** A label for texts of a server, eg a game's comments: never read as HTML. */
  private static JLabel withoutHtml(final JLabel label) {
    label.putClientProperty("html.disable", Boolean.TRUE);
    return label;
  }

  /** An entry as a card, below the heading of its section if it is the first one of it. */
  private final class CardRenderer implements ListCellRenderer<LobbyCard> {
    private final JLabel heading = LookAndFeel.newSectionLabel("");
    private final JLabel title = withoutHtml(new JLabelBuilder().bold().adjustFontSize(2).build());
    private final JLabel details = withoutHtml(new JLabel());
    private final JLabel comments = withoutHtml(new JLabel());
    private final JLabel side = withoutHtml(new JLabel());
    private final Box pills = Box.createHorizontalBox();
    private final Picture picture = new Picture();
    private final JPanel card = new JPanel(new BorderLayout(14, 0));
    private final JPanel cell = new JPanel(new BorderLayout());

    CardRenderer() {
      final JPanel line = new JPanel(new BorderLayout());
      line.setOpaque(false);
      line.add(pills, BorderLayout.WEST);
      line.add(details, BorderLayout.CENTER);
      final JPanel stack = new JPanel(new BorderLayout(0, 4));
      stack.setOpaque(false);
      stack.add(title, BorderLayout.NORTH);
      stack.add(line, BorderLayout.CENTER);
      stack.add(comments, BorderLayout.SOUTH);
      side.setVerticalAlignment(SwingConstants.TOP);
      card.add(atTop(picture), BorderLayout.WEST);
      card.add(atTop(stack), BorderLayout.CENTER);
      card.add(side, BorderLayout.EAST);
      card.setBorder(
          BorderFactory.createCompoundBorder(
              BorderFactory.createMatteBorder(0, 0, 1, 0, LookAndFeel.getSeparatorColor()),
              BorderFactory.createEmptyBorder(10, 14, 10, 14)));
      heading.setBorder(BorderFactory.createEmptyBorder(14, 14, 6, 14));
      cell.add(heading, BorderLayout.NORTH);
      cell.add(card, BorderLayout.CENTER);
    }

    int headingHeight() {
      return heading.getPreferredSize().height;
    }

    /** Keeps the height the content wants, at the top of a taller card. */
    private static JComponent atTop(final JComponent content) {
      final JPanel holder = new JPanel(new BorderLayout());
      holder.setOpaque(false);
      holder.add(content, BorderLayout.NORTH);
      holder.setVisible(content.isVisible());
      return holder;
    }

    @Override
    public Component getListCellRendererComponent(
        final JList<? extends LobbyCard> cardList,
        final LobbyCard shownCard,
        final int index,
        final boolean isSelected,
        final boolean cellHasFocus) {
      heading.setVisible(isFirstOfSection(index));
      heading.setText(
          (sections.get(shownCard.section())
                  + "  ·  "
                  + sectionSizes.getOrDefault(shownCard.section(), 0L))
              .toUpperCase(Locale.ROOT));
      picture.url =
          shownCard.maps().stream()
              .map(InstalledMapsListing::normalizeName)
              .map(pictureUrls::get)
              .filter(Objects::nonNull)
              .findFirst()
              .orElse("");
      title.setText(shownCard.title());
      details.setText(shownCard.details());
      comments.setText(shownCard.comments());
      comments.setVisible(!shownCard.comments().isBlank());
      side.setText(shownCard.side());
      pills.removeAll();
      if (!shownCard.status().isBlank()) {
        addPill(
            shownCard.highlighted()
                ? Pill.newAccented(shownCard.status().toUpperCase(Locale.ROOT))
                : Pill.newQuiet(shownCard.status().toUpperCase(Locale.ROOT)));
      }
      // a word, not a lock symbol: not every font of the systems has one
      Stream.concat(
              shownCard.passworded() ? Stream.of("Password") : Stream.<String>empty(),
              shownCard.tags().stream())
          .forEach(tag -> addPill(Pill.newQuiet(tag.toUpperCase(Locale.ROOT))));

      final Color secondary = LookAndFeel.getSecondaryTextColor();
      final Color foreground =
          isSelected ? cardList.getSelectionForeground() : cardList.getForeground();
      title.setForeground(foreground);
      Stream.of(details, comments, side)
          .forEach(label -> label.setForeground(isSelected ? foreground : secondary));
      card.setBackground(isSelected ? cardList.getSelectionBackground() : cardList.getBackground());
      cell.setBackground(cardList.getBackground());
      return cell;
    }

    private void addPill(final Pill pill) {
      pills.add(pill);
      pills.add(Box.createHorizontalStrut(6));
    }
  }

  /**
   * The picture of an entry's map; one for all cards, as a renderer paints each card with the same
   * components. A list without pictures does not show it.
   */
  private final class Picture extends JComponent {
    @Serial private static final long serialVersionUID = -5412309915276208852L;
    private String url = "";

    Picture() {
      setPreferredSize(PICTURE_SIZE);
      setVisible(previews != null);
    }

    @Override
    protected void paintComponent(final Graphics g) {
      if (previews != null) {
        MapPreviewBox.paintPreview(
            (Graphics2D) g,
            previews,
            url,
            new Rectangle(0, 0, getWidth(), getHeight()),
            list::repaint);
      }
    }
  }
}
