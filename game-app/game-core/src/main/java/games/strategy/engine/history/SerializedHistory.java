package games.strategy.engine.history;

import games.strategy.engine.data.Change;
import games.strategy.engine.data.GameData;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * DefaultTreeModel is not serializable across jdk versions Instead we use an instance of this class
 * to store our data.
 */
class SerializedHistory implements Serializable {
  private static final long serialVersionUID = -5808427923253751651L;

  private final List<SerializationWriter> writers = new ArrayList<>();
  private final GameData gameData;

  SerializedHistory(final History history, final GameData data) {
    gameData = data;
    for (final Object entry : history.getNodesAndChangesInSaveOrder()) {
      writers.add(
          entry instanceof Change change
              ? new ChangeSerializationWriter(change)
              : ((HistoryNode) entry).getWriter());
    }
  }

  public Object readResolve() {
    final History history = new History(gameData);
    final HistoryWriter historyWriter = history.getHistoryWriter();
    for (final SerializationWriter element : writers) {
      element.write(historyWriter);
    }
    return history;
  }
}
