package org.triplea.swing;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPopupMenu;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;

/**
 * The one help hint of the app: a small circled "?" next to a name, eg of a game option. Hovering
 * shows its explanation at once as a tool tip; a click, or Space while it has the keyboard focus,
 * shows it in a small popup. Screen readers read it as "Help: topic" with the explanation as its
 * description.
 */
public final class HelpHint extends JButton {
  private static final long serialVersionUID = 1L;

  // longer texts wrap at this width instead of running across the screen
  private static final int WRAP_WIDTH = 280;
  private static final int WRAP_FROM_LENGTH = 60;
  // the app's tool tip delays, read before any hint changed them
  private static final int DEFAULT_INITIAL_DELAY =
      ToolTipManager.sharedInstance().getInitialDelay();
  private static final int DEFAULT_DISMISS_DELAY =
      ToolTipManager.sharedInstance().getDismissDelay();

  private final String text;
  private boolean pointerOver;

  public HelpHint(final String topic, final String text) {
    this.text = text;
    setToolTipText(toHtml(text));
    getAccessibleContext().setAccessibleName("Help: " + topic);
    getAccessibleContext().setAccessibleDescription(text);
    setContentAreaFilled(false);
    setBorderPainted(false);
    setFocusPainted(false);
    setOpaque(false);
    setRolloverEnabled(true);
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    addActionListener(e -> showPopup());
    addMouseListener(new ImmediateToolTip());
  }

  private void showPopup() {
    final JLabel label = new JLabel(toHtml(text));
    label.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
    final JPopupMenu popup = new JPopupMenu();
    popup.add(label);
    popup.show(this, 0, getHeight());
  }

  private static String toHtml(final String text) {
    final String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    return text.length() < WRAP_FROM_LENGTH
        ? "<html>" + escaped + "</html>"
        : "<html><p style='width:" + WRAP_WIDTH + "px'>" + escaped + "</p></html>";
  }

  @Override
  public Dimension getPreferredSize() {
    final int size = diameter() + 2;
    return new Dimension(size, size);
  }

  @Override
  public Dimension getMinimumSize() {
    return getPreferredSize();
  }

  @Override
  public Dimension getMaximumSize() {
    return getPreferredSize();
  }

  /** About the size of the text it stands next to. */
  private int diameter() {
    return Math.round(getFont().getSize2D() * 1.1f);
  }

  @Override
  protected void paintComponent(final Graphics g) {
    final Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    final int size = diameter();
    final int x = (getWidth() - size) / 2;
    final int y = (getHeight() - size) / 2;
    // the theme's colour of secondary text; the focus or hover makes it stand out
    final Color color =
        hasFocus() || getModel().isRollover()
            ? themeColor("Component.focusColor", getForeground())
            : themeColor("Label.disabledForeground", Color.GRAY);
    g2.setColor(color);
    g2.setStroke(new BasicStroke(hasFocus() ? 2f : 1.2f));
    g2.drawOval(x, y, size - 1, size - 1);
    g2.setFont(getFont().deriveFont(Font.BOLD, size * 0.72f));
    final FontMetrics metrics = g2.getFontMetrics();
    g2.drawString(
        "?",
        x + (size - metrics.stringWidth("?")) / 2,
        y + (size - metrics.getHeight()) / 2 + metrics.getAscent());
    g2.dispose();
  }

  private static Color themeColor(final String key, final Color fallback) {
    return Optional.ofNullable(UIManager.getColor(key)).orElse(fallback);
  }

  /** A hint removed under the pointer gets no mouse exit: the app's tool tips wait again. */
  @Override
  public void removeNotify() {
    super.removeNotify();
    if (pointerOver) {
      pointerOver = false;
      restoreToolTipDelays();
    }
  }

  private static void restoreToolTipDelays() {
    final ToolTipManager manager = ToolTipManager.sharedInstance();
    manager.setInitialDelay(DEFAULT_INITIAL_DELAY);
    manager.setDismissDelay(DEFAULT_DISMISS_DELAY);
  }

  /** Shows the tool tip without the usual wait, and long enough to read it. */
  private final class ImmediateToolTip extends MouseAdapter {
    @Override
    public void mouseEntered(final MouseEvent e) {
      pointerOver = true;
      final ToolTipManager manager = ToolTipManager.sharedInstance();
      manager.setInitialDelay(0);
      manager.setDismissDelay(60_000);
    }

    @Override
    public void mouseExited(final MouseEvent e) {
      pointerOver = false;
      restoreToolTipDelays();
    }
  }
}
