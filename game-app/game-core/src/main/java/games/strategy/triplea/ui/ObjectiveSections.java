package games.strategy.triplea.ui;

import com.google.common.base.Splitter;
import com.google.common.collect.Iterables;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.delegate.IDelegateBridge;
import games.strategy.triplea.Constants;
import games.strategy.triplea.Properties;
import games.strategy.triplea.attachments.AbstractConditionsAttachment;
import games.strategy.triplea.attachments.AbstractPlayerRulesAttachment;
import games.strategy.triplea.attachments.AbstractTriggerAttachment;
import games.strategy.triplea.attachments.ICondition;
import games.strategy.triplea.attachments.RulesAttachment;
import games.strategy.triplea.attachments.TriggerAttachment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.TreeSet;
import lombok.extern.slf4j.Slf4j;
import org.triplea.util.FileNameUtils;

/**
 * The objectives a map lists in its objectives.properties, in the sections (usually one per nation)
 * and order it gives, and their state in the current game.
 */
@Slf4j
final class ObjectiveSections {
  /** One section of objectives, eg a nation's. */
  record Section(String name, List<Objective> objectives) {
    long metCount() {
      return objectives.stream().filter(Objective::met).count();
    }
  }

  /**
   * One objective: its text from objectives.properties, whether it is met now, the status in words
   * (eg "Met ×2 · 1 use left") and the reward a national objective pays (eg "+5 PUs", else empty).
   */
  record Objective(String text, boolean met, String status, String reward) {}

  private final Map<String, Map<ICondition, String>> statsObjective;

  ObjectiveSections(final Collection<Entry<Object, Object>> properties, final GameData gameData) {
    statsObjective = readSections(properties, gameData);
  }

  private static Map<String, Map<ICondition, String>> readSections(
      final Collection<Entry<Object, Object>> properties, final GameData gameData) {
    final Map<String, Map<ICondition, String>> statsObjective = new LinkedHashMap<>();
    final Map<String, List<String>> sections = new LinkedHashMap<>();
    final String gameName =
        FileNameUtils.replaceIllegalCharacters(gameData.getGameName(), '_')
            .replaceAll(" ", "_")
            .concat(".");
    final Map<String, List<String>> sectionsUnsorted = new HashMap<>();
    final Set<String> sectionsSorters = new TreeSet<>();
    // do sections first
    for (final Entry<Object, Object> entry : properties) {
      final String fileKey = (String) entry.getKey();
      if (!fileKey.startsWith(gameName)) {
        continue;
      }
      final List<String> key = Splitter.on(';').splitToList(fileKey.substring(gameName.length()));
      final String value = (String) entry.getValue();
      if (key.size() != 2) {
        log.error(
            "objective.properties keys must be 2 parts: <game_name>."
                + ObjectiveProperties.GROUP_PROPERTY
                + ".<#>;player  OR  <game_name>.player;attachmentName");
        continue;
      }
      if (!key.get(0).startsWith(ObjectiveProperties.GROUP_PROPERTY)) {
        continue;
      }
      final List<String> sorter = Splitter.on('.').splitToList(key.get(0));
      if (sorter.size() != 2) {
        log.error(
            "objective.properties "
                + ObjectiveProperties.GROUP_PROPERTY
                + "must have .<sorter> after it: "
                + key.get(0));
        continue;
      }
      sectionsSorters.add(sorter.get(1) + ";" + key.get(1));
      sectionsUnsorted.put(key.get(1), List.of(value.split(";")));
    }
    final Map<String, Map<ICondition, String>> statsObjectiveUnsorted = new HashMap<>();
    for (final String section : sectionsSorters) {
      final String key = Iterables.get(Splitter.on(';').split(section), 1);
      sections.put(key, sectionsUnsorted.get(key));
      statsObjective.put(key, new LinkedHashMap<>());
      statsObjectiveUnsorted.put(key, new HashMap<>());
    }
    // now do the stuff in the sections
    for (final Entry<Object, Object> entry : properties) {
      final String fileKey = (String) entry.getKey();
      if (!fileKey.startsWith(gameName)) {
        continue;
      }
      final List<String> key = Splitter.on(';').splitToList(fileKey.substring(gameName.length()));
      final String value = (String) entry.getValue();
      if (key.size() != 2) {
        log.error(
            "objective.properties keys must be 2 parts: <game_name>."
                + ObjectiveProperties.GROUP_PROPERTY
                + ".<#>;player  OR  <game_name>.player;attachmentName");
        continue;
      }
      if (key.get(0).startsWith(ObjectiveProperties.GROUP_PROPERTY)) {
        continue;
      }
      final ICondition condition =
          AbstractPlayerRulesAttachment.getCondition(key.get(0), key.get(1), gameData);
      if (condition == null) {
        continue;
      }
      final GamePlayer player = gameData.getPlayerList().getPlayerId(key.get(0));

      // find which section
      boolean found = false;
      if (sections.containsKey(player.getName())
          && sections.get(player.getName()).contains(key.get(1))) {
        final Map<ICondition, String> map = statsObjectiveUnsorted.get(player.getName());
        if (map == null) {
          throw new IllegalStateException(
              "objective.properties group has nothing: " + player.getName());
        }
        map.put(condition, value);
        statsObjectiveUnsorted.put(player.getName(), map);
        found = true;
      }
      if (!found) {
        for (final Entry<String, List<String>> sectionEntry : sections.entrySet()) {
          if (sectionEntry.getValue().contains(key.get(1))) {
            final Map<ICondition, String> map = statsObjectiveUnsorted.get(sectionEntry.getKey());
            if (map == null) {
              throw new IllegalStateException(
                  "objective.properties group has nothing: " + sectionEntry.getKey());
            }
            map.put(condition, value);
            statsObjectiveUnsorted.put(sectionEntry.getKey(), map);
            break;
          }
        }
      }
    }
    for (final Entry<String, Map<ICondition, String>> entry : statsObjective.entrySet()) {
      final Map<ICondition, String> mapUnsorted = statsObjectiveUnsorted.get(entry.getKey());
      final Map<ICondition, String> mapSorted = entry.getValue();
      for (final String conditionString : sections.get(entry.getKey())) {
        final Iterator<ICondition> conditionIter = mapUnsorted.keySet().iterator();
        while (conditionIter.hasNext()) {
          final ICondition condition = conditionIter.next();
          if (conditionString.equals(condition.getName())) {
            mapSorted.put(condition, mapUnsorted.get(condition));
            conditionIter.remove();
            break;
          }
        }
      }
    }
    return statsObjective;
  }

