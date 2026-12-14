package org.triplea.swing;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.Serial;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import javax.swing.plaf.UIResource;
import javax.swing.text.DefaultCaret;

/**
 * Read-only text in the label font that wraps at the width its layout gives it. Unlike a {@code
 * JLabel}, a long text never widens the window: the preferred width is 0 and the preferred height
 * is whatever the wrapped text needs. Use it for descriptions and hints next to fixed-size
 * controls.
 */
public final class WrappingText extends JTextArea {
  @Serial private static final long serialVersionUID = 3870035627284069525L;

  // made from the label font again on every theme or text size change; null in super's updateUI
  private final @Nullable UnaryOperator<Font> fontStyle;

  public WrappingText() {
    this("");
  }

  public WrappingText(final String text) {
    this(text, null);
  }

  /**
   * Text whose font is the label font styled, eg {@code font -> font.deriveFont(Font.BOLD,
   * font.getSize2D() + 2)} for a heading; it follows a later change of the text size.
   */
  public WrappingText(final UnaryOperator<Font> fontStyle) {
    this("", fontStyle);
  }

  private WrappingText(final String text, final @Nullable UnaryOperator<Font> fontStyle) {
    super(text);
    this.fontStyle = fontStyle;
    applyFontStyle();
    setLineWrap(true);
    setWrapStyleWord(true);
    setEditable(false);
    setFocusable(false);
    setHighlighter(null);
    setOpaque(false);
    setCursor(Cursor.getDefaultCursor());
    // the wrapped height is known only once the width is: lay out again after a resize
    addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(final ComponentEvent e) {
            revalidate();
          }
        });
  }

  /**
   * Installs the text area look of the theme, then keeps looking like a label; a border or font of
   * its own stays, a font style is applied to the new label font.
   */
  @Override
  public void updateUI() {
    super.updateUI();
    if (getBorder() == null || getBorder() instanceof UIResource) {
      setBorder(BorderFactory.createEmptyBorder());
    }
    if (getFont() == null || getFont() instanceof UIResource) {
      setFont(UIManager.getFont("Label.font"));
    }
    applyFontStyle();
    // a text set on the event thread would move the caret to its end, and the caret scrolls a
    // surrounding scroll pane to it: a page of these texts would open scrolled to its last one
    if (getCaret() instanceof DefaultCaret caret) {
      caret.setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
    }
  }

  private void applyFontStyle() {
    if (fontStyle != null) {
      setFont(fontStyle.apply(UIManager.getFont("Label.font")));
    }
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(0, super.getPreferredSize().height);
  }

  /** As wide as the layout likes, but as a label never higher than its text, eg in a box. */
  @Override
  public Dimension getMaximumSize() {
    return new Dimension(super.getMaximumSize().width, getPreferredSize().height);
  }
}
