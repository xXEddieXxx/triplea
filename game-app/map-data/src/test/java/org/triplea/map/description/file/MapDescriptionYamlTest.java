package org.triplea.map.description.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;

class MapDescriptionYamlTest {

  @ParameterizedTest
  @MethodSource
  void isValid(final MapDescriptionYaml mapDescriptionYaml) {
    assertThat(mapDescriptionYaml.isValid(Path.of(""))).isTrue();
  }

  @SuppressWarnings("unused")
  static List<MapDescriptionYaml> isValid() {
    return List.of(
        MapDescriptionYaml.builder()
            .yamlFileLocation(Path.of("/path/on/disk/map.yml"))
            .mapName("map name")
            .mapGameList(
                List.of(
                    MapDescriptionYaml.MapGame.builder() //
                        .gameName("game name")
                        .xmlFileName("path.xml")
                        .build()))
            .build());
  }

  @Test
  void getGameXmlPathByGameName() throws Exception {
    final Path mapFolder =
        Path.of(
            MapDescriptionYamlTest.class.getClassLoader().getResource("map_yml_example").toURI());
    final Path ymlFile = mapFolder.resolve(MapDescriptionYaml.MAP_YAML_FILE_NAME);

    final MapDescriptionYaml mapDescriptionYaml =
        MapDescriptionYaml.fromFile(ymlFile)
            .orElseThrow(
                () -> new IllegalStateException("Unexpected failure to parse map.yml file"));

    final Optional<Path> gameFilePath = mapDescriptionYaml.getGameXmlPathByGameName("Great Game");
    assertThat(gameFilePath)
        .contains(mapFolder.resolve("games").resolve("game1").resolve("game-file.xml"));
  }

  @Test
  @DisplayName("A save of a game the map renamed since finds the XML of a map's only game")
  void gameXmlPathForSavedGameOfRenamedGame() throws Exception {
    final Path mapFolder = givenExampleMapFolder();
    final MapDescriptionYaml mapDescriptionYaml = givenExampleMapYaml(mapFolder);

    final Optional<Path> gameFilePath =
        mapDescriptionYaml.getGameXmlPathForSavedGame("Great Game: Old Name");

    assertThat(gameFilePath)
        .as("the map has one game, 'Great Game', which the saved game is a version of")
        .contains(mapFolder.resolve("games").resolve("game1").resolve("game-file.xml"));
  }

  @Test
  @DisplayName("A saved game name that a map of several games lacks finds no XML and warns nobody")
  void gameXmlPathForSavedGameNotInMapOfSeveralGames() throws Exception {
    final Path mapFolder = givenExampleMapFolder();
    final MapDescriptionYaml mapDescriptionYaml =
        MapDescriptionYaml.builder()
            .yamlFileLocation(mapFolder.resolve(MapDescriptionYaml.MAP_YAML_FILE_NAME))
            .mapName("example map")
            .game(
                MapDescriptionYaml.MapGame.builder()
                    .gameName("Great Game")
                    .xmlFileName("game-file.xml")
                    .build())
            .game(
                MapDescriptionYaml.MapGame.builder().gameName("Other").xmlFileName("o.xml").build())
            .build();
    final ListAppender<ILoggingEvent> log = givenLogOf(MapDescriptionYaml.class);

    final Optional<Path> gameFilePath;
    try {
      gameFilePath = mapDescriptionYaml.getGameXmlPathForSavedGame("Renamed");
    } finally {
      ((Logger) LoggerFactory.getLogger(MapDescriptionYaml.class)).detachAppender(log);
    }

    assertThat(gameFilePath).as("no game of that name, and no only game").isEmpty();
    assertThat(log.list)
        .as("warnings show as an error dialog, and a renamed game is no error")
        .noneMatch(event -> event.getLevel().isGreaterOrEqual(Level.WARN));
  }

  private static Path givenExampleMapFolder() throws Exception {
    return Path.of(
        MapDescriptionYamlTest.class.getClassLoader().getResource("map_yml_example").toURI());
  }

  private static MapDescriptionYaml givenExampleMapYaml(final Path mapFolder) {
    return MapDescriptionYaml.fromFile(mapFolder.resolve(MapDescriptionYaml.MAP_YAML_FILE_NAME))
        .orElseThrow();
  }

  private static ListAppender<ILoggingEvent> givenLogOf(final Class<?> type) {
    final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    ((Logger) LoggerFactory.getLogger(type)).addAppender(appender);
    return appender;
  }

  @Test
  void findGameNameFromXmlFileName_PositiveCase() {
    final MapDescriptionYaml mapDescriptionYaml =
        MapDescriptionYaml.builder()
            .yamlFileLocation(Path.of("/path/on/disk/map.yml"))
            .mapName("map name")
            .mapGameList(
                List.of(
                    MapDescriptionYaml.MapGame.builder() //
                        .gameName("game name")
                        .xmlFileName("path.xml")
                        .build()))
            .build();

    final String gameName =
        mapDescriptionYaml.findGameNameFromXmlFileName(Path.of("/root/path.xml"));

    assertThat(gameName).isEqualTo("game name");
  }

  @Test
  void findGameNameFromXmlFileName_NegativeCase() {
    final MapDescriptionYaml mapDescriptionYaml =
        MapDescriptionYaml.builder()
            .yamlFileLocation(Path.of("/path/on/disk/map.yml"))
            .mapName("map name")
            .mapGameList(
                List.of(
                    MapDescriptionYaml.MapGame.builder() //
                        .gameName("game name")
                        .xmlFileName("path.xml")
                        .build()))
            .build();

    assertThrows(
        IllegalStateException.class,
        () -> mapDescriptionYaml.findGameNameFromXmlFileName(Path.of("DNE.xml")));
  }
}
