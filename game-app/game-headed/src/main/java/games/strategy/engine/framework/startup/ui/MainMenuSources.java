package games.strategy.engine.framework.startup.ui;

import com.google.common.base.Suppliers;
import feign.FeignException;
import games.strategy.engine.framework.map.file.system.loader.InstalledMapsListing;
import games.strategy.engine.framework.startup.ui.ForumTopics.ForumTopic;
import games.strategy.engine.framework.startup.ui.UpdatesFeed.Update;
import games.strategy.triplea.settings.ClientSetting;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.triplea.config.product.ProductVersionReader;
import org.triplea.domain.data.SystemIdLoader;
import org.triplea.http.client.ClientIdentifiers;
import org.triplea.http.client.latest.version.LatestVersionClient;
import org.triplea.http.client.latest.version.LatestVersionResponse;
import org.triplea.http.client.lobby.maps.listing.MapDownloadItem;
import org.triplea.http.client.maps.listing.MapsClient;

/**
 * Where the main menu reads what it shows besides its entries: the installed maps and those to
 * download, the game played last, the newest topics of the forum, the newest TripleA versions,
 * whether this one is the latest. Each is called off the EDT. How busy the lobby is, is not among
 * them: the lobby server does not tell it without a login.
 */
record MainMenuSources(
    Supplier<InstalledMapsListing> installedMaps,
    Supplier<List<MapDownloadItem>> mapsToDownload,
    Supplier<Optional<Path>> lastGame,
    Supplier<List<ForumTopic>> forumTopics,
    Supplier<List<Update>> gameReleases,
    Supplier<Optional<LatestVersionResponse>> latestVersion) {

  /** The maps folder, the lobby server, the forum and GitHub. */
  static MainMenuSources live() {
    return new MainMenuSources(
        InstalledMapsListing::parseMapFiles,
        // read once for the map of the day and the updates both
        Suppliers.memoize(Listing::fetchQuietly),
        MainMenuSources::lastGameXml,
        ForumTopics::fetchNewest,
        UpdatesFeed::fetchReleases,
        () ->
            LatestVersionClient.fetchLatestVersion(
                ClientSetting.lobbyUri.getValueOrThrow(),
                ProductVersionReader.getCurrentVersion()));
  }

  /**
   * The game XML last started or chosen on this computer, which the game selection keeps as its
   * default game; empty for a new player.
   */
  private static Optional<Path> lastGameXml() {
    // shortcut: an autosave left there by a network game is no map, the panel then picks as for a
    // new player; reading the map from the save would mean loading it.
    return ClientSetting.defaultGameUri
        .getValue()
        .filter(uri -> uri.startsWith("file:") && uri.toLowerCase(Locale.ROOT).endsWith(".xml"))
        .flatMap(
            uri -> {
              try {
                return Optional.of(Path.of(URI.create(uri)));
              } catch (final IllegalArgumentException e) {
                return Optional.empty();
              }
            });
  }

  @Slf4j
  private static final class Listing {
    /**
     * The maps of the lobby server; empty offline. Unlike the maps window, the menu does not report
     * a failure: it shows the installed maps then.
     */
    static List<MapDownloadItem> fetchQuietly() {
      try {
        return MapsClient.newClient(
                ClientSetting.lobbyUri.getValueOrThrow(),
                ClientIdentifiers.builder().systemId(SystemIdLoader.load().getValue()).build())
            .fetchMapListing()
            .getMaps();
      } catch (final FeignException e) {
        log.info("The list of maps could not be read: {}", e.getMessage());
        return List.of();
      }
    }
  }
}
