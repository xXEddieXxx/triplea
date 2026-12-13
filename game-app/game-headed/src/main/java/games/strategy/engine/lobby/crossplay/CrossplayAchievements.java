package games.strategy.engine.lobby.crossplay;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;
import lombok.experimental.UtilityClass;

/**
 * What the players of TripleA Mobile can earn, as the app's {@code Achievements.kt} lists it: the
 * badges (10 general ones and three for each of 20 scenarios), which the server awards and a
 * profile names by their id, and the profile icons that need games against other players before
 * they can be picked. A copy: the server and the app decide, this only names and explains.
 */
@UtilityClass
final class CrossplayAchievements {
  /** The nations with unit pictures of their own; their unit icons unlock with games. */
  static final List<String> NATIONS =
      List.of(
          "Americans",
          "British",
          "Chinese",
          "French",
          "Germans",
          "Italians",
          "Japanese",
          "Russians");

  private static final List<String> CLASSIC =
      List.of("Russians", "Germans", "British", "Japanese", "Americans");

  /** The scenarios with badges. */
  static final List<Scenario> SCENARIOS =
      List.of(
          new Scenario("World War II Classic", "world_war_ii_classic", CLASSIC),
          new Scenario("World War II Revised", "world_war_ii_revised", CLASSIC),
          new Scenario(
              "World War II v3 1941",
              "world_war_ii_v3",
              List.of(
                  "Germans",
                  "Russians",
                  "Japanese",
                  "British",
                  "Italians",
                  "Chinese",
                  "Americans")),
          new Scenario(
              "World War II v3 1942",
              "world_war_ii_v3",
              List.of(
                  "Japanese",
                  "Russians",
                  "Germans",
                  "British",
                  "Italians",
                  "Chinese",
                  "Americans")),
          new Scenario("World War II v4", "world_war_ii_v4", CLASSIC),
          new Scenario("World War II v5 1942 Second Edition", "world_war_ii_v5_1942", CLASSIC),
          new Scenario("Classic: Iron Blitz 3rd Edition", "world_war_ii_classic", CLASSIC),
          new Scenario("World War II v6 1941", "world_war_ii_v6_1941", CLASSIC),
          new Scenario(
              "World War II Global 1940 2nd Edition",
              "world_war_ii_global",
              List.of(
                  "Germans",
                  "Russians",
                  "Japanese",
                  "Americans",
                  "Chinese",
                  "British",
                  "UK_Pacific",
                  "Italians",
                  "ANZAC",
                  "French")),
          new Scenario(
              "World War II Pacific 1940 2nd Edition",
              "world_war_ii_pacific",
              List.of("Japanese", "Americans", "Chinese", "British", "ANZAC")),
          new Scenario(
              "World War II Europe 1940 2nd Edition",
              "world_war_ii_europe",
              List.of("Germans", "Russians", "Americans", "British", "Italians", "French")),
          new Scenario(
              "Pact of Steel",
              "the_pact_of_steel",
              List.of("Italians", "Russians", "Germans", "British", "Japanese", "Americans")),
          new Scenario(
              "Big World : 1942",
              "big_world",
              List.of("Russians", "Germans", "British", "Chinese", "Japanese", "Americans")),
          new Scenario(
              "Domination 1914 No Man's Land",
              "domination_1914_no_mans_land",
              List.of(
                  "Germany",
                  "France",
                  "Serbia",
                  "Austria",
                  "Italy",
                  "Arabia",
                  "Turkey",
                  "Britain",
                  "Russia",
                  "Communists",
                  "USA")),
          new Scenario(
              "Napoleonic Empires",
              "napoleonic_empires",
              List.of(
                  "France",
                  "UnitedKingdom",
                  "Spain",
                  "KingdomOfPrussia",
                  "Sweden",
                  "AustrianEmpire",
                  "OttomanEmpire",
                  "Russia")),
          new Scenario(
              "270BC",
              "270bc",
              List.of(
                  "Carthage",
                  "RomanRepublic",
                  "GreekCityStates",
                  "Macedonia",
                  "Egypt",
                  "Seleucid",
                  "Parthia",
                  "Numidia")),
          new Scenario(
              "Feudal Japan",
              "feudal_japan",
              List.of(
                  "Chosokabe",
                  "Shimazu",
                  "Ryuzoji",
                  "Otomo",
                  "Mori",
                  "Satomi",
                  "Date",
                  "Hatakeyama",
                  "Asakura",
                  "Hojo",
                  "Urakami",
                  "Yamana",
                  "Uesugi",
                  "Takeda",
                  "Oda",
                  "Miyoshi",
                  "Asai")),
          new Scenario(
              "Middle Earth - Battle for Arda (v2)",
              "battle_for_arda",
              List.of(
                  "Saruman",
                  "Angmar",
                  "Mordor",
                  "Arnor",
                  "Gondor",
                  "Northmen",
                  "Lorien",
                  "Orcs",
                  "Rhun",
                  "HighElves",
                  "WoodlandRealm",
                  "Harad",
                  "DolGuldur",
                  "Freefolk",
                  "Dwarves",
                  "Rohan")),
          new Scenario("Civil War: A House Divided", "civil_war", List.of("Confederate", "Union")),
          new Scenario(
              "Total World War: December 1941 3.0",
              "total_world_war",
              List.of(
                  "Germany",
                  "VichyFrance",
                  "DanubeAxis",
                  "Finland",
                  "Russia",
                  "Japan",
                  "Manchuria",
                  "Thailand",
                  "China",
                  "Britain",
                  "Canada",
                  "ExiledAllies",
                  "Egypt",
                  "SouthAfrica",
                  "India",
                  "Australia",
                  "Italy",
                  "Usa")));

