package app.bpartners.geojobs.service.analysis;

import static app.bpartners.geojobs.repository.model.cityjson.CityJSONDelimitationObjectType.BUILDING_ROOF_SEGMENT_FACE;

import app.bpartners.geojobs.repository.model.cityjson.CityJSONRequest;
import app.bpartners.geojobs.repository.model.detection.Detection;
import app.bpartners.geojobs.service.dashboard.AnalysisProjectKeys;
import org.springframework.stereotype.Component;

/**
 * The key shared by the detections and the models about the same place: the one the caller gave,
 * else the hash of the rounded geometry when there is a single one, else one of its own.
 */
@Component
public class ProjectKeyResolver {
  public String of(Detection detection) {
    var providedKey = AnalysisProjectKeys.providedOrNull(detection.getProjectKey());
    if (providedKey != null) {
      return providedKey;
    }
    var detectionKey = "detection:" + detection.getId();
    if (!isIndividual(detection)) {
      return detectionKey;
    }
    return AnalysisProjectKeys.of(detection.getDomainProvidedGeoJsonZone()).orElse(detectionKey);
  }

  public String of(CityJSONRequest request) {
    var providedKey = AnalysisProjectKeys.providedOrNull(request.getProjectKey());
    if (providedKey != null) {
      return providedKey;
    }
    var requestKey = "city-json:" + request.getId();
    if (!isIndividual(request)) {
      return requestKey;
    }
    return AnalysisProjectKeys.of(request.getRequestDelimitations()).orElse(requestKey);
  }

  private boolean isIndividual(Detection detection) {
    var convertedAddresses = detection.getConvertedAddresses();
    if (convertedAddresses != null && convertedAddresses.size() > 1) {
      return false;
    }
    return AnalysisProjectKeys.isIndividual(detection.getDomainProvidedGeoJsonZone());
  }

  private boolean isIndividual(CityJSONRequest request) {
    var delimitations = request.getRequestDelimitations();
    if (BUILDING_ROOF_SEGMENT_FACE.equals(request.getDelimitationObjectType())) {
      return AnalysisProjectKeys.hasGeometry(delimitations);
    }
    return AnalysisProjectKeys.isIndividual(delimitations);
  }
}
