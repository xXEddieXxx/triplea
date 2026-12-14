package games.strategy.triplea.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.triplea.ui.panels.map.MapPanel;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.Serial;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.JLabelBuilder;
import org.triplea.swing.SwingComponents;
import org.triplea.swing.WrappingText;

/** Abstract superclass for all action panels. */
public abstract class ActionPanel extends JPanel {
  @Serial private static final long serialVersionUID = -5954576036704958641L;
  // the side panel less the borders around the buttons
  private static final int SIDE_PANEL_BUTTONS_WIDTH = TripleAFrame.SIDE_PANEL_WIDTH - 20;
  private static final int BUTTON_GAP = 8;
  // the phase's title, eg "Germans Tech Roll", as a heading over what to do in it; it wraps, so
  // it stays readable in a narrow side panel
  protected final WrappingText actionLabel = newTitle();

  @Getter(AccessLevel.PROTECTED)
  protected final MapPanel map;

  /** Refreshes the action panel. */
  protected final Runnable refresh =
      () -> SwingUtilities.invokeLater(() -> SwingComponents.redraw(this));

  @Getter(AccessLevel.PROTECTED)
  private final GameData data;

  @Getter(AccessLevel.PROTECTED)
  private GamePlayer currentPlayer;

  /** Called when the history panel shows used to disable the panel temporarily. */
  @Setter @Getter private boolean active;

  private CountDownLatch latch;
  private final Object latchLock = new Object();

  protected ActionPanel(final GameData data, final MapPanel map) {
    this.data = data;
    this.map = map;
    setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
    setBorder(BorderFactory.createEmptyBorder(10, 7, 8, 7));
    setMinimumSize(new Dimension(240, 0));
  }

  protected ActionPanel(final TripleAFrame frame) {
    this(frame.getMapPanel().getData(), frame.getMapPanel());
  }

  @VisibleForTesting
  static WrappingText newTitle() {
    final WrappingText title =
        new WrappingText(font -> font.deriveFont(Font.BOLD, font.getSize2D() + 2));
    title.setBorder(BorderFactory.createEmptyBorder(0, 5, 8, 0));
    return title;
  }

  /**
   * Creates a label suitable for showing text directly in the action panel. This allows for
   * consistent indentation between different panels without requiring other non-label component to
   * be indented.
   */
  public static JLabel createIndentedLabel() {
    return new JLabelBuilder().border(BorderFactory.createEmptyBorder(0, 5, 0, 0)).build();
  }

  /**
   * The buttons that go on in this phase (eg Buy and Done), of equal width, side by side when their
   * text fits the width the side panel gives them, else one below the other, as a block of this
   * panel, where the panel adds it. The choice follows the side panel when the player resizes it.
   */
  protected static JPanel newButtonRow(final JButton... buttons) {
    final GridLayout grid =
        new GridLayout(0, columnsFor(buttons, SIDE_PANEL_BUTTONS_WIDTH), BUTTON_GAP, 6);
    final JPanel row = new JPanel(grid);
    row.setBorder(BorderFactory.createEmptyBorder(0, 5, 6, 0));
    for (final JButton button : buttons) {
      row.add(button);
    }
    fitHeight(row);
    row.setAlignmentX(LEFT_ALIGNMENT);
    row.addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(final ComponentEvent e) {
            final Insets insets = row.getInsets();
            final int columns = columnsFor(buttons, row.getWidth() - insets.left - insets.right);
            if (columns != grid.getColumns()) {
              grid.setColumns(columns);
              fitHeight(row);
              row.revalidate();
            }
          }
        });
    return row;
  }

  /** All buttons in one row when they fit the width at the width of the widest, else one each. */
  @VisibleForTesting
  static int columnsFor(final JButton[] buttons, final int width) {
    final int widest =
        Arrays.stream(buttons).mapToInt(button -> button.getPreferredSize().width).max().orElse(0);
    final boolean sideBySide = widest * buttons.length + BUTTON_GAP * (buttons.length - 1) <= width;
    return sideBySide ? buttons.length : 1;
  }

  /** As high as the buttons, also in a panel that hands out its spare height. */
  private static void fitHeight(final JPanel row) {
    row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
  }

  /**
   * Wait for another thread to call release. If the thread is interrupted, we will return silently.
   *
   * <p>A memory barrier will be crossed both on entering and before exiting this method.
   *
   * <p>This method will return in the event of the game shutting down.
   */
  protected void waitForRelease() {
    if (Thread.currentThread().isInterrupted()) {
      release();
      return;
    }
    synchronized (latchLock) {
      if (latch != null) {
        throw new IllegalStateException("Latch not null");
      }
      latch = new CountDownLatch(1);
      map.getUiContext().addShutdownLatch(latch);
    }
    try {
      latch.await();
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      release();
    }
    synchronized (latchLock) {
      // cross a memory barrier
    }
  }

  /**
   * Release the latch acquired by waitOnNewLatch().
   *
   * <p>This method will be crossed on entering this method.
   */
  protected void release() {
    synchronized (latchLock) {
      // not set up yet
      // this is ok as we set up in one thread and wait in another
      // if the release happens too early, the user will be able to press done again
      if (latch == null) {
        return;
      }
      map.getUiContext().removeShutdownLatch(latch);
      latch.countDown();
      latch = null;
    }
  }

  public void display(final GamePlayer player) {
    currentPlayer = player;
    setActive(true);
  }

  protected JButton createDoneButton() {
    final JButton doneButton =
        new JButtonBuilder()
            .title("Done")
            .actionListener(this::performDone)
            .toolTip(ActionButtonsPanel.DONE_BUTTON_TOOLTIP)
            .build();
    // "Done" ends the phase, the step new players most often look for
    LookAndFeel.setPrimaryButtonStyle(doneButton);
    return doneButton;
  }

  /**
   * Executes the appropriate action when a user clicks the 'done' button. Typically, this will be
   * to end the current turn phase. If the turn phase ends in some other way than a button click,
   * then this should be a no-op. For example, battle phase ends when all battles have been fought
   * and not when the user clicks done (there is no done button during the battle phase).
   */
  public abstract void performDone();
}
