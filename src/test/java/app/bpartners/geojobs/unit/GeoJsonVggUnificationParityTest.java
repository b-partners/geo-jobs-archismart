package app.bpartners.geojobs.unit;

import static app.bpartners.geojobs.endpoint.rest.model.Geometry.TypeEnum.MULTI_POLYGON;
import static app.bpartners.geojobs.model.geometry.GeometryFactory.geometryFactory;
import static app.bpartners.geojobs.postprocessing.BoundaryMerger.invert;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import app.bpartners.geojobs.endpoint.rest.model.TileCoordinates;
import app.bpartners.geojobs.endpoint.rest.model.TileInfoSize;
import app.bpartners.geojobs.model.DetectedTile;
import app.bpartners.geojobs.model.geometry.VGG;
import app.bpartners.geojobs.postprocessing.DetectionBoundaryMerger;
import app.bpartners.geojobs.postprocessing.model.LatLonPolygon;
import app.bpartners.geojobs.postprocessing.model.TiledPolygon;
import app.bpartners.geojobs.repository.model.Feature;
import app.bpartners.geojobs.repository.model.detection.DetectableObjectType;
import app.bpartners.geojobs.repository.model.detection.DetectableType;
import app.bpartners.geojobs.repository.model.detection.DetectedObject;
import app.bpartners.geojobs.repository.model.tiling.Tile;
import app.bpartners.geojobs.service.geojson.GeoJson;
import app.bpartners.geojobs.service.geojson.GeoJsonConverter;
import app.bpartners.geojobs.service.geojson.GeoJsonMapper;
import app.bpartners.geojobs.service.geojson.GeoJsonMultiPolygonCorrector;
import app.bpartners.geojobs.service.geojson.GeometryConverter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Polygon;

class GeoJsonVggUnificationParityTest {
  private static final int ZOOM = 20;
  private static final int TILE_SIZE = 1024;
  private static final int ORIGIN_X = 539081;
  private static final int ORIGIN_Y = 367698;
  private static final double MIN_IOU = 0.9;

  private final DetectionBoundaryMerger merger = new DetectionBoundaryMerger();
  private final GeoJsonConverter geoJsonConverter =
      new GeoJsonConverter(
          new GeoJsonMapper(new GeoJsonMultiPolygonCorrector()), merger, new GeometryConverter());

  @Test
  void object_split_over_two_horizontal_tiles_is_unified_as_vgg_does() {
    var detections =
        List.of(
            detection(DetectableType.BATI_AUTRES, 0, 0, rectangle(700, 300, 1024, 700)),
            detection(DetectableType.BATI_AUTRES, 1, 0, rectangle(0, 300, 350, 700)));

    var fromGeoJson = geoJson(detections);
    var fromVgg = vgg(detections);

    assertParity(fromVgg, fromGeoJson);
    assertEquals(1, fromGeoJson.get(DetectableType.BATI_AUTRES).size());
  }

  @Test
  void object_split_over_two_vertical_tiles_is_unified_as_vgg_does() {
    var detections =
        List.of(
            detection(DetectableType.ESPACE_VERT, 0, 0, rectangle(300, 650, 800, 1024)),
            detection(DetectableType.ESPACE_VERT, 0, 1, rectangle(300, 0, 800, 400)));

    var fromGeoJson = geoJson(detections);
    var fromVgg = vgg(detections);

    assertParity(fromVgg, fromGeoJson);
    assertEquals(1, fromGeoJson.get(DetectableType.ESPACE_VERT).size());
  }

  @Test
  void object_split_over_four_tiles_is_unified_as_vgg_does() {
    var detections =
        List.of(
            detection(DetectableType.ESPACE_VERT, 0, 0, rectangle(650, 650, 1024, 1024)),
            detection(DetectableType.ESPACE_VERT, 1, 0, rectangle(0, 650, 400, 1024)),
            detection(DetectableType.ESPACE_VERT, 0, 1, rectangle(650, 0, 1024, 400)),
            detection(DetectableType.ESPACE_VERT, 1, 1, rectangle(0, 0, 400, 400)));

    var fromGeoJson = geoJson(detections);
    var fromVgg = vgg(detections);

    assertParity(fromVgg, fromGeoJson);
    assertEquals(1, fromGeoJson.get(DetectableType.ESPACE_VERT).size());
  }

