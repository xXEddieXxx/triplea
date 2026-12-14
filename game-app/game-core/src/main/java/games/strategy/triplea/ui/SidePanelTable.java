package games.strategy.triplea.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.Serial;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableModel;

/**
 * The look of the tables in the game window's side panel (Players, Technology, Resources): names on
 * the left, values aligned in their columns, short column titles whose tool tips say what they
 * mean, comfortable rows, stripes and the row under the mouse in the theme's colors, totals in
 * bold. The columns share the panel's width; only when it is narrower than their minimum widths
 * does the table scroll sideways. Rows grow for cells higher than a line.
 */
final class SidePanelTable extends JTable {
  @Serial private static final long serialVersionUID = 1L;
  private static final int MIN_NAME_COLUMN_WIDTH = 96;
  private static final int CELL_PADDING = 12;

  private final transient IntFunction<String> headerToolTip;
  private final transient IntPredicate totalRow;
  private final int valueAlignment;
  private final int baseRowHeight;
  private final Map<Integer, Icon> headerIcons = new HashMap<>();
  private int hoverRow = -1;

  /**
   * Creates the table.
   *
   * @param valueAlignment the alignment of all columns but the first, eg {@link
   *     SwingConstants#RIGHT} for numbers
   * @param headerToolTip the tool tip of a column's title, by column
   * @param totalRow which rows are totals, eg of an alliance, shown in bold
   */
  SidePanelTable(
      final TableModel model,
      final int valueAlignment,
      final IntFunction<String> headerToolTip,
      final IntPredicate totalRow) {
    super(model);
    this.valueAlignment = valueAlignment;
    this.headerToolTip = headerToolTip;
    this.totalRow = totalRow;
    baseRowHeight = getFontMetrics(getFont()).getHeight() + 10;
    setRowHeight(baseRowHeight);
    setShowGrid(false);
    setIntercellSpacing(new Dimension(0, 0));
    setFillsViewportHeight(true);
    getTableHeader().setReorderingAllowed(false);
    final TableCellRenderer headerRenderer = getTableHeader().getDefaultRenderer();
    getTableHeader()
        .setDefaultRenderer(
            (table, value, selected, focused, row, column) -> {
              final Component component =
                  headerRenderer.getTableCellRendererComponent(
                      table, value, selected, focused, row, column);
              if (component instanceof JLabel label) {
                final Icon icon = headerIcons.get(column);
                label.setIcon(icon);
                label.setText(icon == null ? String.valueOf(value) : "");
                label.setHorizontalAlignment(column == 0 ? SwingConstants.LEADING : valueAlignment);
              }
              return component;
            });
    final MouseAdapter hover =
        new MouseAdapter() {
          @Override
          public void mouseMoved(final MouseEvent e) {
            setHoverRow(rowAtPoint(e.getPoint()));
          }

          @Override
          public void mouseExited(final MouseEvent e) {
            setHoverRow(-1);
          }
        };
    addMouseListener(hover);
    addMouseMotionListener(hover);
  }

  /** Shows the column's title as the icon, eg a flag; the title stays in its tool tip. */
  void setHeaderIcon(final int column, final Icon icon) {
    headerIcons.put(column, icon);
  }

  private void setHoverRow(final int row) {
    if (row != hoverRow) {
      hoverRow = row;
      repaint();
    }
  }

  @Override
  protected JTableHeader createDefaultTableHeader() {
    return new JTableHeader(columnModel) {
      @Serial private static final long serialVersionUID = 1L;

      @Override
      public @Nullable String getToolTipText(final MouseEvent e) {
        final int column = columnAtPoint(e.getPoint());
        return column < 0 ? null : headerToolTip.apply(column);
      }
    };
  }

  @Override
  public Component prepareRenderer(
      final TableCellRenderer renderer, final int row, final int column) {
    final Component component = super.prepareRenderer(renderer, row, column);
    if (component instanceof JLabel label) {
      label.setHorizontalAlignment(column == 0 ? SwingConstants.LEADING : valueAlignment);
    }
    if (totalRow.test(row)) {
      component.setFont(component.getFont().deriveFont(Font.BOLD));
    }
    if (!isRowSelected(row)) {
      component.setBackground(rowBackground(row));
    }
    return component;
  }

  private Color rowBackground(final int row) {
    if (row == hoverRow) {
      return blend(getBackground(), getForeground(), 0.12);
    }
    if (totalRow.test(row)) {
      return blend(getBackground(), getForeground(), 0.08);
    }
    if (row % 2 == 1) {
      return Optional.ofNullable(UIManager.getColor("Table.alternateRowColor"))
          .orElseGet(() -> blend(getBackground(), getForeground(), 0.04));
    }
    return getBackground();
  }

  /** Mixes {@code share} (0 to 1) of {@code tint} into {@code base}. */
  static Color blend(final Color base, final Color tint, final double share) {
    return new Color(
        mix(base.getRed(), tint.getRed(), share),
        mix(base.getGreen(), tint.getGreen(), share),
        mix(base.getBlue(), tint.getBlue(), share));
  }

  private static int mix(final int base, final int tint, final double share) {
    return (int) Math.round(base + (tint - base) * share);
  }

  /** Follows the panel's width unless the columns would get narrower than their content. */
  @Override
  public boolean getScrollableTracksViewportWidth() {
    return getParent() instanceof JViewport viewport && viewport.getWidth() >= minimumWidth();
  }

