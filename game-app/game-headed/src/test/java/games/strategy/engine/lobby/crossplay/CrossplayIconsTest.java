package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.lobby.ui.OnlineUi;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.Icon;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayIconsTest {
  @DisplayName("An icon id names files of the engine's pictures, as in the mobile app")
  @Test
  void iconFiles() {
    assertThat(
            List.of(
                CrossplayIcons.paths("flag:Germans"),
                CrossplayIcons.paths("unit:Russians/infantry"),
                CrossplayIcons.paths("unit:fighter"),
                CrossplayIcons.paths(CrossplayIcons.DEFAULT)))
        .as("a unit without a nation is drawn as the neutral one; the default icon has no file")
        .containsExactly(
            List.of("flags/Germans_large.png", "flags/Germans.png"),
            List.of("units/Russians/infantry.png"),
            List.of("units/Neutral/fighter.png", "units/Germans/fighter.png"),
            List.of());
  }

  @DisplayName("A flag and a unit of the icon list have a picture, the default icon has none")
  @Test
  void pictures() {
    assertThat(
            List.of(
                CrossplayIcons.picture("flag:Germans").isPresent(),
                CrossplayIcons.picture("unit:fighter").isPresent(),
                CrossplayIcons.picture(CrossplayIcons.DEFAULT).isPresent(),
                CrossplayIcons.picture("flag:NoSuchNation").isPresent()))
        .as("the pictures come with the client's own assets; an unknown icon shows the letter")
        .containsExactly(true, true, false, false);
  }

  @DisplayName("The same player, icon and size give an equal picture")
  @Test
  void equalPictures() {
    assertThat(CrossplayIcons.avatar("bob", "flag:Germans", 36))
        .as("a card that shows it then compares as unchanged and is not painted again")
        .isEqualTo(CrossplayIcons.avatar("bob", "flag:Germans", 36))
        .isNotEqualTo(CrossplayIcons.avatar("bob", "flag:Germans", 28))
        .isNotEqualTo(CrossplayIcons.avatar("bob", "flag:Germans", 36, CrossplayIcons.ONLINE));
  }

  @DisplayName("A player without a picked icon shows as a letter on the color of the name")
  @Test
  void letterForDefaultIcon() {
    final Icon avatar = CrossplayIcons.avatar("bob", null, 40);
    final BufferedImage painted = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D graphics = painted.createGraphics();

    avatar.paintIcon(null, graphics, 0, 0);
    graphics.dispose();

    assertThat(
            List.of(new Color(painted.getRGB(20, 4), true), new Color(painted.getRGB(0, 0), true)))
        .as("round: the color of the name near the top, nothing in the corner")
        .containsExactly(OnlineUi.letterColor("bob"), new Color(0, 0, 0, 0));
  }

  @DisplayName("An icon is called by what it shows")
  @Test
  void labels() {
    assertThat(
            List.of(
                CrossplayIcons.label("flag:Germans"), CrossplayIcons.label("unit:Germans/armour")))
        .as("for the icon picker and tooltips")
        .containsExactly("flag Germans", "Germans armour");
  }
}