  @Test
  void object_chained_over_three_tiles_is_unified_as_vgg_does() {
    var detections =
        List.of(
            detection(DetectableType.TROTTOIR, 0, 0, rectangle(400, 800, 600, 1024)),
            detection(DetectableType.TROTTOIR, 0, 1, rectangle(400, 0, 600, 1024)),
            detection(DetectableType.TROTTOIR, 0, 2, rectangle(400, 0, 600, 300)));

    var fromGeoJson = geoJson(detections);
    var fromVgg = vgg(detections);

    assertParity(fromVgg, fromGeoJson);
    assertEquals(1, fromGeoJson.get(DetectableType.TROTTOIR).size());
  }

  @Test
  void distant_objects_of_same_type_stay_separated_as_vgg_does() {
    var detections =
        List.of(
            detection(DetectableType.BATI_TUILES, 0, 0, rectangle(100, 100, 400, 400)),
            detection(DetectableType.BATI_TUILES, 1, 0, rectangle(600, 600, 900, 900)));

    var fromGeoJson = geoJson(detections);
    var fromVgg = vgg(detections);

    assertParity(fromVgg, fromGeoJson);
    assertEquals(2, fromGeoJson.get(DetectableType.BATI_TUILES).size());
  }

  @Test
  void touching_objects_of_different_types_are_not_unified_as_vgg_does() {
    var detections =
        List.of(
            detection(DetectableType.BATI_AUTRES, 0, 0, rectangle(700, 300, 1024, 700)),
            detection(DetectableType.BATI_BETON, 1, 0, rectangle(0, 300, 350, 700)));

    var fromGeoJson = geoJson(detections);
    var fromVgg = vgg(detections);

    assertParity(fromVgg, fromGeoJson);
    assertEquals(1, fromGeoJson.get(DetectableType.BATI_AUTRES).size());
    assertEquals(1, fromGeoJson.get(DetectableType.BATI_BETON).size());
  }

  @Test
  void small_object_split_over_two_tiles_is_unified_as_per_tile_vgg_does() {
    var detections =
        List.of(
            detection(DetectableType.TOMBE, 0, 0, rectangle(980, 400, 1024, 450)),
            detection(DetectableType.TOMBE, 1, 0, rectangle(0, 400, 30, 450)));

    var fromGeoJson = geoJson(detections);
    var fromVgg = vgg(detections, true);

    assertParity(fromVgg, fromGeoJson);
    assertEquals(1, fromGeoJson.get(DetectableType.TOMBE).size());
  }

  @Test
  void many_types_in_the_same_scene_are_unified_as_vgg_does() {
    var detections =
        List.of(
            detection(DetectableType.BATI_AUTRES, 0, 0, rectangle(700, 300, 1024, 700)),
            detection(DetectableType.BATI_AUTRES, 1, 0, rectangle(0, 300, 350, 700)),
            detection(DetectableType.ESPACE_VERT, 0, 1, rectangle(300, 650, 800, 1024)),
            detection(DetectableType.ESPACE_VERT, 0, 2, rectangle(300, 0, 800, 400)),
            detection(DetectableType.TROTTOIR, 1, 1, rectangle(100, 100, 300, 300)),
            detection(DetectableType.PARKING, 1, 2, rectangle(500, 500, 1024, 900)),
            detection(DetectableType.PARKING, 2, 2, rectangle(0, 500, 300, 900)));

    var fromGeoJson = geoJson(detections);
    var fromVgg = vgg(detections);

    assertParity(fromVgg, fromGeoJson);
    assertEquals(1, fromGeoJson.get(DetectableType.BATI_AUTRES).size());
    assertEquals(1, fromGeoJson.get(DetectableType.ESPACE_VERT).size());
    assertEquals(1, fromGeoJson.get(DetectableType.TROTTOIR).size());
    assertEquals(1, fromGeoJson.get(DetectableType.PARKING).size());
  }

  @Test
  void feature_with_label_unsupported_by_unification_is_kept_untouched() {
    var detections =
        List.of(
            detection(DetectableType.CANOPE, 0, 0, rectangle(700, 300, 1024, 700)),
            detection(DetectableType.CANOPE, 1, 0, rectangle(0, 300, 350, 700)));

    var fromGeoJson = geoJson(detections);

    assertEquals(2, fromGeoJson.get(DetectableType.CANOPE).size());
  }

