package games.strategy.triplea.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.data.Change;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.events.GameDataChangeListener;
import games.strategy.engine.delegate.IDelegateBridge;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.triplea.ui.ObjectiveSections.Objective;
import games.strategy.triplea.ui.ObjectiveSections.Section;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.HierarchyEvent;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.triplea.swing.JLabelBuilder;
import org.triplea.swing.ScrollableJPanel;
import org.triplea.swing.SwingAction;
import org.triplea.swing.WrappingText;

/**
 * The objectives of all players as a list that wraps at the width of the side panel: a heading per
 * section of the map's objectives.properties (with the nation's flag when the section is one), and
 * per objective its text, whether it is met now and the PUs it pays.
 */
class ObjectivePanel extends JPanel implements GameDataChangeListener {
  private static final long serialVersionUID = 3759819236905645520L;
  private static final Duration RELOAD_INTERVAL = Duration.ofSeconds(10);
  private final ObjectiveSections objectives;
  // one test of the objectives at a time, once a change came too soon after the last one
  private final Timer recheck = newRecheckTimer();
  private final UiContext uiContext;
  private final JPanel list = new JPanel();
  private GameData gameData;
  private IDelegateBridge dummyDelegate;
  private volatile boolean isDirty = true;
  private Instant timestamp = Instant.EPOCH;

  ObjectivePanel(final GameData data, final UiContext uiContext) {
    gameData = data;
    dummyDelegate = new ObjectiveDummyDelegateBridge(data);
    this.uiContext = uiContext;
    objectives =
        new ObjectiveSections(
            new ObjectiveProperties(uiContext.getResourceLoader()).entrySet(), data);
    initLayout();
    gameData.addDataChangeListener(this);
  }

  private Timer newRecheckTimer() {
    final Timer timer = new Timer(0, e -> reloadIfDue());
    timer.setRepeats(false);
    return timer;
  }

  public boolean isEmpty() {
    return objectives.isEmpty();
  }

  public void removeDataChangeListener() {
    gameData.removeDataChangeListener(this);
  }

  private void initLayout() {
    setLayout(new BorderLayout());
    final JButton refresh = new JButton(SwingAction.of("Refresh objectives", e -> reload()));
    LookAndFeel.setBorderlessButtonStyle(refresh);
    LookAndFeel.setSmallStyle(refresh);
    final JPanel top = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
    top.add(refresh);
    add(top, BorderLayout.NORTH);

    list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
    list.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
    // tracks the viewport's width, so the texts wrap instead of scrolling sideways
    final ScrollableJPanel content = new ScrollableJPanel();
    content.setLayout(new BorderLayout());
    content.add(list, BorderLayout.NORTH);
    final JScrollPane scroll =
        new JScrollPane(
            content,
            ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    scroll.setBorder(BorderFactory.createEmptyBorder());
    add(scroll, BorderLayout.CENTER);
    // the objectives are tested only while the tab shows, as the old table did when painted
    addHierarchyListener(
        e -> {
          if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
            reloadIfDue();
          }
        });
  }

  public void setGameData(final GameData data) {
    dummyDelegate = new ObjectiveDummyDelegateBridge(data);
    gameData.removeDataChangeListener(this);
    gameData = data;
    gameData.addDataChangeListener(this);
    gameDataChanged(null);
  }

  @Override
  public void gameDataChanged(final Change change) {
    isDirty = true;
    SwingUtilities.invokeLater(this::reloadIfDue);
  }

  /**
   * Do not test the objectives too often, or else it will slow the game down seriously; a change
   * within the limit is tested once the limit is over, so the tab does not stay out of date.
   */
  private void reloadIfDue() {
    if (!isDirty || !isShowing()) {
      return;
    }
    final Duration wait = untilDue(timestamp, Instant.now());
    if (wait.isNegative()) {
      reload();
    } else if (!recheck.isRunning()) {
      recheck.setInitialDelay((int) wait.toMillis() + 1);
      recheck.start();
    }
  }

  /** How long after {@code now} the objectives may be tested again; negative once they may. */
  @VisibleForTesting
  static Duration untilDue(final Instant lastReload, final Instant now) {
    return Duration.between(now, lastReload.plus(RELOAD_INTERVAL));
  }

