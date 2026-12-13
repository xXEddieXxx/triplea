package games.strategy.engine.framework;

import static games.strategy.engine.framework.GameDataUtils.translateIntoOtherGameData;

import games.strategy.engine.data.Change;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GameDataEvent;
import games.strategy.engine.data.GameSequence;
import games.strategy.engine.history.Event;
import games.strategy.engine.history.EventChild;
import games.strategy.engine.history.HistoryNode;
import games.strategy.engine.history.HistoryWriter;
import games.strategy.engine.history.Round;
import games.strategy.engine.history.Step;
import games.strategy.triplea.delegate.battle.casualty.CasualtySelector;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Brings a shown game up to a newer save of it without replacing its game data, the way a network
 * client is kept current by the host.
 */
public final class SaveCatchUp {
  private SaveCatchUp() {}

  /**
   * Replays into the data of {@code game} what the history of {@code newer} has beyond the shown
   * history, then moves the shown sequence to the step of {@code newer}. Runs on the caller's
   * thread, which must be one allowed to change the shown data.
   *
   * <p>Rounds and steps are written to the shown history as the host writes them, not through
   * {@link IGameModifiedChannel#stepChanged}: a client starts a round already at the last step, so
   * its history would no longer be the start of the next save.
   *
   * @return true when the shown game is now at {@code newer} (also when there was nothing new),
   *     false, with nothing changed, when the shown history is not the start of the newer one
   */
  public static boolean catchUp(final ClientGame game, final GameData newer) {
    final GameData shown = game.getData();
    final List<Object> shownEntries = shown.getHistory().getNodesAndChangesInSaveOrder();
    final List<Object> newerEntries = newer.getHistory().getNodesAndChangesInSaveOrder();
    // nodes and changes are each only added to; a save writes the changes of an event after its
    // children so far, so later children of the same event come before them in a newer save
    final List<HistoryNode> shownNodes = nodes(shownEntries);
    final List<HistoryNode> newerNodes = nodes(newerEntries);
    final int shownChanges = shownEntries.size() - shownNodes.size();
    final Optional<Integer> knownNodes =
        prefixLength(shownNodes, newerNodes)
            // a step where nothing happened is dropped from the history once the next one starts
            .or(
                () ->
                    withoutTrailingEmptyStep(shownNodes)
                        .flatMap(nodes -> prefixLength(nodes, newerNodes)));
    if (knownNodes.isEmpty() || shownChanges > newerEntries.size() - newerNodes.size()) {
      return false;
    }
    final HistoryWriter historyWriter = shown.getHistory().getHistoryWriter();
    int nodesSeen = 0;
    int changesSeen = 0;
    for (final Object entry : newerEntries) {
      final boolean shownAlready;
      if (entry instanceof Change) {
        shownAlready = changesSeen < shownChanges;
        changesSeen++;
      } else {
        shownAlready = nodesSeen < knownNodes.get();
        nodesSeen++;
      }
      if (shownAlready) {
        continue;
      }
      switch (entry) {
        case Change change ->
            game.gameModifiedChannel.gameDataChanged(translateIntoOtherGameData(change, shown));
        case Round round -> historyWriter.startNextRound(round.getRoundNo());
        case Step step ->
            historyWriter.startNextStep(
                step.getStepName(),
                step.getDelegateName(),
                step.getPlayerId()
                    .map(player -> translateIntoOtherGameData(player, shown))
                    .orElse(null),
                step.getTitle());
        case Event event ->
            game.gameModifiedChannel.startHistoryEvent(
                event.getDescription(),
                translateIntoOtherGameData(event.getRenderingData(), shown));
        case EventChild child ->
            game.gameModifiedChannel.addChildToEvent(
                child.getTitle(), translateIntoOtherGameData(child.getRenderingData(), shown));
        default -> throw new IllegalStateException("Unknown history entry: " + entry);
      }
    }
    moveSequence(shown, newer.getSequence());
    return true;
  }

  private static List<HistoryNode> nodes(final List<Object> entries) {
    return entries.stream()
        .filter(HistoryNode.class::isInstance)
        .map(HistoryNode.class::cast)
        .toList();
  }

  /** The length of {@code shown} when it is the start of {@code newer}, else empty. */
  private static Optional<Integer> prefixLength(
      final List<HistoryNode> shown, final List<HistoryNode> newer) {
    return shown.size() <= newer.size()
            && IntStream.range(0, shown.size()).allMatch(i -> isSame(shown.get(i), newer.get(i)))
        ? Optional.of(shown.size())
        : Optional.empty();
  }

  // shortcut: nodes are compared by kind and title, changes only by count; enough for saves of one
  // game from one server, compare the changes too if saves of other games could be offered
  private static boolean isSame(final HistoryNode shown, final HistoryNode newer) {
    return shown.getClass() == newer.getClass() && shown.getTitle().equals(newer.getTitle());
  }

  private static Optional<List<HistoryNode>> withoutTrailingEmptyStep(
      final List<HistoryNode> nodes) {
    if (nodes.isEmpty() || !(nodes.get(nodes.size() - 1) instanceof Step step) || !step.isLeaf()) {
      return Optional.empty();
    }
    return Optional.of(nodes.subList(0, nodes.size() - 1));
  }

  private static void moveSequence(final GameData shown, final GameSequence target) {
    final GameSequence sequence = shown.getSequence();
    final boolean behind;
    try (GameData.Unlocker ignored = shown.acquireWriteLock()) {
      behind = isBehind(sequence, target);
      while (isBehind(sequence, target)) {
        sequence.next();
      }
    }
    if (behind) {
      CasualtySelector.clearOolCache();
      shown.fireGameDataEvent(GameDataEvent.GAME_STEP_CHANGED);
    }
  }

  private static boolean isBehind(final GameSequence sequence, final GameSequence target) {
    return sequence.getRound() < target.getRound()
        || (sequence.getRound() == target.getRound()
            && sequence.getStepIndex() < target.getStepIndex());
  }
}
