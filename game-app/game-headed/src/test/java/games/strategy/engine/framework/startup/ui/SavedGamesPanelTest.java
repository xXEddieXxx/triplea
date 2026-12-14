package games.strategy.engine.framework.startup.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import games.strategy.engine.data.GameData;
import games.strategy.engine.framework.GameDataManager;
import games.strategy.engine.framework.I18nEngineFramework;
import games.strategy.engine.framework.I18nResourceBundle;
import games.strategy.engine.framework.map.download.MapBrowserView;
import games.strategy.engine.framework.startup.ui.SaveDetails.GameKind;
import games.strategy.engine.framework.startup.ui.SaveDetails.Nation;
import games.strategy.engine.framework.startup.ui.SavedGamesPanel.SaveKind;
import games.strategy.engine.framework.startup.ui.SavedGamesPanel.SavedGame;
import games.strategy.engine.framework.startup.ui.SavedGamesPanel.SortOrder;
import games.strategy.engine.framework.ui.SelectionBar;
import games.strategy.engine.posted.game.pbem.IEmailSender;
import games.strategy.triplea.settings.ClientSetting;
import games.strategy.triplea.xml.TestMapGameData;
import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sonatype.goodies.prefs.memory.MemoryPreferences;

final class SavedGamesPanelTest {
  @TempDir Path savedGames;

  @BeforeEach
  void setUpClientSettings() {
    ClientSetting.setPreferences(new MemoryPreferences());
  }

  @AfterEach
  void resetClientSettingPreferences() {
    ClientSetting.resetPreferences();
  }

  @DisplayName("Saves and auto saves are listed together, newest first")
  @Test
  void newestFirst() throws IOException {
    givenSave(savedGames.resolve("older.tsvg"), 1000);
    givenSave(savedGames.resolve("autoSave").resolve("autosave_round_2.tsvg"), 3000);
    givenSave(savedGames.resolve("Global 1940 round 3.tsvg"), 2000);

    assertThat(
            SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave")).stream()
                .map(savedGame -> savedGame.name() + " " + savedGame.kind()))
        .as("the game played last is the one most often continued")
        .containsExactly(
            "autosave_round_2 " + SaveKind.AUTO_SAVE,
            "Global 1940 round 3 " + SaveKind.SAVED,
            "older " + SaveKind.SAVED);
  }

  @DisplayName("Files that this version does not save are left out, eg old .svg saves")
  @Test
  void onlySavesOfThisVersion() throws IOException {
    givenSave(savedGames.resolve("Global 1940 round 3.tsvg"), 1000);
    givenSave(savedGames.resolve("map picture.svg"), 3000);
    givenSave(savedGames.resolve("old game.tsvg.gz"), 5000);
    givenSave(savedGames.resolve("notes.txt"), 9000);

    assertThat(
            SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave")).stream()
                .map(SavedGame::name))
        .as("loading the other files would fail; a missing auto save folder lists nothing")
        .containsExactly("Global 1940 round 3");
  }

  @DisplayName("A save with the ending in capitals is listed too, as Windows does not care")
  @Test
  void endingInCapitals() throws IOException {
    givenSave(savedGames.resolve("Game.TSVG"), 1000);

    assertThat(
            SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave")).stream()
                .map(SavedGame::name))
        .as("Other file... opens it, the list must show it")
        .containsExactly("Game");
  }

  @DisplayName("A save of today or yesterday says so, older ones show their date")
  @Test
  void whenSavedReadsLikeAPerson() {
    final ZoneId zone = ZoneId.of("Europe/Berlin");
    final LocalDate today = LocalDate.of(2026, 10, 27);
    final I18nResourceBundle bundle = I18nEngineFramework.get();

    final String todays =
        SavedGamesPanel.whenSaved(bundle, Instant.parse("2026-10-27T16:33:00Z"), today, zone);
    final String yesterdays =
        SavedGamesPanel.whenSaved(bundle, Instant.parse("2026-10-26T08:05:00Z"), today, zone);
    final String older =
        SavedGamesPanel.whenSaved(bundle, Instant.parse("2026-10-12T16:33:00Z"), today, zone);

    assertThat(List.of(todays, yesterdays, older))
        .as("the newest saves are found by when, not by a date to decode")
        .satisfiesExactly(
            text -> assertThat(text).startsWith(bundle.getText("startup.LoadGamePanel.Today", "")),
            text ->
                assertThat(text).startsWith(bundle.getText("startup.LoadGamePanel.Yesterday", "")),
            text ->
                assertThat(text)
                    .doesNotStartWith(bundle.getText("startup.LoadGamePanel.Today", "")));
  }

