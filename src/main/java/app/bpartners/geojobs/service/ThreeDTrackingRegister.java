package app.bpartners.geojobs.service;

import static app.bpartners.geojobs.service.analysis.MonitoredRequest.Type.MODEL_3D;
import static java.time.Instant.now;

import app.bpartners.geojobs.model.exception.NotFoundException;
import app.bpartners.geojobs.repository.CityJSONRequestRepository;
import app.bpartners.geojobs.service.analysis.AnalysisMonitoringApi;
import app.bpartners.geojobs.service.analysis.MonitoredRequest;
import app.bpartners.geojobs.service.analysis.ProjectKeyResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Reports a 3D model to the analysis api, for the consumer that launched it through it. The model
 * is found by its own id: it may have moved to the community of the consumer since the event was
 * sent.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ThreeDTrackingRegister {
  private final AnalysisMonitoringApi analysisMonitoringApi;
  private final CityJSONRequestRepository cityJSONRequestRepository;
  private final ProjectKeyResolver projectKeyResolver;

  public void accept(String requestId) {
    var request =
        cityJSONRequestRepository
            .findById(requestId)
            .orElseThrow(() -> new NotFoundException("3D request not found for id=" + requestId));
    if (request.getAnalysisConsumerId() == null) {
      log.info("3D request {} was not launched through analysis, it is not reported", requestId);
      return;
    }
    analysisMonitoringApi.record(
        request.getId(),
        new MonitoredRequest(
            request.getAnalysisConsumerId(),
            MODEL_3D,
            projectKeyResolver.of(request),
            request.getExternalReference(),
            null,
            null,
            request.getCreationDatetime() == null ? now() : request.getCreationDatetime()));
  }
}
