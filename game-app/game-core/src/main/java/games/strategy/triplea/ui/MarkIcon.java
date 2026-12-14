package games.strategy.triplea.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.Optional;
import javax.swing.Icon;
import javax.swing.UIManager;

/**
 * The side panel's marks for yes and not yet, painted: the glyphs ✓ and ○ are missing from some
 * fonts (eg on Windows) and then show as nothing or a box. A check, a check in a disc for a met
 * objective, or a calm ring for one not met.
 */
final class MarkIcon implements Icon {
  private enum Shape {
    CHECK,
    CHECK_IN_DISC,
    RING
  }

  private final Shape shape;
  private final Color color;
  private final int size;

  private MarkIcon(final Shape shape, final Color color, final int size) {
    this.shape = shape;
    this.color = color;
    this.size = size;
  }

  /** A check mark in the color, eg of the text. */
  static MarkIcon newCheck(final Color color, final int size) {
    return new MarkIcon(Shape.CHECK, color, size);
  }

  /** A disc in the color with a check cut out of it, in the background's color. */
  static MarkIcon newCheckInDisc(final Color color, final int size) {
    return new MarkIcon(Shape.CHECK_IN_DISC, color, size);
  }

  /** An empty ring in the color. */
  static MarkIcon newRing(final Color color, final int size) {
    return new MarkIcon(Shape.RING, color, size);
  }

  @Override
  public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
    final Graphics2D graphics = (Graphics2D) g.create();
    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    graphics.translate(x, y);
    switch (shape) {
      case CHECK -> {
        graphics.setColor(color);
        graphics.setStroke(stroke(0.14f));
        graphics.draw(check());
      }
      case CHECK_IN_DISC -> {
        graphics.setColor(color);
        graphics.fillOval(0, 0, size, size);
        graphics.setColor(
            Optional.ofNullable(UIManager.getColor("Panel.background")).orElse(Color.WHITE));
        graphics.setStroke(stroke(0.12f));
        graphics.draw(check());
      }
      case RING -> {
        final float width = Math.max(1f, size * 0.09f);
        graphics.setColor(color);
        graphics.setStroke(new BasicStroke(width));
        final double inset = width / 2 + 0.5;
        graphics.draw(new Ellipse2D.Double(inset, inset, size - 2 * inset, size - 2 * inset));
      }
      default -> throw new IllegalStateException("Unknown mark " + shape);
    }
    graphics.dispose();
  }

  private BasicStroke stroke(final float share) {
    return new BasicStroke(
        Math.max(1.5f, size * share), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
  }

  private Path2D check() {
    final Path2D path = new Path2D.Double();
    path.moveTo(size * 0.26, size * 0.52);
    path.lineTo(size * 0.43, size * 0.69);
    path.lineTo(size * 0.75, size * 0.33);
    return path;
  }

  @Override
  public int getIconWidth() {
    return size;
  }

  @Override
  public int getIconHeight() {
    return size;
  }
}
