package app.bpartners.geojobs.service;

import static app.bpartners.geojobs.service.analysis.MonitoredRequest.Type.DETECTION_2D;
import static java.time.Instant.now;

import app.bpartners.geojobs.repository.model.detection.Detection;
import app.bpartners.geojobs.service.analysis.AnalysisMonitoringApi;
import app.bpartners.geojobs.service.analysis.MonitoredRequest;
import app.bpartners.geojobs.service.analysis.ProjectKeyResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Reports a 2D detection to the analysis api, for the consumer that launched it through it. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DetectionTrackingRegister {
  private final AnalysisMonitoringApi analysisMonitoringApi;
  private final DetectionAddressResolver detectionAddressResolver;
  private final ProjectKeyResolver projectKeyResolver;

  public void accept(Detection detection) {
    if (detection.getAnalysisConsumerId() == null) {
      log.info(
          "Detection {} was not launched through analysis, it is not reported", detection.getId());
      return;
    }
    analysisMonitoringApi.record(
        detection.getEndToEndId(),
        new MonitoredRequest(
            detection.getAnalysisConsumerId(),
            DETECTION_2D,
            projectKeyResolver.of(detection),
            detection.getExternalReference(),
            detectionAddressResolver.apply(detection),
            detection.getZoneName(),
            detection.getCreationDatetime() == null ? now() : detection.getCreationDatetime()));
  }
}