  /** The badges that are not about one scenario. */
  static final List<Badge> GENERAL =
      List.of(
          new Badge("first_victory", "First Victory", "1 win against players"),
          new Badge("conqueror", "Conqueror", "10 wins against players"),
          new Badge("veteran", "Veteran", "10 finished games"),
          new Badge("commander", "Commander", "50 finished games"),
          new Badge("rated_debut", "Rated Debut", "1 rated game"),
          new Badge("rising_star", "Rising Star", "A rating of 1300"),
          new Badge("elite", "Elite", "A rating of 1500"),
          new Badge("world_traveller", "World Traveller", "Finished games on 5 maps"),
          new Badge(
              "brothers_in_arms", "Brothers in Arms", "A win with another player on your team"),
          new Badge("iron_will", "Iron Will", "10 finished games without resigning"));

  /** The games against players a nation's unit icon needs, by unit; other units need none. */
  private static final Map<String, Integer> GAMES_NEEDED =
      Map.of(
          "armour", 1,
          "fighter", 1,
          "transport", 1,
          "bomber", 5,
          "destroyer", 5,
          "submarine", 5,
          "battleship", 10,
          "carrier", 10);

  /**
   * @param id What the server stores and a profile names.
   * @param description What it needs.
   */
  record Badge(String id, String name, String description) {}

  /**
   * @param name The exact name of its game XML, which is the name of the server's games.
   * @param map The folder of its map.
   * @param nations The ones to win with for the Map Master badge, in the game's player order.
   */
  record Scenario(String name, String map, List<String> nations) {
    /** The name as the server compares it: in lower case, without spaces, "_" and "-". */
    String key() {
      return name.toLowerCase(Locale.ROOT).replaceAll("[ _-]", "");
    }
  }

  /** The three badges of a scenario: the first win, 10 wins, a win with every nation. */
  static List<Badge> mapBadges(final Scenario scenario) {
    return List.of(
        new Badge("map_win:" + scenario.key(), scenario.name() + " – First win", "1 win"),
        new Badge("map_wins10:" + scenario.key(), scenario.name() + " – 10 wins", "10 wins"),
        new Badge(
            "map_master:" + scenario.key(),
            scenario.name() + " – Map Master",
            "A win with every nation"));
  }

  /** Every badge there is. */
  static List<Badge> catalog() {
    return Stream.concat(
            GENERAL.stream(), SCENARIOS.stream().flatMap(scenario -> mapBadges(scenario).stream()))
        .toList();
  }

  /** The badge of an id; none for the id of a newer server. */
  static Optional<Badge> badge(final String id) {
    return catalog().stream().filter(badge -> badge.id().equals(id)).findFirst();
  }

  /** The scenario of a {@link Scenario#key}, as a profile's map progress names it. */
  static Optional<Scenario> scenario(final String key) {
    return SCENARIOS.stream().filter(scenario -> scenario.key().equals(key)).findFirst();
  }

  /**
   * The ended games against other players a profile icon needs before it can be picked: the units
   * of {@link #NATIONS} except infantry and artillery, for every nation at once. Flags, the neutral
   * units ({@code unit:<unit>}) and the default icon need none.
   */
  static OptionalInt gamesNeeded(final String icon) {
    final int slash = icon.indexOf('/');
    if (!icon.startsWith("unit:") || slash < 0) {
      return OptionalInt.empty();
    }
    final Integer games = GAMES_NEEDED.get(icon.substring(slash + 1));
    return games != null && NATIONS.contains(icon.substring("unit:".length(), slash))
        ? OptionalInt.of(games)
        : OptionalInt.empty();
  }

  /** Whether a player with so many ended games against other players may pick the icon. */
  static boolean isUnlocked(final String icon, final int gamesAgainstPlayers) {
    final OptionalInt needed = gamesNeeded(icon);
    return needed.isEmpty() || gamesAgainstPlayers >= needed.getAsInt();
  }

  /** What a locked icon needs in words, eg "5 games against players". */
  static String requirement(final int games) {
    return games + (games == 1 ? " game" : " games") + " against players";
  }
}
