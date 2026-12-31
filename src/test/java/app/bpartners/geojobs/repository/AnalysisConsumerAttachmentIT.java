package app.bpartners.geojobs.repository;

import static java.util.UUID.randomUUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import app.bpartners.geojobs.conf.FacadeIT;
import app.bpartners.geojobs.endpoint.event.model.ThreeDTrackingRegistrationRequested;
import app.bpartners.geojobs.endpoint.rest.security.model.Authority;
import app.bpartners.geojobs.repository.model.SurfaceUnit;
import app.bpartners.geojobs.repository.model.cityjson.CityJSONRequest;
import app.bpartners.geojobs.repository.model.community.CommunityAuthorization;
import app.bpartners.geojobs.repository.model.detection.Detection;
import app.bpartners.geojobs.service.AnalysisConsumerCommunityService;
import app.bpartners.geojobs.service.analysis.AnalysisMonitoringApi;
import app.bpartners.geojobs.service.analysis.MonitoredRequest;
import app.bpartners.geojobs.service.event.ThreeDTrackingRegistrationRequestedService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

class AnalysisConsumerAttachmentIT extends FacadeIT {
  @Autowired CommunityAuthorizationRepository communityRepository;
  @Autowired DetectionRepository detectionRepository;
  @Autowired CityJSONRequestRepository cityJSONRequestRepository;
  @Autowired AnalysisConsumerCommunityService service;
  @Autowired ThreeDTrackingRegistrationRequestedService threeDTrackingRegistrationRequestedService;
  @MockBean AnalysisMonitoringApi analysisMonitoringApi;

  private final String serviceCommunityId = randomUUID().toString();
  private final String consumerCommunityId = randomUUID().toString();
  private final String consumerId = randomUUID().toString();

  @AfterEach
  void tearDown() {
    cityJSONRequestRepository.deleteAll();
    detectionRepository.deleteAll();
    communityRepository.deleteAll();
  }

  private void communities() {
    for (var id : new String[] {serviceCommunityId, consumerCommunityId}) {
      communityRepository.save(
          CommunityAuthorization.builder()
              .id(id)
              .name("community-" + id)
              .dashboardApiKey("dashboard-" + id)
              .role(Authority.Role.ROLE_COMMUNITY)
              .email(id + "@mail.com")
              .maxSurfaceUnit(SurfaceUnit.SQUARE_METER)
              .build());
    }
  }

  @Test
  void what_was_made_for_the_consumer_moves_to_its_community() {
    communities();
    var detection =
        detectionRepository.save(
            Detection.builder()
                .id(randomUUID().toString())
                .endToEndId(randomUUID().toString())
                .communityOwnerId(serviceCommunityId)
                .analysisConsumerId(consumerId)
                .build());
    var other =
        detectionRepository.save(
            Detection.builder()
                .id(randomUUID().toString())
                .endToEndId(randomUUID().toString())
                .communityOwnerId(serviceCommunityId)
                .analysisConsumerId(randomUUID().toString())
                .build());
    var request =
        cityJSONRequestRepository.save(
            CityJSONRequest.builder()
                .id(randomUUID().toString())
                .communityOwnerId(serviceCommunityId)
                .analysisConsumerId(consumerId)
                .build());

    service.attachWhatWasMadeFor(consumerId, consumerCommunityId);

    assertEquals(
        consumerCommunityId,
        detectionRepository.findById(detection.getId()).orElseThrow().getCommunityOwnerId());
    assertEquals(
        serviceCommunityId,
        detectionRepository.findById(other.getId()).orElseThrow().getCommunityOwnerId());
    assertEquals(
        consumerCommunityId,
        cityJSONRequestRepository.findById(request.getId()).orElseThrow().getCommunityOwnerId());
  }

  @Test
  void a_model_moved_to_the_consumer_community_is_still_reported_by_its_pending_event() {
    communities();
    var request =
        cityJSONRequestRepository.save(
            CityJSONRequest.builder()
                .id(randomUUID().toString())
                .communityOwnerId(serviceCommunityId)
                .analysisConsumerId(consumerId)
                .build());
    service.attachWhatWasMadeFor(consumerId, consumerCommunityId);

    threeDTrackingRegistrationRequestedService.accept(
        new ThreeDTrackingRegistrationRequested(request.getId(), serviceCommunityId));

    verify(analysisMonitoringApi).record(eq(request.getId()), any(MonitoredRequest.class));
  }
}