  private void reload() {
    final List<Section> sections;
    try (GameData.Unlocker ignored = gameData.acquireReadLock()) {
      sections = objectives.evaluate(dummyDelegate);
    }
    isDirty = false;
    timestamp = Instant.now();
    list.removeAll();
    sections.forEach(section -> addSection(section, list));
    list.revalidate();
    list.repaint();
  }

  /** A section of the map's objectives as a heading, eg "Victory_Conditions" as words. */
  @VisibleForTesting
  static String sectionTitle(final String name) {
    return name.replace('_', ' ');
  }

  private void addSection(final Section section, final JPanel target) {
    final JLabel title = LookAndFeel.newSectionLabel(sectionTitle(section.name()));
    final GamePlayer player = gameData.getPlayerList().getPlayerId(section.name());
    if (player != null) {
      title.setIcon(new ImageIcon(uiContext.getFlagImageFactory().getSmallFlag(player)));
    }
    final JLabel count =
        JLabelBuilder.builder()
            .text(section.metCount() + " of " + section.objectives().size() + " met")
            .foregroundColor(LookAndFeel.getSecondaryTextColor())
            .build();
    final JPanel heading = newHeading(title, count);
    final int gapAbove = target.getComponentCount() == 0 ? 4 : 16;
    heading.setBorder(BorderFactory.createEmptyBorder(gapAbove, 4, 6, 4));
    target.add(heading);
    section.objectives().forEach(objective -> target.add(newObjectiveCard(objective)));
  }

  /**
   * The section's title with the count below it, so that neither is cut at the side panel's
   * narrowest; beside each other they did not fit there.
   */
  @VisibleForTesting
  static JPanel newHeading(final JLabel title, final JLabel count) {
    final JPanel heading = new JPanel(new BorderLayout(0, 2));
    heading.add(title, BorderLayout.NORTH);
    heading.add(count, BorderLayout.SOUTH);
    return heading;
  }

  /** The mark, the wrapping text with the status in words below it, the reward on the right. */
  private static JComponent newObjectiveCard(final Objective objective) {
    final JLabel mark = newMark(objective);
    final JLabel status =
        JLabelBuilder.builder()
            .text(objective.status())
            .adjustFontSize(-1)
            .foregroundColor(
                objective.met()
                    ? LookAndFeel.getAccentColor()
                    : LookAndFeel.getSecondaryTextColor())
            .build();
    final JPanel texts = new JPanel(new BorderLayout(0, 2));
    texts.setOpaque(false);
    texts.add(new WrappingText(objective.text()), BorderLayout.CENTER);
    texts.add(status, BorderLayout.SOUTH);
    final JPanel card = new JPanel(new BorderLayout(8, 0));
    LookAndFeel.setCardStyle(card);
    card.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
    card.add(mark, BorderLayout.WEST);
    card.add(texts, BorderLayout.CENTER);
    if (!objective.reward().isEmpty()) {
      final JLabel reward = JLabelBuilder.builder().text(objective.reward()).bold().build();
      reward.setVerticalAlignment(SwingConstants.TOP);
      card.add(reward, BorderLayout.EAST);
    }
    final JPanel gap = new JPanel(new BorderLayout());
    gap.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
    gap.add(card);
    return gap;
  }

  /**
   * A met objective's check in a disc of the accent color, a calm ring for one not met; painted, as
   * the ✓ and ○ glyphs are missing from some fonts. A bit larger than the text, level with its
   * first line.
   */
  @VisibleForTesting
  static JLabel newMark(final Objective objective) {
    final int size = new JLabel().getFont().getSize() + 4;
    final JLabel mark =
        new JLabel(
            objective.met()
                ? MarkIcon.newCheckInDisc(LookAndFeel.getAccentColor(), size)
                : MarkIcon.newRing(LookAndFeel.getSecondaryTextColor(), size));
    mark.setVerticalAlignment(SwingConstants.TOP);
    mark.getAccessibleContext().setAccessibleName(objective.met() ? "Met" : "Not met");
    return mark;
  }
}