  @DisplayName("An auto save shows when it was saved in words, not its file name")
  @Test
  void autoSaveNamesReadable() {
    assertThat(
            List.of(
                SavedGamesPanel.readableAutoSaveName("autosaveAfterGermansCombatMove"),
                SavedGamesPanel.readableAutoSaveName("autosave_round_even"),
                SavedGamesPanel.readableAutoSaveName("autosave")))
        .as("a name without words beyond 'autosave' stays as it is")
        .containsExactly("After germans combat move", "Round even", "autosave");
  }

  @DisplayName("The search finds saves by a part of their name, ignoring case")
  @Test
  void searchFindsByName() throws IOException {
    givenSave(savedGames.resolve("Global 1940 round 3.tsvg"), 3000);
    givenSave(savedGames.resolve("Pacific round 1.tsvg"), 2000);
    givenSave(savedGames.resolve("global practice.tsvg"), 1000);
    final List<SavedGame> all =
        SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave"));

    assertThat(SavedGamesPanel.matching(all, "  GLOBAL ").stream().map(SavedGame::name))
        .as("both Global saves, newest first; the spaces of the search do not count")
        .containsExactly("Global 1940 round 3", "global practice");
  }

  @DisplayName("Continue shows only while a save is chosen")
  @Test
  void continueOnlyWithASave() throws IOException {
    givenSave(savedGames.resolve("Pacific round 1.tsvg"), 1000);
    final List<SavedGame> found =
        SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave"));
    final I18nResourceBundle bundle = I18nEngineFramework.get();
    final SavedGamesPanel panel = new SavedGamesPanel(bundle, save -> {}, () -> {});
    final JButton load = findContinue(panel, bundle);

    panel.show(List.of());
    final boolean shownWithoutSaves = load.isVisible();
    panel.show(found);

    assertThat(shownWithoutSaves)
        .as("a large button that does nothing confuses a new player")
        .isFalse();
    assertThat(load.isVisible()).as("the newest save is chosen, it can go on").isTrue();
  }

  @DisplayName("Deleting several saves names how many and which")
  @Test
  void deleteQuestionNamesTheSaves() throws IOException {
    givenSave(savedGames.resolve("Pacific round 1.tsvg"), 3000);
    givenSave(savedGames.resolve("Global 1940 round 3.tsvg"), 2000);
    givenSave(savedGames.resolve("older.tsvg"), 1000);
    final List<SavedGame> found =
        SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave"));
    final I18nResourceBundle bundle = I18nEngineFramework.get();

    final String several = SavedGamesPanel.deleteQuestion(bundle, found);
    final String one = SavedGamesPanel.deleteQuestion(bundle, found.subList(0, 1));

    assertThat(several)
        .as("the player sees what goes before it is gone")
        .startsWith(bundle.getText("startup.LoadGamePanel.DeleteQuestion", 3))
        .contains("Pacific round 1", "Global 1940 round 3", "older");
    assertThat(one)
        .as("one save is named in the question itself")
        .isEqualTo(bundle.getText("startup.LoadGamePanel.DeleteQuestionOne", "Pacific round 1"));
  }

