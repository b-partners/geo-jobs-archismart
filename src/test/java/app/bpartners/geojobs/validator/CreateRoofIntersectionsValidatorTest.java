package app.bpartners.geojobs.validator;

import static app.bpartners.geojobs.endpoint.rest.model.Feature.TypeEnum.FEATURE;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import app.bpartners.geojobs.endpoint.rest.model.CreateRoofIntersections;
import app.bpartners.geojobs.endpoint.rest.model.Feature;
import app.bpartners.geojobs.endpoint.rest.model.FeatureGeometry;
import app.bpartners.geojobs.endpoint.rest.model.MultiPolygon;
import app.bpartners.geojobs.endpoint.rest.model.Point;
import app.bpartners.geojobs.endpoint.rest.model.Polygon;
import app.bpartners.geojobs.model.exception.BadRequestException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class CreateRoofIntersectionsValidatorTest {
  private final CreateRoofIntersectionsValidator subject = new CreateRoofIntersectionsValidator();

  private static List<BigDecimal> point(double longitude, double latitude) {
    return List.of(BigDecimal.valueOf(longitude), BigDecimal.valueOf(latitude));
  }

  private static List<List<BigDecimal>> ring(double longitude) {
    return List.of(
        point(longitude, 48.0),
        point(longitude + 0.1, 48.0),
        point(longitude + 0.1, 48.1),
        point(longitude, 48.0));
  }

  private static CreateRoofIntersections zone(FeatureGeometry geometry) {
    return new CreateRoofIntersections().feature(new Feature().type(FEATURE).geometry(geometry));
  }

  private static CreateRoofIntersections zone(Polygon polygon) {
    return zone(new FeatureGeometry(polygon));
  }

  private static CreateRoofIntersections zone(MultiPolygon multiPolygon) {
    return zone(new FeatureGeometry(multiPolygon));
  }

  private static CreateRoofIntersections zone(Point point) {
    return zone(new FeatureGeometry(point));
  }

  @Test
  void accepts_a_polygon() {
    var polygon = new Polygon().coordinates(List.of(ring(2.0)));

    assertDoesNotThrow(() -> subject.accept(zone(polygon)));
  }

  @Test
  void accepts_a_multipolygon_with_one_polygon_per_building() {
    var multiPolygon =
        new MultiPolygon()
            .coordinates(List.of(List.of(ring(2.0)), List.of(ring(2.5)), List.of(ring(3.0))));

    assertDoesNotThrow(() -> subject.accept(zone(multiPolygon)));
  }

  @Test
  void accepts_a_multipolygon_with_a_single_polygon() {
    var multiPolygon = new MultiPolygon().coordinates(List.of(List.of(ring(2.0))));

    assertDoesNotThrow(() -> subject.accept(zone(multiPolygon)));
  }

  @Test
  void accepts_overlapping_polygons() {
    var multiPolygon =
        new MultiPolygon().coordinates(List.of(List.of(ring(2.0)), List.of(ring(2.05))));

    assertDoesNotThrow(() -> subject.accept(zone(multiPolygon)));
  }

  @Test
  void refuses_an_empty_multipolygon() {
    assertThrows(
        BadRequestException.class,
        () -> subject.accept(zone(new MultiPolygon().coordinates(List.of()))));
    assertThrows(BadRequestException.class, () -> subject.accept(zone(new MultiPolygon())));
  }

  @Test
  void refuses_a_point() {
    var point = new Point().coordinates(point(2.0, 48.0));

    var actual = assertThrows(BadRequestException.class, () -> subject.accept(zone(point)));

    assertEquals(
        "Only a Polygon or a MultiPolygon is supported as roof intersections zone",
        actual.getMessage());
  }

  @Test
  void refuses_a_missing_feature_or_geometry() {
    assertThrows(BadRequestException.class, () -> subject.accept(null));
    assertThrows(BadRequestException.class, () -> subject.accept(new CreateRoofIntersections()));
    assertThrows(
        BadRequestException.class,
        () -> subject.accept(new CreateRoofIntersections().feature(new Feature().type(FEATURE))));
  }
}
