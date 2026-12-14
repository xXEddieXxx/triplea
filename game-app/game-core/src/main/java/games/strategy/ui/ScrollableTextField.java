package games.strategy.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.system.SystemProperties;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.UIManager;
import org.triplea.swing.IntTextField;
import org.triplea.swing.IntTextFieldChangeListener;

/**
 * A UI component that displays a scrollable text field for inputting integers. Four buttons are
 * provided to change the text field value: set maximum value, increment value, decrement value, and
 * set minimum value.
 */
public class ScrollableTextField extends JPanel {
  private static final long serialVersionUID = 6940592988573672224L;

  /** Room between the field and its buttons, and between the two pairs of buttons. */
  private static final int GAP = 4;

  private final IntTextField text;
  private final JButton upButton;
  private final JButton downButton;
  private final JButton maxButton;
  private final JButton minButton;
  private final List<ScrollableTextFieldListener> listeners = new ArrayList<>();

  public ScrollableTextField(final int minVal, final int maxVal) {
    text = new IntTextField(minVal, maxVal);
    setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));
    add(text);
    Insets inset = new Insets(0, 0, 0, 0);
    if (SystemProperties.isMac()) {
      inset = new Insets(2, 0, 2, 0);
    }
    upButton = newButton(ArrowIcon.UP, "One more");
    final Action incrementAction =
        new AbstractAction("inc") {
          private static final long serialVersionUID = 2125871167112459475L;

          @Override
          public void actionPerformed(final ActionEvent e) {
            if (text.isEnabled()) {
              text.setValue(text.getValue() + 1);
              setWidgetActivation();
            }
          }
        };
    upButton.addActionListener(incrementAction);
    upButton.setMargin(inset);
    downButton = newButton(ArrowIcon.DOWN, "One less");
    downButton.setMargin(inset);
    final Action decrementAction =
        new AbstractAction("dec") {
          private static final long serialVersionUID = 787758939168986726L;

          @Override
          public void actionPerformed(final ActionEvent e) {
            if (text.isEnabled()) {
              text.setValue(text.getValue() - 1);
              setWidgetActivation();
            }
          }
        };
    downButton.addActionListener(decrementAction);
    maxButton = newButton(ArrowIcon.MAX, "As many as possible");
    maxButton.setMargin(inset);
    final Action maxAction =
        new AbstractAction("max") {
          private static final long serialVersionUID = -3899827439573519512L;

          @Override
          public void actionPerformed(final ActionEvent e) {
            if (text.isEnabled()) {
              text.setValue(text.getMax());
              setWidgetActivation();
            }
          }
        };
    maxButton.addActionListener(maxAction);
    minButton = newButton(ArrowIcon.MIN, "None");
    minButton.setMargin(inset);
    final Action minAction =
        new AbstractAction("min") {
          private static final long serialVersionUID = 5785321239855254848L;

          @Override
          public void actionPerformed(final ActionEvent e) {
            if (text.isEnabled()) {
              text.setValue(text.getMin());
              setWidgetActivation();
            }
          }
        };
    minButton.addActionListener(minAction);
    final JPanel upDown = new JPanel();
    upDown.setLayout(new BoxLayout(upDown, BoxLayout.Y_AXIS));
    upDown.setBorder(BorderFactory.createEmptyBorder(0, GAP, 0, 0));
    upDown.add(upButton);
    upDown.add(downButton);
    final JPanel maxMin = new JPanel();
    maxMin.setLayout(new BoxLayout(maxMin, BoxLayout.Y_AXIS));
    maxMin.setBorder(BorderFactory.createEmptyBorder(0, GAP / 2, 0, 0));
    maxMin.add(maxButton);
    maxMin.add(minButton);
    add(upDown);
    add(maxMin);
    final IntTextFieldChangeListener textListener =
        field -> {
          setWidgetActivation();
          notifyListeners();
        };
    text.addChangeListener(textListener);
    setWidgetActivation();
  }

  private static JButton newButton(final ArrowIcon icon, final String toolTip) {
    final JButton button = new JButton(icon);
    button.setToolTipText(toolTip);
    button.getAccessibleContext().setAccessibleName(toolTip);
    return button;
  }

  /**
   * The buttons' arrows, painted in the button's text color: the former pictures were black, which
   * did not show on dark themes.
   */
  @VisibleForTesting
  enum ArrowIcon implements Icon {
    UP,
    DOWN,
    MAX,
    MIN;

    private static final int WIDTH = 9;
    private static final int HEIGHT = 7;

    @Override
    public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
      final Graphics2D g2 = (Graphics2D) g.create();
      try {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(c.isEnabled() ? c.getForeground() : disabledColor());
        final boolean pointsUp = this == UP || this == MAX;
        // max and min have a bar at the arrow's tip, "all the way"
        final boolean withBar = this == MAX || this == MIN;
        final int top = y + (withBar && pointsUp ? 2 : 0);
        final int bottom = y + HEIGHT - (withBar && !pointsUp ? 2 : 0);
        final int tip = pointsUp ? top : bottom;
        final int base = pointsUp ? bottom : top;
        g2.fillPolygon(new int[] {x, x + WIDTH / 2, x + WIDTH}, new int[] {base, tip, base}, 3);
        if (withBar) {
          g2.fillRect(x, pointsUp ? y : y + HEIGHT - 1, WIDTH, 1);
        }
      } finally {
        g2.dispose();
      }
    }

    private static Color disabledColor() {
      return Optional.ofNullable(UIManager.getColor("Button.disabledText")).orElse(Color.GRAY);
    }

    @Override
    public int getIconWidth() {
      return WIDTH;
    }

    @Override
    public int getIconHeight() {
      return HEIGHT;
    }
  }

  /**
   * Never narrower than the preferred size: with less room, the FlowLayout wraps the arrow buttons
   * onto a second line that is clipped, so they disappear (e.g. in a squeezed purchase window).
   */
  @Override
  public Dimension getMinimumSize() {
    return isMinimumSizeSet() ? super.getMinimumSize() : getPreferredSize();
  }

  public void setMax(final int max) {
    text.setMax(max);
    setWidgetActivation();
  }

  public void setShowMaxAndMin(final boolean showMaxAndMin) {
    maxButton.setVisible(showMaxAndMin);
    minButton.setVisible(showMaxAndMin);
  }

  public int getMax() {
    return text.getMax();
  }

  public void setMin(final int min) {
    text.setMin(min);
    setWidgetActivation();
  }

  private void setWidgetActivation() {
    if (text.isEnabled()) {
      final int value = text.getValue();
      final int max = text.getMax();
      final boolean enableUp = (value != max);
      upButton.setEnabled(enableUp);
      maxButton.setEnabled(enableUp);
      final int min = text.getMin();
      final boolean enableDown = (value != min);
      downButton.setEnabled(enableDown);
      minButton.setEnabled(enableDown);
    } else {
      upButton.setEnabled(false);
      downButton.setEnabled(false);
      maxButton.setEnabled(false);
      minButton.setEnabled(false);
    }
    invalidate();
  }

  public int getValue() {
    return text.getValue();
  }

  public void setValue(final int value) {
    text.setValue(value);
    setWidgetActivation();
  }

  public void addChangeListener(final ScrollableTextFieldListener listener) {
    listeners.add(listener);
  }

  private void notifyListeners() {
    for (final ScrollableTextFieldListener listener : listeners) {
      listener.changedValue(this);
    }
  }

  @Override
  public void setEnabled(final boolean enabled) {
    text.setEnabled(enabled);
    setWidgetActivation();
  }
}
