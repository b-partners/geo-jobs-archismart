package app.bpartners.geojobs.service;

import static java.util.UUID.randomUUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.bpartners.geojobs.repository.model.detection.Detection;
import app.bpartners.geojobs.service.analysis.AnalysisMonitoringApi;
import app.bpartners.geojobs.service.analysis.MonitoredRequest;
import app.bpartners.geojobs.service.analysis.ProjectKeyResolver;
import org.junit.jupiter.api.Test;

class DetectionTrackingRegisterTest {
  private final AnalysisMonitoringApi analysisMonitoringApi = mock(AnalysisMonitoringApi.class);
  private final DetectionAddressResolver addressResolver = mock(DetectionAddressResolver.class);
  private final ProjectKeyResolver projectKeyResolver = mock(ProjectKeyResolver.class);
  private final DetectionTrackingRegister subject =
      new DetectionTrackingRegister(analysisMonitoringApi, addressResolver, projectKeyResolver);

  @Test
  void reports_the_detection_for_the_consumer_that_launched_it() {
    var consumerId = randomUUID().toString();
    var detection =
        Detection.builder()
            .id(randomUUID().toString())
            .endToEndId(randomUUID().toString())
            .analysisConsumerId(consumerId)
            .zoneName("zone")
            .externalReference("ref")
            .build();
    when(projectKeyResolver.of(detection)).thenReturn("v1:key");
    when(addressResolver.apply(detection)).thenReturn("1 rue de Paris");

    subject.accept(detection);

    var expected =
        new MonitoredRequest(
            consumerId,
            MonitoredRequest.Type.DETECTION_2D,
            "v1:key",
            "ref",
            "1 rue de Paris",
            "zone",
            detection.getCreationDatetime());
    var captor = org.mockito.ArgumentCaptor.forClass(MonitoredRequest.class);
    verify(analysisMonitoringApi)
        .record(org.mockito.ArgumentMatchers.eq(detection.getEndToEndId()), captor.capture());
    assertEquals(expected.consumerId(), captor.getValue().consumerId());
    assertEquals(expected.projectKey(), captor.getValue().projectKey());
    assertEquals(expected.address(), captor.getValue().address());
    assertEquals(expected.type(), captor.getValue().type());
  }

  @Test
  void reports_nothing_when_the_detection_was_not_launched_through_analysis() {
    subject.accept(Detection.builder().id(randomUUID().toString()).build());

    verifyNoInteractions(analysisMonitoringApi);
  }
}
