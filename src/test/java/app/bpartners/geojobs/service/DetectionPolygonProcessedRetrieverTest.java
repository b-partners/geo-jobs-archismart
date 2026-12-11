package app.bpartners.geojobs.service;

import static app.bpartners.geojobs.endpoint.rest.model.DelimitationType.PARCEL;
import static app.bpartners.geojobs.endpoint.rest.model.DelimitationType.PARCEL_CONSTRAINED_DELIMITATION;
import static app.bpartners.geojobs.endpoint.rest.model.DelimitationType.ZONE;
import static app.bpartners.geojobs.endpoint.rest.model.Geometry.TypeEnum.MULTI_POLYGON;
import static app.bpartners.geojobs.endpoint.rest.model.Geometry.TypeEnum.POLYGON;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.bpartners.geojobs.endpoint.rest.model.Feature;
import app.bpartners.geojobs.endpoint.rest.model.FeatureGeometry;
import app.bpartners.geojobs.endpoint.rest.model.MultiPolygon;
import app.bpartners.geojobs.endpoint.rest.model.Point;
import app.bpartners.geojobs.endpoint.rest.model.Polygon;
import app.bpartners.geojobs.service.geojson.GeometryConverter;
import app.bpartners.geojobs.service.ign.IgnCadastreFeatureFetcher;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;

class DetectionPolygonProcessedRetrieverTest {
  private static final double TOLERANCE = 0.0001;
  private static final GeometryFactory JTS = new GeometryFactory();
  private static final String POLYGON_PARCEL =
      "{\"type\":\"Polygon\",\"coordinates\":[[[0,0],[20,0],[20,20],[0,20],[0,0]]]}";
  private static final String TWO_POLYGONS_PARCEL =
      "{\"type\":\"MultiPolygon\",\"coordinates\":[[[[0,0],[5,0],[5,5],[0,5],[0,0]]],"
          + "[[[10,10],[15,10],[15,15],[10,15],[10,10]]]]}";

  GeometryConverter geometryConverter = new GeometryConverter();
  IgnCadastreFeatureFetcher ignCadastreFeatureFetcherMock = mock();
  BuildingFinder buildingFinderMock = mock();
  DetectionPolygonProcessedRetriever subject =
      new DetectionPolygonProcessedRetriever(
          ignCadastreFeatureFetcherMock, geometryConverter, buildingFinderMock);

  private static List<BigDecimal> xy(double x, double y) {
    return List.of(BigDecimal.valueOf(x), BigDecimal.valueOf(y));
  }

  private static List<List<BigDecimal>> squareRing(double minX, double minY, double size) {
    return List.of(
        xy(minX, minY),
        xy(minX + size, minY),
        xy(minX + size, minY + size),
        xy(minX, minY + size),
        xy(minX, minY));
  }

  private static Feature polygonFeature() {
    return new Feature()
        .geometry(
            new FeatureGeometry(
                new Polygon()
                    .type(Polygon.TypeEnum.POLYGON)
                    .coordinates(List.of(squareRing(0, 0, 10)))));
  }

  private static Feature multiPolygonFeature(int polygons) {
    var coordinates =
        polygons == 1
            ? List.of(List.of(squareRing(0, 0, 10)))
            : List.of(List.of(squareRing(0, 0, 10)), List.of(squareRing(50, 50, 10)));
    return new Feature()
        .geometry(
            new FeatureGeometry(
                new MultiPolygon()
                    .type(MultiPolygon.TypeEnum.MULTI_POLYGON)
                    .coordinates(coordinates)));
  }

  private static Point point() {
    return new Point().type(Point.TypeEnum.POINT).coordinates(xy(2.35, 48.85));
  }

  private static Feature pointFeature() {
    return new Feature().geometry(new FeatureGeometry(point()));
  }

  private static app.bpartners.geojobs.repository.model.Feature parcel(
      app.bpartners.geojobs.endpoint.rest.model.Geometry.TypeEnum type, String geometryJson) {
    return app.bpartners.geojobs.repository.model.Feature.builder()
        .geometry(
            app.bpartners.geojobs.repository.model.Feature.FeatureGeometry.builder()
                .geometryType(type)
                .actualInstanceStringValue(geometryJson)
                .build())
        .build();
  }

  private static org.locationtech.jts.geom.MultiPolygon building(int polygons) {
    var first =
        JTS.createPolygon(
            new Coordinate[] {
              new Coordinate(0, 0),
              new Coordinate(40, 0),
              new Coordinate(40, 40),
              new Coordinate(0, 40),
              new Coordinate(0, 0)
            });
    var second =
        JTS.createPolygon(
            new Coordinate[] {
              new Coordinate(100, 100),
              new Coordinate(110, 100),
              new Coordinate(110, 110),
              new Coordinate(100, 110),
              new Coordinate(100, 100)
            });
    return JTS.createMultiPolygon(
        polygons == 1
            ? new org.locationtech.jts.geom.Polygon[] {first}
            : new org.locationtech.jts.geom.Polygon[] {first, second});
  }

  @Test
  void polygon_feature_gives_its_polygon() {
    var actual = subject.apply(polygonFeature(), ZONE);

    assertEquals(100.0, actual.getArea(), TOLERANCE);
  }

  @Test
  void single_polygon_multi_polygon_feature_gives_its_polygon() {
    var actual = subject.apply(multiPolygonFeature(1), ZONE);

    assertEquals(100.0, actual.getArea(), TOLERANCE);
  }

  @Test
  void multi_polygon_feature_with_several_polygons_gives_nothing() {
    assertNull(subject.apply(multiPolygonFeature(2), ZONE));
  }

  @Test
  void point_feature_gives_the_building_around_it_when_not_parcel_delimitation() {
    when(buildingFinderMock.getBuildingMultiPolygon(any(Point.class))).thenReturn(building(1));

    var actual = subject.apply(pointFeature(), ZONE);

    assertEquals(1600.0, actual.getArea(), TOLERANCE);
    verifyNoInteractions(ignCadastreFeatureFetcherMock);
  }

  @Test
  void point_feature_gives_nothing_when_several_buildings_surround_it() {
    when(buildingFinderMock.getBuildingMultiPolygon(any(Point.class))).thenReturn(building(2));

    assertNull(subject.apply(pointFeature(), ZONE));
  }

  @Test
  void point_feature_gives_the_nearest_parcel_for_parcel_delimitations() {
    when(ignCadastreFeatureFetcherMock.apply(any()))
        .thenReturn(List.of(parcel(POLYGON, POLYGON_PARCEL)));

    var parcelActual = subject.apply(pointFeature(), PARCEL);
    var constrainedActual = subject.apply(pointFeature(), PARCEL_CONSTRAINED_DELIMITATION);

    assertEquals(400.0, parcelActual.getArea(), TOLERANCE);
    assertEquals(400.0, constrainedActual.getArea(), TOLERANCE);
    verifyNoInteractions(buildingFinderMock);
  }

  @Test
  void point_feature_gives_nothing_without_parcel_around_it() {
    when(ignCadastreFeatureFetcherMock.apply(any())).thenReturn(List.of());

    assertNull(subject.apply(pointFeature(), PARCEL));
  }

  @Test
  void point_feature_gives_nothing_when_the_parcel_has_several_polygons() {
    when(ignCadastreFeatureFetcherMock.apply(any()))
        .thenReturn(List.of(parcel(MULTI_POLYGON, TWO_POLYGONS_PARCEL)));

    assertNull(subject.apply(pointFeature(), PARCEL));
  }
}