  private Map<DetectableType, List<Polygon>> geoJson(List<Detection> detections) {
    var detectedTiles =
        detections.stream()
            .collect(groupingBy(d -> d.tileX() + "_" + d.tileY(), LinkedHashMap::new, toList()))
            .values()
            .stream()
            .map(GeoJsonVggUnificationParityTest::detectedTile)
            .toList();
    var geoJson = geoJsonConverter.apply(detectedTiles, null);
    var polygons = new HashMap<DetectableType, List<Polygon>>();
    for (GeoJson.GeoFeature feature : geoJson.getGeoFeatures()) {
      var polygon = LatLonPolygon.toDomainPolygon(feature.getGeometry());
      var label = DetectableType.valueOf(feature.getProperties().get("label").toString());
      polygons.computeIfAbsent(label, k -> new ArrayList<>()).add(polygon);
    }
    return polygons;
  }

  private Map<DetectableType, List<Polygon>> vgg(List<Detection> detections) {
    return vgg(detections, false);
  }

  private Map<DetectableType, List<Polygon>> vgg(List<Detection> detections, boolean perTile) {
    if (perTile) {
      return mergedVgg(perTileVgg(detections));
    }
    var vgg = new VGG();
    var regions = new HashMap<String, VGG.Annotation.Region>();
    var index = 0;
    for (var detection : detections) {
      var compositeXOffset = (detection.tileX() - minTileX(detections)) * TILE_SIZE;
      var compositeYOffset = (detection.tileY() - minTileY(detections)) * TILE_SIZE;
      var xs = new ArrayList<Double>();
      var ys = new ArrayList<Double>();
      for (var c : detection.pixelPolygon().getCoordinates()) {
        xs.add(c.x + compositeXOffset);
        ys.add(c.y + compositeYOffset);
      }
      var attributes = new HashMap<String, Object>();
      attributes.put("label", detection.type().name().toLowerCase());
      regions.put(
          String.valueOf(index++),
          VGG.Annotation.Region.builder()
              .shapeAttribute(
                  VGG.Annotation.Region.ShapeAttribute.builder()
                      .name("Polygon")
                      .allPointsX(xs)
                      .allPointsY(ys)
                      .build())
              .regionAttribute(new HashMap<>(attributes))
              .build());
    }
    var filename =
        "scene_" + ZOOM + "_" + minTileX(detections) + "_" + minTileY(detections) + ".png";
    vgg.put("annotation", VGG.Annotation.builder().filename(filename).regions(regions).build());
    return mergedVgg(vgg);
  }

  private static VGG perTileVgg(List<Detection> detections) {
    var vgg = new VGG();
    for (int i = 0; i < detections.size(); i++) {
      var detection = detections.get(i);
      var xs = new ArrayList<Double>();
      var ys = new ArrayList<Double>();
      for (var c : detection.pixelPolygon().getCoordinates()) {
        xs.add(c.x);
        ys.add(c.y);
      }
      var attributes = new HashMap<String, Object>();
      attributes.put("label", detection.type().name().toLowerCase());
      var region =
          VGG.Annotation.Region.builder()
              .shapeAttribute(
                  VGG.Annotation.Region.ShapeAttribute.builder()
                      .name("Polygon")
                      .allPointsX(xs)
                      .allPointsY(ys)
                      .build())
              .regionAttribute(attributes)
              .build();
      var filename = "scene_" + ZOOM + "_" + detection.tileX() + "_" + detection.tileY() + ".png";
      vgg.put(
          "annotation" + i,
          VGG.Annotation.builder()
              .filename(filename)
              .regions(new HashMap<>(Map.of(String.valueOf(i), region)))
              .build());
    }
    return vgg;
  }

  private Map<DetectableType, List<Polygon>> mergedVgg(VGG vgg) {
    var merged = merger.applyVgg(vgg);

    var polygons = new HashMap<DetectableType, List<Polygon>>();
    for (TiledPolygon tiledPolygon : merged) {
      var latLon = invert(java.util.Set.of(tiledPolygon.latLonPolygon())).iterator().next();
      var userData = (Map<String, Object>) latLon.polygon().getUserData();
      var label = DetectableType.valueOf(userData.get("label").toString().toUpperCase());
      polygons.computeIfAbsent(label, k -> new ArrayList<>()).add(latLon.polygon());
    }
    return polygons;
  }

