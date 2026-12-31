package app.bpartners.geojobs.service;

import app.bpartners.geojobs.repository.CityJSONRequestRepository;
import app.bpartners.geojobs.repository.DetectionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Attaches to the community of an analysis consumer what was made for it before the community
 * existed, under the community of the service key.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisConsumerCommunityService {
  private final DetectionRepository detectionRepository;
  private final CityJSONRequestRepository cityJSONRequestRepository;

  @Transactional
  public void attachWhatWasMadeFor(String analysisConsumerId, String communityId) {
    var detections = detectionRepository.attachToCommunity(analysisConsumerId, communityId);
    var models = cityJSONRequestRepository.attachToCommunity(analysisConsumerId, communityId);
    log.info(
        "Attached {} detections and {} 3D requests of analysis consumer {} to community {}",
        detections,
        models,
        analysisConsumerId,
        communityId);
  }
}
