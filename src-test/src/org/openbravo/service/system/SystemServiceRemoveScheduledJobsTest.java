package org.openbravo.service.system;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;
import org.openbravo.scheduling.OBScheduler;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;

/** Tests the Quartz job removal done by Delete Client. */
public class SystemServiceRemoveScheduledJobsTest {

  private static JobKey key(String id) {
    return JobKey.jobKey(id, OBScheduler.OB_GROUP);
  }

  @Test
  public void deletesEveryJobOfTheGivenRequests() throws SchedulerException {
    Scheduler scheduler = mock(Scheduler.class);

    SystemService.removeScheduledJobs(scheduler, Arrays.asList("A", "B"));

    verify(scheduler).deleteJob(key("A"));
    verify(scheduler).deleteJob(key("B"));
    verifyNoMoreInteractions(scheduler);
  }

  @Test
  public void continuesAfterSchedulerException() throws SchedulerException {
    Scheduler scheduler = mock(Scheduler.class);
    doThrow(new SchedulerException("boom")).when(scheduler).deleteJob(key("A"));

    SystemService.removeScheduledJobs(scheduler, Arrays.asList("A", "B"));

    verify(scheduler).deleteJob(key("B"));
  }

  @Test
  public void doesNothingWithoutScheduler() {
    List<String> requestIds = mock(List.class);

    SystemService.removeScheduledJobs(null, requestIds);

    verifyNoInteractions(requestIds);
  }
}