  private static void assertParity(
      Map<DetectableType, List<Polygon>> fromVgg, Map<DetectableType, List<Polygon>> fromGeoJson) {
    assertEquals(fromVgg.keySet(), fromGeoJson.keySet());
    for (var type : fromVgg.keySet()) {
      var vggPolygons = sortedByArea(fromVgg.get(type));
      var geoJsonPolygons = sortedByArea(fromGeoJson.get(type));
      assertEquals(vggPolygons.size(), geoJsonPolygons.size(), "objects count of " + type);
      var remaining = new ArrayList<>(geoJsonPolygons);
      for (var vggPolygon : vggPolygons) {
        var best =
            remaining.stream()
                .max(Comparator.comparingDouble(p -> iou(vggPolygon, p)))
                .orElseThrow();
        var actualIou = iou(vggPolygon, best);
        assertTrue(
            actualIou >= MIN_IOU,
            "IoU of " + type + " expected >= " + MIN_IOU + " but was " + actualIou);
        remaining.remove(best);
      }
    }
  }

  private static List<Polygon> sortedByArea(List<Polygon> polygons) {
    return polygons.stream().sorted(Comparator.comparingDouble(Polygon::getArea)).toList();
  }

  private static double iou(Polygon a, Polygon b) {
    var intersection = a.intersection(b).getArea();
    var union = a.union(b).getArea();
    return union == 0 ? 0 : intersection / union;
  }

  private static int minTileX(List<Detection> detections) {
    return detections.stream().mapToInt(Detection::tileX).min().orElseThrow();
  }

  private static int minTileY(List<Detection> detections) {
    return detections.stream().mapToInt(Detection::tileY).min().orElseThrow();
  }

  private static Detection detection(DetectableType type, int dx, int dy, Polygon pixelPolygon) {
    return new Detection(type, ORIGIN_X + dx, ORIGIN_Y + dy, pixelPolygon);
  }

  private static Polygon rectangle(double minX, double minY, double maxX, double maxY) {
    return geometryFactory.createPolygon(
        new Coordinate[] {
          new Coordinate(minX, minY),
          new Coordinate(maxX, minY),
          new Coordinate(maxX, maxY),
          new Coordinate(minX, maxY),
          new Coordinate(minX, minY)
        });
  }

  private static DetectedTile detectedTile(List<Detection> tileDetections) {
    var first = tileDetections.getFirst();
    return DetectedTile.builder()
        .tile(
            Tile.builder()
                .size(new TileInfoSize().width(TILE_SIZE).height(TILE_SIZE))
                .coordinates(new TileCoordinates().z(ZOOM).x(first.tileX()).y(first.tileY()))
                .build())
        .detectedObjects(
            IntStream.range(0, tileDetections.size())
                .mapToObj(i -> detectedObject(tileDetections.get(i), i))
                .toList())
        .build();
  }

  private static DetectedObject detectedObject(Detection detection, int index) {
    return DetectedObject.builder()
        .detectedTileId("detectedTileId")
        .detectedObjectType(DetectableObjectType.builder().detectableType(detection.type()).build())
        .computedConfidence(0.9)
        .feature(
            Feature.builder()
                .id("feature_" + index)
                .zoom(ZOOM)
                .geometry(
                    Feature.FeatureGeometry.builder()
                        .geometryType(MULTI_POLYGON)
                        .actualInstanceStringValue(multiPolygonJson(detection.pixelPolygon()))
                        .build())
                .build())
        .build();
  }

  private static String multiPolygonJson(Polygon polygon) {
    var points = new ArrayList<String>();
    for (var c : polygon.getExteriorRing().getCoordinates()) {
      points.add("[" + c.x + ", " + c.y + "]");
    }
    return "{\"type\": \"MultiPolygon\", \"coordinates\": [ [ ["
        + String.join(", ", points)
        + "] ] ]}";
  }

  private record Detection(DetectableType type, int tileX, int tileY, Polygon pixelPolygon) {}
}
