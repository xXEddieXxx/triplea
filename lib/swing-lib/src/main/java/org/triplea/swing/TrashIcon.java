package org.triplea.swing;

import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.Icon;

/** A small trash can in the component's text color, for a button that deletes. */
public final class TrashIcon implements Icon {
  private static final int SIZE = 14;

  @Override
  public void paintIcon(final Component component, final Graphics g, final int x, final int y) {
    final Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setColor(component.getForeground());
    g2.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    // the lid with its handle, then the can with two grooves
    g2.drawLine(x + 2, y + 3, x + 12, y + 3);
    g2.drawLine(x + 5, y + 3, x + 6, y + 1);
    g2.drawLine(x + 6, y + 1, x + 8, y + 1);
    g2.drawLine(x + 8, y + 1, x + 9, y + 3);
    g2.drawRoundRect(x + 3, y + 4, 8, 9, 2, 2);
    g2.drawLine(x + 6, y + 6, x + 6, y + 11);
    g2.drawLine(x + 8, y + 6, x + 8, y + 11);
    g2.dispose();
  }

  @Override
  public int getIconWidth() {
    return SIZE;
  }

  @Override
  public int getIconHeight() {
    return SIZE;
  }
}
