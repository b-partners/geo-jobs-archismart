package app.bpartners.geojobs.validator;

import app.bpartners.geojobs.endpoint.rest.model.CreateRoofIntersections;
import app.bpartners.geojobs.endpoint.rest.model.MultiPolygon;
import app.bpartners.geojobs.endpoint.rest.model.Polygon;
import app.bpartners.geojobs.model.exception.BadRequestException;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

@Component
public class CreateRoofIntersectionsValidator implements Consumer<CreateRoofIntersections> {
  @Override
  public void accept(CreateRoofIntersections createRoofIntersections) {
    if (createRoofIntersections == null
        || createRoofIntersections.getFeature() == null
        || createRoofIntersections.getFeature().getGeometry() == null) {
      throw new BadRequestException("Feature and its geometry are mandatory");
    }
    var zone = createRoofIntersections.getFeature().getGeometry().getActualInstance();
    if (zone instanceof Polygon) {
      return;
    }
    if (zone instanceof MultiPolygon multiPolygon) {
      if (multiPolygon.getCoordinates() == null || multiPolygon.getCoordinates().isEmpty()) {
        throw new BadRequestException("A MultiPolygon zone needs at least one polygon");
      }
      return;
    }
    throw new BadRequestException(
        "Only a Polygon or a MultiPolygon is supported as roof intersections zone");
  }
}
