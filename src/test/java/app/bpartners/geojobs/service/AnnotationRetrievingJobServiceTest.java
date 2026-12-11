package app.bpartners.geojobs.service;

import static app.bpartners.geojobs.job.model.Status.HealthStatus.UNKNOWN;
import static app.bpartners.geojobs.job.model.Status.ProgressionStatus.PENDING;
import static app.bpartners.geojobs.job.model.Status.ProgressionStatus.PROCESSING;
import static java.time.Instant.now;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.bpartners.geojobs.endpoint.event.EventProducer;
import app.bpartners.geojobs.endpoint.event.model.annotation.AnnotationRetrievingJobCreated;
import app.bpartners.geojobs.endpoint.event.model.annotation.AnnotationRetrievingJobStatusChanged;
import app.bpartners.geojobs.endpoint.event.model.annotation.AnnotationRetrievingTaskCreated;
import app.bpartners.geojobs.job.model.JobStatus;
import app.bpartners.geojobs.job.model.TaskStatus;
import app.bpartners.geojobs.job.repository.JobStatusRepository;
import app.bpartners.geojobs.job.repository.TaskRepository;
import app.bpartners.geojobs.model.exception.NotFoundException;
import app.bpartners.geojobs.repository.AnnotationRetrievingJobRepository;
import app.bpartners.geojobs.repository.TaskStatisticRepository;
import app.bpartners.geojobs.repository.model.annotation.AnnotationRetrievingJob;
import app.bpartners.geojobs.repository.model.annotation.AnnotationRetrievingTask;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AnnotationRetrievingJobServiceTest {
  AnnotationRetrievingJobRepository repositoryMock = mock();
  JobStatusRepository jobStatusRepositoryMock = mock();
  TaskStatisticRepository taskStatisticRepositoryMock = mock();
  TaskRepository<AnnotationRetrievingTask> taskRepositoryMock = mock();
  EventProducer eventProducerMock = mock();
  AnnotationRetrievingJobService subject =
      new AnnotationRetrievingJobService(
          repositoryMock,
          jobStatusRepositoryMock,
          taskStatisticRepositoryMock,
          taskRepositoryMock,
          eventProducerMock,
          repositoryMock);

  private static AnnotationRetrievingJob job(String id, String progressionStatusJobId) {
    var job = AnnotationRetrievingJob.builder().id(id).annotationJobId("annotationJobId").build();
    job.setStatusHistory(
        new ArrayList<>(
            List.of(
                JobStatus.builder()
                    .id("status-" + progressionStatusJobId)
                    .jobId(id)
                    .progression(PENDING)
                    .health(UNKNOWN)
                    .creationDatetime(now())
                    .build())));
    return job;
  }

  private static AnnotationRetrievingTask task(String id) {
    return AnnotationRetrievingTask.builder()
        .id(id)
        .statusHistory(
            List.of(
                TaskStatus.builder()
                    .id("status-" + id)
                    .taskId(id)
                    .progression(PENDING)
                    .health(UNKNOWN)
                    .creationDatetime(now())
                    .build()))
        .build();
  }

  @SuppressWarnings("unchecked")
  private List<Object> publishedEvents() {
    var captor = ArgumentCaptor.forClass(List.class);
    verify(eventProducerMock, times(1)).accept(captor.capture());
    return (List<Object>) captor.getValue();
  }

  @Test
  void create_saves_the_job_and_its_tasks_then_announces_the_job() {
    var job = job("jobId", "1");
    var tasks = List.of(task("task1"), task("task2"));
    when(repositoryMock.save(job)).thenReturn(job);

    var actual = subject.create(job, tasks);

    assertSame(job, actual);
    verify(taskRepositoryMock).saveAll(tasks);
    var events = publishedEvents();
    assertEquals(1, events.size());
    assertSame(job, ((AnnotationRetrievingJobCreated) events.getFirst()).getRetrievingJob());
  }

  @Test
  void create_rejects_a_job_that_is_not_pending() {
    var job = job("jobId", "1");
    job.hasNewStatus(
        app.bpartners.geojobs.job.model.Status.builder()
            .progression(PROCESSING)
            .health(UNKNOWN)
            .creationDatetime(now())
            .build());
    var tasks = List.of(task("task1"));

    assertThrows(IllegalArgumentException.class, () -> subject.create(job, tasks));

    verify(eventProducerMock, never()).accept(any());
  }

  @Test
  void fire_tasks_announces_every_task_of_the_job() {
    var job = job("jobId", "1");
    var first = task("task1");
    var second = task("task2");
    when(repositoryMock.findById("jobId")).thenReturn(Optional.of(job));
    when(taskRepositoryMock.findAllByJobId("jobId")).thenReturn(List.of(first, second));

    var actual = subject.fireTasks("jobId");

    assertSame(job, actual);
    var captor = ArgumentCaptor.forClass(List.class);
    verify(eventProducerMock, times(2)).accept(captor.capture());
    var announcedTasks =
        captor.getAllValues().stream()
            .map(events -> ((AnnotationRetrievingTaskCreated) events.getFirst()))
            .map(AnnotationRetrievingTaskCreated::getAnnotationRetrievingTask)
            .toList();
    assertEquals(List.of(first, second), announcedTasks);
  }

  @Test
  void fire_tasks_fails_for_an_unknown_job() {
    when(repositoryMock.findById("missing")).thenReturn(Optional.empty());

    assertThrows(NotFoundException.class, () -> subject.fireTasks("missing"));
  }

  @Test
  void find_all_by_detection_job_id_reads_the_repository() {
    var jobs = List.of(job("jobId", "1"));
    when(repositoryMock.findAllByDetectionJobId("detectionJobId")).thenReturn(jobs);

    assertEquals(jobs, subject.findAllByDetectionJobId("detectionJobId"));
  }

  @Test
  void get_by_annotation_job_id_returns_the_matching_job() {
    var job = job("jobId", "1");
    when(repositoryMock.findByAnnotationJobId("annotationJobId")).thenReturn(Optional.of(job));

    assertSame(job, subject.getByAnnotationJobId("annotationJobId"));
  }

  @Test
  void get_by_annotation_job_id_fails_when_there_is_none() {
    when(repositoryMock.findByAnnotationJobId("annotationJobId")).thenReturn(Optional.empty());

    var error =
        assertThrows(
            NotFoundException.class, () -> subject.getByAnnotationJobId("annotationJobId"));

    assertTrue(error.getMessage().endsWith("annotation job id=annotationJobId"));
  }

  @Test
  void save_all_delegates_to_the_repository() {
    var jobs = List.of(job("jobId", "1"));
    when(repositoryMock.saveAll(jobs)).thenReturn(jobs);

    assertSame(jobs, subject.saveAll(jobs));
  }

  @Test
  void failing_a_job_announces_the_status_change() {
    var job = job("jobId", "1");
    when(repositoryMock.save(job)).thenReturn(job);

    subject.fail(job, "annotator unavailable");

    var events = publishedEvents();
    var statusChanged = (AnnotationRetrievingJobStatusChanged) events.getFirst();
    assertSame(job, statusChanged.getNewJob());
    assertEquals(PENDING, statusChanged.getOldJob().getStatus().getProgression());
  }
}
