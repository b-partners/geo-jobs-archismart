package app.bpartners.geojobs.service;

import static app.bpartners.geojobs.endpoint.rest.model.DelimitationType.ZONE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.bpartners.geojobs.endpoint.rest.model.Feature;
import app.bpartners.geojobs.endpoint.rest.model.TileCoordinates;
import app.bpartners.geojobs.service.geojson.GeometryConverter;
import app.bpartners.geojobs.service.tiling.TileFinder;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Polygon;

class TileCoordinatesServiceTest {
  private static final int ZOOM = 20;

  TileFinder tileFinderMock = mock();
  DetectionPolygonProcessedRetriever polygonProcessedRetrieverMock = mock();
  TileCoordinatesService subject =
      new TileCoordinatesService(
          new GeometryConverter(), tileFinderMock, polygonProcessedRetrieverMock);

  Feature feature = new Feature();
  Polygon polygon = mock();

  private static TileCoordinates tile(int x, int y) {
    return new TileCoordinates().x(x).y(y).z(ZOOM);
  }

  private List<TileCoordinates> completedTilesOf(List<TileCoordinates> found) {
    when(polygonProcessedRetrieverMock.apply(feature, ZONE)).thenReturn(polygon);
    when(tileFinderMock.getFromGeoJsonPolygon(polygon, ZOOM)).thenReturn(found);
    return subject.computeFeatureTileCoordinatesWithCompleteQuadrilateral(feature, ZONE, ZOOM);
  }

  @Test
  void tiles_are_sorted_by_row_then_column() {
    var sameRow = completedTilesOf(List.of(tile(2, 1), tile(1, 1)));
    var sameColumn = completedTilesOf(List.of(tile(1, 1), tile(1, 0)));

    assertEquals(List.of(tile(1, 1), tile(2, 1)), sameRow);
    assertEquals(List.of(tile(1, 0), tile(1, 1)), sameColumn);
  }

  @Test
  void two_tiles_or_less_are_kept_without_completion() {
    var actual = completedTilesOf(List.of(tile(5, 5), tile(9, 9)));

    assertEquals(List.of(tile(5, 5), tile(9, 9)), actual);
  }

  @Test
  void no_tile_gives_no_tile() {
    var actual = completedTilesOf(List.of());

    assertEquals(List.of(), actual);
  }

  @Test
  void complete_rectangle_of_tiles_is_kept_as_is() {
    var rectangle = List.of(tile(0, 0), tile(1, 0), tile(0, 1), tile(1, 1));

    var actual = completedTilesOf(rectangle);

    assertEquals(4, actual.size());
    assertEquals(
        List.of(tile(0, 0), tile(1, 0), tile(0, 1), tile(1, 1)),
        actual.stream()
            .sorted(
                Comparator.comparing(TileCoordinates::getY).thenComparing(TileCoordinates::getX))
            .toList());
  }

  @Test
  void missing_tiles_of_the_bounding_rectangle_are_added() {
    var lShape = List.of(tile(0, 0), tile(1, 0), tile(0, 1));

    var actual = completedTilesOf(lShape);

    assertEquals(4, actual.size());
    assertEquals(
        List.of(tile(0, 0), tile(1, 0), tile(0, 1), tile(1, 1)),
        actual.stream()
            .sorted(
                Comparator.comparing(TileCoordinates::getY).thenComparing(TileCoordinates::getX))
            .toList());
  }

  @Test
  void columns_and_rows_are_counted_from_the_bounding_rectangle() {
    var tiles = List.of(tile(10, 20), tile(13, 21), tile(11, 25));

    assertEquals(4, subject.colNumbers(tiles));
    assertEquals(6, subject.rowNumbers(tiles));
  }

  @Test
  void columns_and_rows_of_no_tile_are_zero() {
    assertEquals(0, subject.colNumbers(List.of()));
    assertEquals(0, subject.rowNumbers(List.of()));
  }
}
