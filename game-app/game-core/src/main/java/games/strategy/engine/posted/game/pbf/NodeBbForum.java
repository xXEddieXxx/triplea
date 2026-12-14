package games.strategy.engine.posted.game.pbf;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.triplea.UrlConstants;
import games.strategy.triplea.settings.ClientSetting;
import java.util.List;
import java.util.Optional;

/**
 * A NodeBB forum of play by forum (as TripleA Mobile's {@code Forum}): the name a game keeps in
 * {@link IForumPoster#NAME}, a label and a line about it, its address, its name for "last answered
 * first" in a category, the categories games are played in (the usual one first), the category that
 * holds them all, what its bot protection asks for, and the setting that keeps the player's browser
 * session there, encrypted.
 */
public record NodeBbForum(
    String name,
    String label,
    String about,
    String url,
    String recentlyRepliedSort,
    List<Category> gameCategories,
    int playByForumCategory,
    BotProtection botProtection,
    ClientSetting<char[]> session) {

  /** A forum category games are played in. */
  public record Category(int id, String label) {}

  /** What a forum's bot protection asks every request to carry. */
  public enum BotProtection {
    NONE,
    /**
     * The cookie of the forum's nodebb-plugin-proof-of-life, {@code nbb_human=1}:
     * axisandallies.org's Cloudflare rule lets requests that carry it through, all others get a
     * challenge.
     */
    PROOF_OF_LIFE_COOKIE
  }

  public static final NodeBbForum TRIPLEA =
      new NodeBbForum(
          NodeBbForumPoster.TRIPLEA_FORUM_DISPLAY_NAME,
          "TripleA forum",
          "Official TripleA forum",
          UrlConstants.TRIPLEA_FORUM,
          "recently_replied",
          List.of(new Category(NodeBbGameThreads.TRIPLEA_PLAY_BY_FORUM_CATEGORY, "Play by Forum")),
          NodeBbGameThreads.TRIPLEA_PLAY_BY_FORUM_CATEGORY,
          BotProtection.NONE,
          ClientSetting.tripleaForumSession);

  /** The game categories of "Play Online Axis &amp; Allies" (65); its others hold no games. */
  public static final NodeBbForum AXIS_AND_ALLIES =
      new NodeBbForum(
          NodeBbForumPoster.AXIS_AND_ALLIES_ORG_DISPLAY_NAME,
          "AxisAndAllies.org",
          "Axis & Allies community",
          UrlConstants.AXIS_AND_ALLIES_FORUM,
          // an older NodeBB: it reads "recently_replied" as unknown and lists the oldest first
          "newest_to_oldest",
          List.of(
              new Category(16, "Play Boardgames"),
              new Category(29, "League"),
              new Category(25, "Tournaments"),
              new Category(33, "Team Games")),
          65,
          BotProtection.PROOF_OF_LIFE_COOKIE,
          ClientSetting.aaForumSession);

  /** The forums of play by forum, as the setup screen and the Play by forum page offer them. */
  public static final List<NodeBbForum> ALL = List.of(TRIPLEA, AXIS_AND_ALLIES);

  /** The forum a game names, eg in a save; empty for a name of no known forum. */
  public static Optional<NodeBbForum> ofName(final String name) {
    return ALL.stream().filter(forum -> forum.name.equals(name)).findFirst();
  }

  /** The forum at the address, with or without a slash at the end; empty for another address. */
  public static Optional<NodeBbForum> ofUrl(final String url) {
    final String bare = withoutSlash(url);
    return ALL.stream().filter(forum -> withoutSlash(forum.url).equals(bare)).findFirst();
  }

  private static String withoutSlash(final String url) {
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }

  /** The same forum at another address, eg a stub of it in a test. */
  @VisibleForTesting
  public NodeBbForum at(final String otherUrl) {
    return new NodeBbForum(
        name,
        label,
        about,
        otherUrl,
        recentlyRepliedSort,
        gameCategories,
        playByForumCategory,
        botProtection,
        session);
  }

  /** The browser session kept for the forum; empty while signed out. */
  public Optional<String> keptSession() {
    return session.getValue().filter(value -> value.length > 0).map(String::valueOf);
  }

  /** The name the forum choices show. */
  @Override
  public String toString() {
    return label;
  }
}