  boolean isEmpty() {
    return statsObjective.isEmpty();
  }

  /** Tests every objective against the game; the caller holds the game data's read lock. */
  List<Section> evaluate(final IDelegateBridge bridge) {
    final Set<ICondition> myConditions = new HashSet<>();
    statsObjective.values().forEach(map -> myConditions.addAll(map.keySet()));
    final Map<ICondition, Boolean> tested =
        AbstractConditionsAttachment.testAllConditionsRecursive(
            AbstractConditionsAttachment.getAllConditionsRecursive(myConditions, null),
            null,
            bridge);
    final int puMultiplier = Properties.getPuMultiplier(bridge.getData().getProperties());
    final List<Section> sections = new ArrayList<>();
    for (final Entry<String, Map<ICondition, String>> section : statsObjective.entrySet()) {
      final List<Objective> objectives = new ArrayList<>();
      for (final Entry<ICondition, String> entry : section.getValue().entrySet()) {
        final ICondition condition = entry.getKey();
        final boolean met = Boolean.TRUE.equals(tested.get(condition));
        objectives.add(
            new Objective(
                plainText(entry.getValue()),
                met,
                met ? statusMet(condition) : statusNotMet(condition),
                reward(condition, puMultiplier)));
      }
      sections.add(new Section(section.getKey(), objectives));
    }
    return sections;
  }

  /** A met objective's status: met, how often it counts ("×2") and how many uses are left. */
  static String statusMet(final ICondition condition) {
    final int each =
        switch (condition) {
          case TriggerAttachment trigger -> AbstractTriggerAttachment.getEachMultiple(trigger);
          case RulesAttachment rules -> rules.getEachMultiple();
          default -> 1;
        };
    return withUsesLeft(condition, each > 1 ? "Met ×" + each : "Met");
  }

  /** An objective's status while it is not met, with how many uses are left. */
  static String statusNotMet(final ICondition condition) {
    return withUsesLeft(condition, "Not met");
  }

  private static String withUsesLeft(final ICondition condition, final String base) {
    final int uses =
        switch (condition) {
          case TriggerAttachment trigger -> trigger.getUses();
          case RulesAttachment rules -> rules.getUses();
          default -> -1;
        };
    if (uses == 0) {
      return base + " · used up";
    }
    return uses > 0 ? base + " · " + uses + (uses == 1 ? " use" : " uses") + " left" : base;
  }

  /** The PUs a national objective pays at the end of its turn, as the end turn step counts it. */
  static String reward(final ICondition condition, final int puMultiplier) {
    if (condition instanceof RulesAttachment rules && rules.getObjectiveValue() != 0) {
      final int pus = rules.getObjectiveValue() * rules.getEachMultiple() * puMultiplier;
      return (pus > 0 ? "+" : "") + pus + " " + Constants.PUS;
    }
    return "";
  }

  /** The objective texts may hold HTML for the old table: line breaks stay, other tags go. */
  static String plainText(final String html) {
    return html.replaceAll("(?i)<br\\s*/?>", "\n")
        .replaceAll("<[^>]*>", "")
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .strip();
  }
}
