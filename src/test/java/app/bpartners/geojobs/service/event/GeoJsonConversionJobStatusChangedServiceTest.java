package app.bpartners.geojobs.service.event;

import static app.bpartners.geojobs.job.model.Status.HealthStatus.FAILED;
import static app.bpartners.geojobs.job.model.Status.HealthStatus.SUCCEEDED;
import static app.bpartners.geojobs.job.model.Status.HealthStatus.UNKNOWN;
import static app.bpartners.geojobs.job.model.Status.ProgressionStatus.FINISHED;
import static app.bpartners.geojobs.job.model.Status.ProgressionStatus.PROCESSING;
import static java.time.Instant.now;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.bpartners.geojobs.endpoint.event.EventProducer;
import app.bpartners.geojobs.endpoint.event.model.GeoJsonConversionAssemblyInitiated;
import app.bpartners.geojobs.endpoint.event.model.GeoJsonConversionJobStatusChanged;
import app.bpartners.geojobs.job.model.JobStatus;
import app.bpartners.geojobs.repository.DetectionRepository;
import app.bpartners.geojobs.repository.model.detection.Detection;
import app.bpartners.geojobs.repository.model.geojson.GeoJsonConversionJob;
import app.bpartners.geojobs.service.DetectionFinishedMailer;
import app.bpartners.geojobs.service.EmailRecipientResolver;
import app.bpartners.geojobs.service.StatusChangedHandler;
import app.bpartners.geojobs.template.HTMLTemplateParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.thymeleaf.context.Context;

class GeoJsonConversionJobStatusChangedServiceTest {
  StatusChangedHandler statusChangedHandlerMock = mock();
  EventProducer eventProducerMock = mock();
  DetectionRepository detectionRepositoryMock = mock();
  DetectionFinishedMailer mailerMock = mock();
  HTMLTemplateParser htmlTemplateParserMock = mock();
  EmailRecipientResolver emailRecipientResolverMock = mock();
  GeoJsonConversionJobStatusChangedService subject =
      new GeoJsonConversionJobStatusChangedService(
          statusChangedHandlerMock,
          eventProducerMock,
          detectionRepositoryMock,
          mailerMock,
          htmlTemplateParserMock,
          emailRecipientResolverMock);

  private static GeoJsonConversionJob job(
      app.bpartners.geojobs.job.model.Status.ProgressionStatus progression,
      app.bpartners.geojobs.job.model.Status.HealthStatus health) {
    return GeoJsonConversionJob.builder()
        .id("conversionJobId")
        .zoneDetectionJobId("zdjId")
        .emailReceiver("job-receiver@example.com")
        .statusHistory(
            new ArrayList<>(
                List.of(
                    JobStatus.builder()
                        .id("status-" + progression + health)
                        .jobId("conversionJobId")
                        .progression(progression)
                        .health(health)
                        .creationDatetime(now())
                        .build())))
        .build();
  }

  private record Handlers(Runnable onSucceeded, Runnable onFailed) {}

  private Handlers acceptEventAndCaptureHandlers(GeoJsonConversionJobStatusChanged event) {
    subject.accept(event);
    var succeededCaptor = ArgumentCaptor.forClass(Runnable.class);
    var failedCaptor = ArgumentCaptor.forClass(Runnable.class);
    verify(statusChangedHandlerMock)
        .handle(
            eq(event),
            eq(event.getNewJob().getStatus()),
            eq(event.getOldJob().getStatus()),
            succeededCaptor.capture(),
            failedCaptor.capture());
    return new Handlers(succeededCaptor.getValue(), failedCaptor.getValue());
  }

  private GeoJsonConversionJobStatusChanged failedEvent() {
    return GeoJsonConversionJobStatusChanged.builder()
        .oldJob(job(PROCESSING, UNKNOWN))
        .newJob(job(FINISHED, FAILED))
        .build();
  }

  @Test
  void succeeded_conversion_initiates_the_assembly_of_the_geo_json() {
    var event =
        GeoJsonConversionJobStatusChanged.builder()
            .oldJob(job(PROCESSING, UNKNOWN))
            .newJob(job(FINISHED, SUCCEEDED))
            .build();

    var handlers = acceptEventAndCaptureHandlers(event);
    handlers.onSucceeded().run();

    var captor = ArgumentCaptor.forClass(List.class);
    verify(eventProducerMock).accept(captor.capture());
    var assemblyInitiated = (GeoJsonConversionAssemblyInitiated) captor.getValue().getFirst();
    assertEquals("conversionJobId", assemblyInitiated.getGeoJsonConversionJobId());
  }

  @Test
  void failed_conversion_of_a_detection_mails_the_detection_receiver() {
    var detection =
        Detection.builder()
            .id("detectionId")
            .endToEndId("e2eId")
            .emailReceiver("detection-receiver@example.com")
            .build();
    when(detectionRepositoryMock.findByZdjId("zdjId")).thenReturn(Optional.of(detection));
    when(emailRecipientResolverMock.resolve(detection, "detection-receiver@example.com"))
        .thenReturn("resolved@example.com");
    when(htmlTemplateParserMock.apply(
            eq("geo_json_conversion_job_failed_template"), any(Context.class)))
        .thenReturn("<html>failed</html>");

    var handlers = acceptEventAndCaptureHandlers(failedEvent());
    handlers.onFailed().run();

    verify(mailerMock)
        .accept(
            "resolved@example.com",
            "Erreur survenue lors du traitement de la détection portant l'ID e2eId",
            "<html>failed</html>");
    var contextCaptor = ArgumentCaptor.forClass(Context.class);
    verify(htmlTemplateParserMock)
        .apply(eq("geo_json_conversion_job_failed_template"), contextCaptor.capture());
    assertEquals(detection, contextCaptor.getValue().getVariable("detection"));
    assertEquals(
        "conversionJobId",
        ((GeoJsonConversionJob) contextCaptor.getValue().getVariable("failedJob")).getId());
  }

  @Test
  void failed_conversion_without_detection_mails_the_job_receiver() {
    when(detectionRepositoryMock.findByZdjId("zdjId")).thenReturn(Optional.empty());
    when(emailRecipientResolverMock.resolve((Detection) null, "job-receiver@example.com"))
        .thenReturn("resolved@example.com");
    when(htmlTemplateParserMock.apply(
            eq("geo_json_conversion_job_failed_template"), any(Context.class)))
        .thenReturn("<html>failed</html>");

    var handlers = acceptEventAndCaptureHandlers(failedEvent());
    handlers.onFailed().run();

    verify(mailerMock)
        .accept(
            "resolved@example.com",
            "Erreur survenue lors du traitement de la conversion en geojson (id=conversionJobId)",
            "<html>failed</html>");
  }
}
