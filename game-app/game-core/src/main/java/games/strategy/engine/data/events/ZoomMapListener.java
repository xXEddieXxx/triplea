package games.strategy.engine.data.events;

/** A ZoomMapListener is notified when the map panel's zoom changes. */
public interface ZoomMapListener {
  void zoomMapChanged(Integer newZoom);
}
