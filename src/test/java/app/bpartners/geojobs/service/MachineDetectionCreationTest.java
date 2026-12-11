package app.bpartners.geojobs.service;

import static app.bpartners.geojobs.repository.model.detection.ZoneDetectionJob.DetectionType.MACHINE;
import static java.util.UUID.randomUUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.bpartners.geojobs.job.model.Status;
import app.bpartners.geojobs.repository.model.Parcel;
import app.bpartners.geojobs.repository.model.ParcelContent;
import app.bpartners.geojobs.repository.model.TileDetectionTask;
import app.bpartners.geojobs.repository.model.detection.DetectableObjectConfiguration;
import app.bpartners.geojobs.repository.model.detection.Detection;
import app.bpartners.geojobs.repository.model.detection.ZoneDetectionJob;
import app.bpartners.geojobs.repository.model.tiling.ParcelTilingTask;
import app.bpartners.geojobs.repository.model.tiling.Tile;
import app.bpartners.geojobs.repository.model.tiling.ZoneTilingJob;
import app.bpartners.geojobs.service.detection.DetectionMachineDetectionStatisticsComputer;
import app.bpartners.geojobs.service.detection.MachineDetectionCreation;
import app.bpartners.geojobs.service.detection.ZoneDetectionJobService;
import app.bpartners.geojobs.validator.ZoneDetectionJobValidator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MachineDetectionCreationTest {
  ZoneDetectionJobService zoneDetectionJobServiceMock = mock();
  ZoneDetectionJobValidator detectionJobValidatorMock = mock();
  DetectionMachineDetectionStatisticsComputer detectionStatisticsComputerMock = mock();
  TileDuplicationRemover tileDuplicationRemoverMock = mock();
  MachineDetectionCreation subject =
      new MachineDetectionCreation(
          zoneDetectionJobServiceMock,
          detectionJobValidatorMock,
          detectionStatisticsComputerMock,
          tileDuplicationRemoverMock);

  @Test
  void job_validate_and_processed() {
    var detectionMock = mock(Detection.class);
    var zoneTilingJobMock = mock(ZoneTilingJob.class);
    var zoneDetectionJobMock = mock(ZoneDetectionJob.class);
    var restDetectionMock = mock(app.bpartners.geojobs.endpoint.rest.model.Detection.class);
    var zoneTilingJobId = randomUUID().toString();
    var zoneDetectionJobId = randomUUID().toString();

    when(zoneTilingJobMock.getId()).thenReturn(zoneTilingJobId);
    when(zoneDetectionJobMock.getId()).thenReturn(zoneDetectionJobId);
    when(zoneDetectionJobServiceMock.getByTilingJobId(zoneTilingJobMock.getId(), MACHINE))
        .thenReturn(zoneDetectionJobMock);
    when(zoneDetectionJobServiceMock.processZDJ(eq(zoneDetectionJobId), anyList()))
        .thenReturn(zoneDetectionJobMock);
    when(detectionStatisticsComputerMock.apply(detectionMock, zoneDetectionJobId))
        .thenReturn(restDetectionMock);

    var actual = subject.apply(detectionMock, zoneTilingJobMock);

    assertEquals(restDetectionMock, actual);
  }

  @Test
  void process_machine_detection_consumes_one_task_per_unique_tile_and_marks_the_job_finished() {
    var configurations = List.of(DetectableObjectConfiguration.builder().id("conf").build());
    var detection = Detection.builder().detectableObjectConfigurations(configurations).build();
    var zoneDetectionJob = ZoneDetectionJob.builder().id("zdjId").build();
    var firstTile = Tile.builder().id("tile1").build();
    var secondTile = Tile.builder().id("tile2").build();
    var firstTask = ParcelTilingTask.builder().id("task1").build();
    firstTask.setParcels(
        List.of(
            Parcel.builder()
                .parcelContent(
                    ParcelContent.builder().tiles(List.of(firstTile, secondTile)).build())
                .build()));
    var secondTask = ParcelTilingTask.builder().id("task2").build();
    secondTask.setParcels(
        List.of(
            Parcel.builder()
                .parcelContent(ParcelContent.builder().tiles(List.of(firstTile)).build())
                .build()));
    when(tileDuplicationRemoverMock.apply(anyList())).thenReturn(List.of(firstTile, secondTile));

    subject.processMachineDetection(detection, zoneDetectionJob, List.of(firstTask, secondTask));

    var duplicatedCaptor = ArgumentCaptor.forClass(List.class);
    verify(tileDuplicationRemoverMock).apply(duplicatedCaptor.capture());
    assertEquals(List.of(firstTile, secondTile, firstTile), duplicatedCaptor.getValue());
    var tasksCaptor = ArgumentCaptor.forClass(List.class);
    verify(zoneDetectionJobServiceMock).consumeTasks(tasksCaptor.capture());
    var tasks = (List<TileDetectionTask>) tasksCaptor.getValue();
    assertEquals(
        List.of(firstTile, secondTile), tasks.stream().map(TileDetectionTask::getTile).toList());
    assertTrue(tasks.stream().allMatch(task -> "zdjId".equals(task.getZoneDetectionJobId())));
    assertTrue(
        tasks.stream()
            .allMatch(task -> configurations.equals(task.getDetectableObjectConfigurations())));
    var jobCaptor = ArgumentCaptor.forClass(ZoneDetectionJob.class);
    verify(zoneDetectionJobServiceMock).save(jobCaptor.capture());
    var savedStatus = jobCaptor.getValue().getStatus();
    assertEquals(Status.ProgressionStatus.FINISHED, savedStatus.getProgression());
    assertEquals(Status.HealthStatus.SUCCEEDED, savedStatus.getHealth());
  }
}
