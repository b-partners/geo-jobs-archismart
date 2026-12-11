package app.bpartners.geojobs.service;

import static app.bpartners.geojobs.endpoint.rest.model.Geometry.TypeEnum.POLYGON;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.bpartners.geojobs.endpoint.rest.model.Feature;
import app.bpartners.geojobs.endpoint.rest.model.FeatureGeometry;
import app.bpartners.geojobs.endpoint.rest.model.MultiPolygon;
import app.bpartners.geojobs.endpoint.rest.model.Point;
import app.bpartners.geojobs.endpoint.rest.model.Polygon;
import app.bpartners.geojobs.repository.model.detection.Detection;
import app.bpartners.geojobs.service.geojson.GeometryConverter;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;

class DetectionAreaComputerTest {
  private static final double RELATIVE_TOLERANCE = 0.001;

  GeometryConverter geometryConverter = new GeometryConverter();
  GeometrySquareMeterArea geometrySquareMeterArea = new GeometrySquareMeterArea();
  BuildingFinder buildingFinderMock = mock();
  DetectionAreaComputer subject =
      new DetectionAreaComputer(geometryConverter, geometrySquareMeterArea, buildingFinderMock);

  private static List<BigDecimal> lonLat(double lon, double lat) {
    return List.of(BigDecimal.valueOf(lon), BigDecimal.valueOf(lat));
  }

  private static List<List<BigDecimal>> square(double lon, double lat, double size) {
    return List.of(
        lonLat(lon, lat),
        lonLat(lon + size, lat),
        lonLat(lon + size, lat + size),
        lonLat(lon, lat + size),
        lonLat(lon, lat));
  }

  private static Feature polygonFeature(double lon, double lat, double size) {
    return new Feature()
        .geometry(
            new FeatureGeometry(
                new Polygon()
                    .type(Polygon.TypeEnum.POLYGON)
                    .coordinates(List.of(square(lon, lat, size)))));
  }

  private static Feature multiPolygonFeature(double lon, double lat, double size) {
    return new Feature()
        .geometry(
            new FeatureGeometry(
                new MultiPolygon()
                    .type(MultiPolygon.TypeEnum.MULTI_POLYGON)
                    .coordinates(List.of(List.of(square(lon, lat, size))))));
  }

  private static Feature pointFeature() {
    return new Feature()
        .geometry(
            new FeatureGeometry(
                new Point().type(Point.TypeEnum.POINT).coordinates(lonLat(2.35, 48.85))));
  }

  private double areaOf(Feature feature) {
    return subject.apply(List.of(feature));
  }

  @Test
  void area_of_missing_or_empty_zone_is_zero() {
    assertEquals(0.0, subject.apply((List<Feature>) null));
    assertEquals(0.0, subject.apply(List.of()));
  }

  @Test
  void area_of_a_polygon_is_its_surface_in_square_meters() {
    var feature = polygonFeature(2.35, 48.85, 0.001);
    var expected =
        geometrySquareMeterArea.apply(
            geometryConverter.apply(List.of(List.of(square(2.35, 48.85, 0.001)))).getGeometryN(0));

    var actual = areaOf(feature);

    assertTrue(actual > 0);
    assertEquals(expected, actual, expected * RELATIVE_TOLERANCE);
  }

  @Test
  void area_of_a_multi_polygon_equals_the_area_of_the_same_polygon() {
    var fromPolygon = areaOf(polygonFeature(2.35, 48.85, 0.001));
    var fromMultiPolygon = areaOf(multiPolygonFeature(2.35, 48.85, 0.001));

    assertEquals(fromPolygon, fromMultiPolygon, fromPolygon * RELATIVE_TOLERANCE);
  }

  @Test
  void area_of_disjoint_features_is_the_sum_of_their_areas() {
    var first = polygonFeature(2.35, 48.85, 0.001);
    var second = polygonFeature(2.40, 48.90, 0.001);

    var actual = subject.apply(List.of(first, second));

    assertEquals(areaOf(first) + areaOf(second), actual, actual * RELATIVE_TOLERANCE);
  }

  @Test
  void area_of_overlapping_features_counts_the_overlap_once() {
    var first = polygonFeature(2.35, 48.85, 0.002);
    var inside = polygonFeature(2.351, 48.851, 0.0005);

    var actual = subject.apply(List.of(first, inside));

    assertEquals(areaOf(first), actual, actual * RELATIVE_TOLERANCE);
  }

  @Test
  void area_of_a_point_is_the_area_of_the_building_around_it() {
    var building =
        new GeometryFactory()
            .createMultiPolygon(
                new org.locationtech.jts.geom.Polygon[] {
                  new GeometryFactory()
                      .createPolygon(
                          new Coordinate[] {
                            new Coordinate(2.35, 48.85),
                            new Coordinate(2.351, 48.85),
                            new Coordinate(2.351, 48.851),
                            new Coordinate(2.35, 48.851),
                            new Coordinate(2.35, 48.85)
                          })
                });
    when(buildingFinderMock.getBuildingMultiPolygon(any(Point.class))).thenReturn(building);

    var actual = areaOf(pointFeature());

    assertEquals(areaOf(polygonFeature(2.35, 48.85, 0.001)), actual, actual * RELATIVE_TOLERANCE);
  }

  @Test
  void area_is_rejected_when_no_geometry_can_be_unified() {
    when(buildingFinderMock.getBuildingMultiPolygon(any(Point.class))).thenReturn(null);
    var zone = List.of(pointFeature());

    var error = assertThrows(IllegalArgumentException.class, () -> subject.apply(zone));

    assertEquals("No unified geometry found from provided geo-json", error.getMessage());
  }

  @Test
  void area_of_a_detection_uses_its_provided_geo_json_zone() {
    var domainFeature =
        app.bpartners.geojobs.repository.model.Feature.builder()
            .properties(new HashMap<>())
            .geometry(
                app.bpartners.geojobs.repository.model.Feature.FeatureGeometry.builder()
                    .geometryType(POLYGON)
                    .actualInstanceStringValue(
                        "{\"type\":\"Polygon\",\"coordinates\":[[[2.35,48.85],[2.351,48.85],[2.351,48.851],[2.35,48.851],[2.35,48.85]]]}")
                    .build())
            .build();
    var detection = Detection.builder().providedGeoJsonZone(List.of(domainFeature)).build();

    var actual = subject.apply(detection);

    assertEquals(areaOf(polygonFeature(2.35, 48.85, 0.001)), actual, actual * RELATIVE_TOLERANCE);
    verifyNoInteractions(buildingFinderMock);
  }
}
