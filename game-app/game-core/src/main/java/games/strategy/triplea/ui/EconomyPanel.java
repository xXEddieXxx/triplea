package games.strategy.triplea.ui;

import games.strategy.engine.data.AllianceTracker;
import games.strategy.engine.data.Change;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.Resource;
import games.strategy.engine.data.events.GameDataChangeListener;
import games.strategy.engine.stats.IStat;
import games.strategy.engine.stats.ResourceStat;
import games.strategy.triplea.Constants;
import games.strategy.triplea.delegate.AbstractEndTurnDelegate;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import org.triplea.java.collections.IntegerMap;

class EconomyPanel extends JPanel implements GameDataChangeListener {
  private static final long serialVersionUID = -7713792841831042952L;
  private static final String PLAYER_COLUMN_TOOL_TIP =
      "Each nation, then in bold the totals of each alliance";
  private final List<ResourceStat> resourceStats = new ArrayList<>();
  private final Map<GamePlayer, Icon> flags = new HashMap<>();
  private ResourceTableModel resourceModel;
  private GameData gameData;
  private final UiContext uiContext;

  EconomyPanel(final GameData data, final UiContext uiContext) {
    this.gameData = data;
    this.uiContext = uiContext;
    initLayout();
    gameData.addDataChangeListener(this);
  }

  protected void initLayout() {
    setLayout(new GridLayout(1, 1));
    resourceModel = new ResourceTableModel();
    final SidePanelTable table =
        new SidePanelTable(
            resourceModel,
            SwingConstants.RIGHT,
            column ->
                column == 0
                    ? PLAYER_COLUMN_TOOL_TIP
                    : toolTip(resourceStats.get(column - 1).resource),
            row -> row >= gameData.getPlayerList().size());
    table
        .getColumnModel()
        .getColumn(0)
        .setCellRenderer(SidePanelTable.newFlagRenderer(this::flagOfRow));
    for (int i = 1; i < resourceModel.getColumnCount(); i++) {
      final Resource resource = resourceStats.get(i - 1).resource;
      table.setHeaderIcon(i, uiContext.getResourceImageFactory().getIcon(resource.getName()));
    }
    add(new JScrollPane(table));
  }

  private @Nullable Icon flagOfRow(final int row) {
    final List<GamePlayer> players = gameData.getPlayerList().getPlayers();
    return row < players.size()
        ? flags.computeIfAbsent(
            players.get(row),
            player -> new ImageIcon(uiContext.getFlagImageFactory().getSmallFlag(player)))
        : null;
  }

  /** What a resource's column shows, for its title's tool tip. */
  static String toolTip(final Resource resource) {
    return resource.getName() + ": the amount now and, in brackets, the income of the next turn";
  }

  /** The amount of a resource and the income of the next turn, eg "12 (+5)". */
  static String amountAndIncome(final double amount, final int income) {
    return IStat.DECIMAL_FORMAT.format(amount) + " (" + (income >= 0 ? "+" : "") + income + ")";
  }

  class ResourceTableModel extends AbstractTableModel {
    private static final long serialVersionUID = 5197895788633898324L;
    private String[][] collectedData;

    ResourceTableModel() {
      setResourceColumns();
    }

    private void setResourceColumns() {
      for (final Resource resource : gameData.getResourceList().getResources()) {
        if (resource.getName().equals(Constants.VPS)) {
          continue;
        }
        resourceStats.add(new ResourceStat(resource));
      }
    }

    @Override
    public Object getValueAt(final int row, final int col) {
      return getCollectedData()[row][col];
    }

    @Override
    public String getColumnName(final int col) {
      return col == 0 ? "Player" : resourceStats.get(col - 1).getName();
    }

    @Override
    public int getColumnCount() {
      return resourceStats.size() + 1;
    }

    @Override
    public int getRowCount() {
      return getCollectedData().length;
    }

    private synchronized String[][] getCollectedData() {
      if (collectedData == null) {
        loadData();
      }
      return collectedData;
    }

    private synchronized void loadData() {
      // copy so that the object doesn't change underneath us
      final GameData gameData = EconomyPanel.this.gameData;
      try (GameData.Unlocker ignored = gameData.acquireReadLock()) {
        final List<GamePlayer> players = gameData.getPlayerList().getPlayers();
        final List<String> alliances = getAlliancesToShow(gameData.getAllianceTracker());
        collectedData = new String[players.size() + alliances.size()][resourceStats.size() + 1];
        int row = 0;
        final Map<GamePlayer, IntegerMap<Resource>> resourceIncomeMap = new HashMap<>();
        for (final GamePlayer player : players) {
          collectedData[row][0] = player.getName();
          final IntegerMap<Resource> resourceIncomes =
              AbstractEndTurnDelegate.findEstimatedIncome(player, gameData);
          resourceIncomeMap.put(player, resourceIncomes);
          int column = 1;
          for (final ResourceStat resourceStat : resourceStats) {
            final double amount = resourceStat.getValue(player, gameData, uiContext.getMapData());
            final int income = resourceIncomes.getInt(resourceStat.resource);
            collectedData[row][column++] = amountAndIncome(amount, income);
          }
          row++;
        }
        for (final String alliance : alliances) {
          collectedData[row][0] = alliance;
          int column = 1;
          for (final ResourceStat resourceStat : resourceStats) {
            final double amount = resourceStat.getValue(alliance, gameData, uiContext.getMapData());
            final int income =
                gameData.getAllianceTracker().getPlayersInAlliance(alliance).stream()
                    .mapToInt(p -> resourceIncomeMap.get(p).getInt(resourceStat.resource))
                    .sum();
            collectedData[row][column++] = amountAndIncome(amount, income);
          }
          row++;
        }
      }
    }

    private List<String> getAlliancesToShow(AllianceTracker tracker) {
      return tracker.getAlliances().stream()
          .filter(a -> tracker.getPlayersInAlliance(a).size() > 1)
          .sorted()
          .collect(Collectors.toList());
    }

    synchronized void markDirty() {
      collectedData = null;
    }
  }

  @Override
  public void gameDataChanged(final Change change) {
    resourceModel.markDirty();
    SwingUtilities.invokeLater(this::repaint);
  }

  public void setGameData(final GameData data) {
    gameData.removeDataChangeListener(this);
    gameData = data;
    gameData.addDataChangeListener(this);
    gameDataChanged(null);
  }
}
