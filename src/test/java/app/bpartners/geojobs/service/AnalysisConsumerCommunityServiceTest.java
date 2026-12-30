package app.bpartners.geojobs.service;

import static java.util.UUID.randomUUID;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import app.bpartners.geojobs.repository.CityJSONRequestRepository;
import app.bpartners.geojobs.repository.DetectionRepository;
import org.junit.jupiter.api.Test;

class AnalysisConsumerCommunityServiceTest {
  private final DetectionRepository detectionRepository = mock(DetectionRepository.class);
  private final CityJSONRequestRepository cityJSONRequestRepository =
      mock(CityJSONRequestRepository.class);
  private final AnalysisConsumerCommunityService subject =
      new AnalysisConsumerCommunityService(detectionRepository, cityJSONRequestRepository);

  @Test
  void attaches_the_detections_and_the_3d_requests_of_the_consumer_to_its_community() {
    var consumerId = randomUUID().toString();
    var communityId = randomUUID().toString();

    subject.attachWhatWasMadeFor(consumerId, communityId);

    verify(detectionRepository).attachToCommunity(consumerId, communityId);
    verify(cityJSONRequestRepository).attachToCommunity(consumerId, communityId);
  }
}
