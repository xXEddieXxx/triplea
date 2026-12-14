package games.strategy.triplea.settings;

import com.google.common.base.Preconditions;
import games.strategy.engine.framework.ui.BackBar;
import games.strategy.engine.framework.ui.MainWindowPages;
import games.strategy.engine.framework.ui.PageHost;
import games.strategy.triplea.settings.SaveFunction.SaveResult;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * The settings, laid out by {@link SettingsPage}: one section per {@code SettingType}, chosen on
 * the left or found by the search. They show as a page of a window, the main window's or the
 * game's. All data needed to render the settings UI is pulled from the {@code ClientSetting} enum.
 * Changes are saved when the settings are left, by the link back in their {@link BackBar}, Escape,
 * the back button of the mouse, or when another page or a game replaces them; if a value is
 * invalid, the link back says which and asks whether to leave anyway, keeping the old value.
 *
 * @see ClientSetting
 */
@SuppressWarnings("ImmutableEnumChecker") // Enum singleton pattern
public enum SettingsWindow {
  INSTANCE;

  private static final String TITLE = "Settings";

  // the window showing the settings as its page
  private @Nullable PageHost pageHost;
  private @Nullable SettingsPage page;
  // eg the game applying what changed, once the settings are left
  private Runnable whenClosed = () -> {};

  public static void updateLookAndFeel() {
    Optional.ofNullable(INSTANCE.page)
        .map(SettingsPage::getComponent)
        .ifPresent(SwingUtilities::updateComponentTreeUI);
  }

  /** Closes the page and nulls out references. */
  public void close() {
    if (pageHost != null) {
      pageHost.closePage();
      pageHost = null;
    }
    page = null;
    final Runnable closed = whenClosed;
    whenClosed = () -> {};
    closed.run();
  }

  /**
   * Opens the settings as a page of the window, eg the game's, in place of its screen, so they come
   * up in front and in the same window; {@code whenClosed} runs once they were left and saved.
   */
  public void openAsPageOf(
      final PageHost window,
      final SettingType section,
      final List<MapSetting> mapSettings,
      final Runnable whenClosed) {
    Preconditions.checkState(SwingUtilities.isEventDispatchThread());
    if (pageHost == null) {
      this.whenClosed = whenClosed;
      openAsPage(window, section, mapSettings);
    }
  }

  /** Opens the settings as a page of the main window while it is showing. */
  public void open() {
    Preconditions.checkState(SwingUtilities.isEventDispatchThread());
    if (pageHost == null) {
      MainWindowPages.getVisibleMainWindow()
          .ifPresent(mainWindow -> openAsPage(mainWindow, SettingType.GAMEPLAY, List.of()));
    }
  }

  /** The window shows the bar above the page; its link back saves and closes. */
  private void openAsPage(
      final PageHost window, final SettingType section, final List<MapSetting> mapSettings) {
    pageHost = window;
    page = new SettingsPage(mapSettings);
    page.showSection(section);
    window.showPage(TITLE, page.getComponent(), newSavedNote(), this::saveAndClose, this::pageLeft);
  }

  /** Where the settings are saved, at the right end of their bar. */
  private static JComponent newSavedNote() {
    return BackBar.newNote("Changes are saved when you leave Settings");
  }

  /** Another page or a game replaced the settings: keeps what is valid, as on leaving them. */
  private void pageLeft() {
    Optional.ofNullable(page)
        .ifPresent(
            settings ->
                SaveFunction.saveSettings(settings.getSelectionComponents(), ClientSetting::flush));
    pageHost = null;
    close();
  }

  /** Saves, and closes unless a value is invalid and the player wants to correct it. */
  private void saveAndClose() {
    if (page == null) {
      return;
    }
    final SaveResult saveResult =
        SaveFunction.saveSettings(page.getSelectionComponents(), ClientSetting::flush);
    if (!saveResult.hasFailures()
        || JOptionPane.showConfirmDialog(
                page.getComponent(),
                saveResult.message
                    + "\nLeave Settings anyway? Those settings keep their old value.",
                "Not all settings were saved",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE)
            == JOptionPane.YES_OPTION) {
      close();
    }
  }
}