  private int minimumWidth() {
    int width = 0;
    for (int column = 0; column < getColumnCount(); column++) {
      width += getColumnModel().getColumn(column).getMinWidth();
    }
    return width;
  }

  @Override
  public void doLayout() {
    fitColumnsToContent();
    super.doLayout();
    fitRowsToContent();
  }

  /**
   * The panels only repaint when the game changes; a value that outgrew its column changes the
   * column's width here, which lays the table out again.
   */
  @Override
  protected void paintComponent(final Graphics g) {
    fitColumnsToContent();
    super.paintComponent(g);
  }

  /** Value columns as wide as their widest cell, the name column may shrink and cut or shorten. */
  private void fitColumnsToContent() {
    for (int column = 0; column < getColumnCount(); column++) {
      final TableColumn tableColumn = getColumnModel().getColumn(column);
      int width = headerWidth(tableColumn, column);
      for (int row = 0; row < getRowCount(); row++) {
        final Component cell = prepareRenderer(getCellRenderer(row, column), row, column);
        // no size: a cell of several lines then tells the width of its text on one line
        cell.setSize(0, 0);
        width = Math.max(width, cell.getPreferredSize().width);
      }
      width += CELL_PADDING;
      tableColumn.setMinWidth(column == 0 ? Math.min(width, MIN_NAME_COLUMN_WIDTH) : width);
      tableColumn.setPreferredWidth(width);
    }
  }

  private int headerWidth(final TableColumn tableColumn, final int column) {
    return getTableHeader()
        .getDefaultRenderer()
        .getTableCellRendererComponent(this, tableColumn.getHeaderValue(), false, false, -1, column)
        .getPreferredSize()
        .width;
  }

  private void fitRowsToContent() {
    for (int row = 0; row < getRowCount(); row++) {
      int height = baseRowHeight;
      for (int column = 0; column < getColumnCount(); column++) {
        final Component cell = prepareRenderer(getCellRenderer(row, column), row, column);
        cell.setSize(getColumnModel().getColumn(column).getWidth(), Short.MAX_VALUE);
        height = Math.max(height, cell.getPreferredSize().height);
      }
      if (getRowHeight(row) != height) {
        setRowHeight(row, height);
      }
    }
  }

  /** Renders the first column as a flag, if the row has one, and the name. */
  static TableCellRenderer newFlagRenderer(final IntFunction<Icon> flagOfRow) {
    return new DefaultTableCellRenderer() {
      @Serial private static final long serialVersionUID = 1L;

      @Override
      public Component getTableCellRendererComponent(
          final JTable table,
          final Object value,
          final boolean selected,
          final boolean focused,
          final int row,
          final int column) {
        super.getTableCellRendererComponent(table, value, selected, focused, row, column);
        setIcon(flagOfRow.apply(row));
        setIconTextGap(6);
        setToolTipText(String.valueOf(value));
        return this;
      }
    };
  }

  /**
   * Renders the first column as the row's flag alone, the name as its tool tip and accessible name,
   * so that the values have the room; a row without a flag, eg an alliance's total, shows its name.
   */
  static TableCellRenderer newFlagOnlyRenderer(final IntFunction<Icon> flagOfRow) {
    return new DefaultTableCellRenderer() {
      @Serial private static final long serialVersionUID = 1L;

      @Override
      public Component getTableCellRendererComponent(
          final JTable table,
          final Object value,
          final boolean selected,
          final boolean focused,
          final int row,
          final int column) {
        super.getTableCellRendererComponent(table, value, selected, focused, row, column);
        final String name = String.valueOf(value);
        final @Nullable Icon flag = flagOfRow.apply(row);
        setIcon(flag);
        setText(flag == null ? name : "");
        setToolTipText(name);
        getAccessibleContext().setAccessibleName(name);
        return this;
      }
    };
  }

  /**
   * Renders long names, eg of technologies, in full while the longest of them takes at most two
   * fifths of the panel's width, else all shortened alike, so that the other columns keep their
   * room in a narrow side panel; the full name is the tool tip and accessible name. A wider panel
   * shows the full names again.
   */
  static TableCellRenderer newShorteningRenderer(final UnaryOperator<String> shorten) {
    return new DefaultTableCellRenderer() {
      @Serial private static final long serialVersionUID = 1L;

      @Override
      public Component getTableCellRendererComponent(
          final JTable table,
          final Object value,
          final boolean selected,
          final boolean focused,
          final int row,
          final int column) {
        super.getTableCellRendererComponent(table, value, selected, focused, row, column);
        final String fullName = String.valueOf(value);
        setText(isNarrow(table, column) ? shorten.apply(fullName) : fullName);
        setToolTipText(fullName);
        getAccessibleContext().setAccessibleName(fullName);
        return this;
      }

      private boolean isNarrow(final JTable table, final int column) {
        final Insets insets = getInsets();
        int widest = 0;
        for (int row = 0; row < table.getRowCount(); row++) {
          final String name = String.valueOf(table.getValueAt(row, column));
          widest = Math.max(widest, getFontMetrics(getFont()).stringWidth(name));
        }
        // the panel's width: a table wider than the panel scrolls sideways
        final int width =
            table.getParent() instanceof JViewport viewport
                ? viewport.getWidth()
                : table.getWidth();
        return (widest + insets.left + insets.right + CELL_PADDING) * 5 > width * 2;
      }
    };
  }
}
