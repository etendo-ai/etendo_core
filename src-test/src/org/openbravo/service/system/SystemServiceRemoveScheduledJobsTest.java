package org.openbravo.service.system;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;

/** Tests the Quartz job removal done by Delete Client. */
public class SystemServiceRemoveScheduledJobsTest {

  private static JobKey key(String id) {
    return JobKey.jobKey(id, "OB_QUARTZ_GROUP");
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
    SystemService.removeScheduledJobs(null, Collections.singletonList("A"));
  }
}
