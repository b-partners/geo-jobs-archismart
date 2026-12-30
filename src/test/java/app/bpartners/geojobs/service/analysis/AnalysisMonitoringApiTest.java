package app.bpartners.geojobs.service.analysis;

import static java.util.UUID.randomUUID;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

class AnalysisMonitoringApiTest {
  private static final String BASE_URL = "https://analysis.test";
  private static final String SERVICE_KEY = "service-key";

  private final RestTemplate restTemplate = new RestTemplate();
  private final MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
  private final AnalysisMonitoringApi subject =
      new AnalysisMonitoringApi(restTemplate, BASE_URL + "/", SERVICE_KEY);

  @Test
  void records_the_detection_with_the_service_key() {
    var id = randomUUID().toString();
    var consumerId = randomUUID().toString();
    server
        .expect(requestTo(BASE_URL + "/v1/monitored-requests/" + id))
        .andExpect(method(HttpMethod.PUT))
        .andExpect(header("x-api-key", SERVICE_KEY))
        .andExpect(jsonPath("$.consumerId").value(consumerId))
        .andExpect(jsonPath("$.type").value("DETECTION_2D"))
        .andExpect(jsonPath("$.projectKey").value("v1:abc"))
        .andExpect(jsonPath("$.creationDatetime").value("2026-12-14T10:00:00Z"))
        .andRespond(withSuccess());

    subject.record(
        id,
        new MonitoredRequest(
            consumerId,
            MonitoredRequest.Type.DETECTION_2D,
            "v1:abc",
            null,
            "1 rue de Paris",
            "zone",
            Instant.parse("2026-12-14T10:00:00Z")));

    server.verify();
  }

  @Test
  void records_nothing_when_analysis_is_not_configured() {
    var unconfigured = new AnalysisMonitoringApi(mock(RestTemplate.class), "", "");

    assertDoesNotThrow(
        () ->
            unconfigured.record(
                randomUUID().toString(),
                new MonitoredRequest(
                    randomUUID().toString(),
                    MonitoredRequest.Type.MODEL_3D,
                    "k",
                    null,
                    null,
                    null,
                    Instant.now())));
    verifyNoInteractions(mock(RestTemplate.class));
  }
}
