package app.bpartners.geojobs.service.analysis;

import static org.springframework.http.HttpMethod.PUT;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

/** Reports to the analysis api the 2D detections and the 3D models that its consumers made. */
@Slf4j
@Component
public class AnalysisMonitoringApi {
  private static final String API_KEY_HEADER = "x-api-key";

  private final RestTemplate restTemplate;
  private final String analysisBaseUrl;
  private final String analysisServiceApiKey;

  public AnalysisMonitoringApi(
      RestTemplate restTemplate,
      @Value("${analysis.base.url:}") String analysisBaseUrl,
      @Value("${analysis.service.api.key:}") String analysisServiceApiKey) {
    this.restTemplate = restTemplate;
    this.analysisBaseUrl = StringUtils.trimTrailingCharacter(analysisBaseUrl, '/');
    this.analysisServiceApiKey = analysisServiceApiKey;
  }

  /** Records the detection under its identifier, reporting it again changes nothing. */
  public void record(String id, MonitoredRequest detection) {
    if (analysisBaseUrl.isBlank()) {
      log.warn("The analysis api is not configured, {} is not reported", id);
      return;
    }
    var headers = new HttpHeaders();
    headers.add(API_KEY_HEADER, analysisServiceApiKey);
    restTemplate.exchange(
        analysisBaseUrl + "/v1/monitored-requests/{id}",
        PUT,
        new HttpEntity<>(detection, headers),
        Void.class,
        id);
  }
}