  @DisplayName("Deleting saves removes their files and their rows, the others stay")
  @Test
  void deleteRemovesFilesAndRows() throws IOException {
    givenSave(savedGames.resolve("Pacific round 1.tsvg"), 3000);
    givenSave(savedGames.resolve("Global 1940 round 3.tsvg"), 2000);
    givenSave(savedGames.resolve("older.tsvg"), 1000);
    final List<SavedGame> found =
        SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave"));
    final SavedGamesPanel panel =
        new SavedGamesPanel(I18nEngineFramework.get(), save -> {}, () -> {});
    panel.show(found);

    panel.delete(found.subList(0, 2), Files::delete);

    assertThat(savedGames.resolve("Pacific round 1.tsvg")).as("deleted").doesNotExist();
    assertThat(savedGames.resolve("Global 1940 round 3.tsvg")).as("deleted").doesNotExist();
    assertThat(savedGames.resolve("older.tsvg")).as("not chosen, kept").exists();
    assertThat(shownNames(panel)).as("the list shows only what is left").containsExactly("older");
  }

  @DisplayName("Renaming moves the file to the new name, but not over another save")
  @Test
  void renameMovesTheFile() throws IOException {
    givenSave(savedGames.resolve("Pacific round 1.tsvg"), 3000);
    givenSave(savedGames.resolve("older.tsvg"), 1000);
    final I18nResourceBundle bundle = I18nEngineFramework.get();

    final Path renamed =
        SavedGamesPanel.rename(bundle, savedGames.resolve("Pacific round 1.tsvg"), " Pacific ");

    assertThat(renamed)
        .as("trimmed, same folder and ending")
        .isEqualTo(savedGames.resolve("Pacific.tsvg"));
    assertThat(savedGames.resolve("Pacific round 1.tsvg")).as("moved").doesNotExist();
    assertThatThrownBy(() -> SavedGamesPanel.rename(bundle, renamed, "older"))
        .as("another save must not be overwritten")
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SavedGamesPanel.rename(bundle, renamed, "a/b"))
        .as("a slash would move it to another folder")
        .isInstanceOf(IllegalArgumentException.class);
  }

  @DisplayName("Renaming that changes only the case renames the file, also on Windows")
  @Test
  void renameChangingOnlyTheCase() throws IOException {
    givenSave(savedGames.resolve("pacific.tsvg"), 1000);

    SavedGamesPanel.rename(
        I18nEngineFramework.get(), savedGames.resolve("pacific.tsvg"), "Pacific");

    try (Stream<Path> files = Files.list(savedGames)) {
      assertThat(files.map(file -> file.getFileName().toString()))
          .as(
              "a move to the same file does nothing where case does not count; no file is left over")
          .containsExactly("Pacific.tsvg");
    }
  }

  @DisplayName("A save whose reading fails with an Error shows as unreadable, not as being read")
  @Test
  void errorWhileReading() throws IOException {
    final Path save = givenRealSave("Revised.tsvg");

    assertThat(
            SavedGamesPanel.readDetails(
                save,
                map -> {
                  throw new StackOverflowError("too deep");
                }))
        .as("without a result the details said 'Reading' forever")
        .isEmpty();
  }

  @DisplayName("A row is not read once its page no longer shows, eg closed before its turn came")
  @Test
  void rowsOfAClosedPageAreNotRead() throws Exception {
    ClientSetting.mapBrowserView.setValue(MapBrowserView.TILES);
    givenRealSave("chosen.tsvg");
    givenRealSave("row.tsvg");
    final List<SavedGame> found =
        SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave"));
    final SavedGamesPanel panel =
        new SavedGamesPanel(I18nEngineFramework.get(), save -> {}, () -> {});
    final JList<SavedGame> list = findSavedGamesList(panel);
    SwingUtilities.invokeAndWait(() -> panel.show(found));
    // the first is chosen and read for the details; the other is only a row
    final SavedGame row = found.get(1);

    SwingUtilities.invokeAndWait(
        () -> list.getCellRenderer().getListCellRendererComponent(list, row, 1, false, false));
    SavedGamesPanel.ROW_READER.submit(() -> {}).get();
    SwingUtilities.invokeAndWait(() -> {});

    assertThat(panel.wasRead(row))
        .as("the page is not showing: reading its rows only kept the reader busy")
        .isFalse();
  }

  @DisplayName("Sorted by name, case does not count; newest first is the default")
  @Test
  void sortedByName() throws IOException {
    givenSave(savedGames.resolve("b game.tsvg"), 3000);
    givenSave(savedGames.resolve("A game.tsvg"), 1000);
    givenSave(savedGames.resolve("c game.tsvg"), 2000);
    final List<SavedGame> found =
        SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave"));

    assertThat(SavedGamesPanel.sorted(found, SortOrder.NAME).stream().map(SavedGame::name))
        .as("alphabetical as a player reads it")
        .containsExactly("A game", "b game", "c game");
    assertThat(SavedGamesPanel.sorted(found, SortOrder.NEWEST).stream().map(SavedGame::name))
        .as("the game played last first")
        .containsExactly("b game", "c game", "A game");
  }

  @DisplayName("A save tells its game, round, nations with their players and its email recipients")
  @Test
  void detailsReadFromASave() throws IOException {
    final GameData data = TestMapGameData.REVISED.getGameData();
    data.getProperties().set(IEmailSender.SUBJECT, "Revised");
    data.getProperties().set(IEmailSender.RECIPIENTS, "anna@example.org");
    data.getPlayerList().getPlayerId("Germans").setWhoAmI("AI:Hard (AI)");
    final Path save = savedGames.resolve("Revised.tsvg");
    try (OutputStream out = Files.newOutputStream(save)) {
      GameDataManager.saveGame(out, data);
    }

    final SaveDetails details = SavedGamesPanel.readDetails(save, map -> "").orElseThrow();

    assertThat(details.gameName()).as("the game of the save").isEqualTo(data.getGameName());
    assertThat(details.round()).as("where it stands").isEqualTo(data.getSequence().getRound());
    assertThat(details.kind()).as("its email settings make it one").isEqualTo(GameKind.EMAIL);
    assertThat(details.postedTo()).as("who gets the turns").isEqualTo("anna@example.org");
    assertThat(details.nations())
        .as("who plays which nation, as the save recorded it")
        .contains(new Nation("Germans", "Hard (AI)"));
  }

  @DisplayName("A game with players on other computers is a network game")
  @Test
  void networkGame() {
    final GameData data = TestMapGameData.REVISED.getGameData();
    data.getPlayerList().getPlayerId("Russians").setWhoAmI("Human:Client");

    assertThat(SaveDetails.of(data, map -> "").kind())
        .as("the host records the other computers' players as Client")
        .isEqualTo(GameKind.NETWORK);
  }

  @DisplayName("A file that is no save shows as unreadable, without a dialog")
  @Test
  void unreadableSave() throws IOException {
    givenSave(savedGames.resolve("broken.tsvg"), 1000);

    assertThat(SavedGamesPanel.readDetails(savedGames.resolve("broken.tsvg"), map -> ""))
        .as("the page says it cannot be read")
        .isEmpty();
  }

  @DisplayName("Choosing several saves offers to delete them all in the bar above the list")
  @Test
  void severalChosenOfferBatchDelete() throws IOException {
    givenSave(savedGames.resolve("Pacific round 1.tsvg"), 3000);
    givenSave(savedGames.resolve("Global 1940 round 3.tsvg"), 2000);
    givenSave(savedGames.resolve("older.tsvg"), 1000);
    final I18nResourceBundle bundle = I18nEngineFramework.get();
    final SavedGamesPanel panel = new SavedGamesPanel(bundle, save -> {}, () -> {});
    panel.show(SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave")));
    final JButton deleteAll = findBatchDelete(panel);
    final boolean offeredForOne = deleteAll.isVisible();

    findSavedGamesList(panel).setSelectionInterval(0, 1);

    assertThat(offeredForOne).as("one chosen save: the bar says how to choose several").isFalse();
    assertThat(deleteAll.isVisible()).as("two chosen: delete both at once").isTrue();
    assertThat(deleteAll.getText())
        .isEqualTo(bundle.getText("startup.LoadGamePanel.DeleteCount", 2));
  }

  @DisplayName("The plain list shows a save on one slim line, as the map browser's compact list")
  @Test
  void plainListIsOneLine() throws IOException {
    ClientSetting.mapBrowserView.setValue(MapBrowserView.LIST);
    givenSave(savedGames.resolve("Pacific round 1.tsvg"), 3000);
    final SavedGamesPanel panel =
        new SavedGamesPanel(I18nEngineFramework.get(), save -> {}, () -> {});
    panel.show(SavedGamesPanel.findSavedGames(savedGames, savedGames.resolve("autoSave")));
    final JList<SavedGame> list = findSavedGamesList(panel);

    final Component cell =
        list.getCellRenderer()
            .getListCellRendererComponent(list, list.getModel().getElementAt(0), 0, false, false);
    cell.setSize(600, cell.getPreferredSize().height);
    ((Container) cell).doLayout();
    final List<Component> texts =
        allComponents((Container) cell).filter(JLabel.class::isInstance).toList();

    assertThat(texts).hasSize(2);
    assertThat(texts.get(1).getY())
        .as("when it was saved stands beside the name, not below it")
        .isEqualTo(texts.get(0).getY());
    assertThat(texts.get(1).getX()).isGreaterThan(texts.get(0).getX());
  }

  @DisplayName("The saves show in the view chosen in the map browser, eg as tiles")
  @Test
  void viewOfTheMapBrowser() {
    ClientSetting.mapBrowserView.setValue(MapBrowserView.TILES);

    final JList<?> list =
        findList(new SavedGamesPanel(I18nEngineFramework.get(), save -> {}, () -> {}));

    assertThat(list.getLayoutOrientation())
        .as("tiles wrap in rows at the width of the list")
        .isEqualTo(JList.HORIZONTAL_WRAP);
  }

  private static List<String> shownNames(final SavedGamesPanel panel) {
    final JList<?> list = findList(panel);
    return IntStream.range(0, list.getModel().getSize())
        .mapToObj(index -> ((SavedGame) list.getModel().getElementAt(index)).name())
        .toList();
  }

  private static JList<?> findList(final Container container) {
    return allComponents(container)
        .filter(JList.class::isInstance)
        .map(JList.class::cast)
        .findFirst()
        .orElseThrow();
  }

  private static JButton findContinue(final Container container, final I18nResourceBundle bundle) {
    final String title = bundle.getText("startup.LoadGamePanel.Load");
    return allComponents(container)
        .filter(JButton.class::isInstance)
        .map(JButton.class::cast)
        .filter(button -> button.getText().startsWith(title))
        .findFirst()
        .orElseThrow();
  }

  /** The selection bar's delete, the one button with an icon there. */
  private static JButton findBatchDelete(final Container container) {
    return allComponents(container)
        .filter(JButton.class::isInstance)
        .map(JButton.class::cast)
        .filter(button -> button.getIcon() != null && button.getParent() instanceof SelectionBar)
        .findFirst()
        .orElseThrow();
  }

  private static Stream<Component> allComponents(final Container container) {
    return Arrays.stream(container.getComponents())
        .flatMap(
            component ->
                Stream.concat(
                    Stream.of(component),
                    component instanceof Container inner ? allComponents(inner) : Stream.empty()));
  }

  @SuppressWarnings("unchecked")
  private static JList<SavedGame> findSavedGamesList(final Container container) {
    return (JList<SavedGame>) findList(container);
  }

  private Path givenRealSave(final String name) throws IOException {
    final Path save = savedGames.resolve(name);
    try (OutputStream out = Files.newOutputStream(save)) {
      GameDataManager.saveGame(out, TestMapGameData.REVISED.getGameData());
    }
    return save;
  }

  private static void givenSave(final Path file, final long lastModifiedMillis) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, "save");
    Files.setLastModifiedTime(file, FileTime.fromMillis(lastModifiedMillis));
  }
}
