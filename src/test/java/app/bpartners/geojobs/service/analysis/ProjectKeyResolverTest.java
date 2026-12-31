package app.bpartners.geojobs.service.analysis;

import static java.util.UUID.randomUUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import app.bpartners.geojobs.repository.model.cityjson.CityJSONRequest;
import app.bpartners.geojobs.repository.model.detection.Detection;
import org.junit.jupiter.api.Test;

class ProjectKeyResolverTest {
  private final ProjectKeyResolver subject = new ProjectKeyResolver();

  @Test
  void a_detection_keeps_the_key_provided_by_the_caller() {
    var detection = Detection.builder().id(randomUUID().toString()).projectKey("mine").build();

    assertEquals("mine", subject.of(detection));
  }

  @Test
  void a_detection_without_geometry_has_a_key_of_its_own() {
    var id = randomUUID().toString();

    assertEquals("detection:" + id, subject.of(Detection.builder().id(id).build()));
  }

  @Test
  void a_request_keeps_the_key_provided_by_the_caller() {
    var request = CityJSONRequest.builder().id(randomUUID().toString()).projectKey("mine").build();

    assertEquals("mine", subject.of(request));
  }

  @Test
  void a_request_without_geometry_has_a_key_of_its_own() {
    var id = randomUUID().toString();

    assertTrue(subject.of(CityJSONRequest.builder().id(id).build()).endsWith(id));
  }
}
