package org.openbravo.scheduling;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import javax.servlet.ServletException;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockedStatic;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;
import org.openbravo.database.SessionInfo;
import org.quartz.JobDataMap;
import org.quartz.JobKey;
import org.quartz.TriggerKey;
import org.quartz.JobExecutionContext;
import org.quartz.Scheduler;
import org.quartz.SchedulerContext;
import org.quartz.SchedulerException;
import org.quartz.Trigger;

/**
 * Test class for ProcessMonitor functionality.
 * Tests job execution veto logic and duration formatting.
 */
@RunWith(MockitoJUnitRunner.class)
public class ProcessMonitorTest {

  private ProcessMonitor processMonitor;

  @Mock
  private SchedulerContext schedulerContext;

  @Mock
  private Trigger trigger;

  @Mock
  private JobDataMap jobDataMap;

  @Mock
  private JobExecutionContext jobExecutionContext;

  @Mock
  private Scheduler scheduler;

  /**
   * Sets up the test environment before each test.
   * Initialize mocks and configures common trigger setup.
   *
   * @throws Exception if there's an error initializing the mocks or configuring the trigger
   */
  @Before
  public void setUp() throws Exception {
    MockitoAnnotations.openMocks(this);

    // Setup the ProcessMonitor
    processMonitor = new ProcessMonitor("TestMonitor", schedulerContext);

    // Common trigger setup
    when(trigger.getJobDataMap()).thenReturn(jobDataMap);
  }

  /**
   * Tests that job execution is not vetoed when concurrent executions are allowed.
   */
  @Test
  public void testVetoJobExecutionWithNoPreventConcurrentExecutions() {
    // Arrange
    when(jobDataMap.get(Process.PREVENT_CONCURRENT_EXECUTIONS)).thenReturn(false);

    // Act
    boolean result = processMonitor.vetoJobExecution(trigger, jobExecutionContext);

    // Assert
    assertFalse(result);
  }

  /**
   * Tests that job execution is not vetoed when there are no concurrent jobs running.
   *
   * @throws SchedulerException if there's an error accessing the scheduler
   *         or retrieving currently executing jobs
   */
  @Test
  public void testVetoJobExecutionWithPreventConcurrentExecutionsNoConcurrentJobs() throws SchedulerException {
    // Arrange
    when(jobDataMap.get(Process.PREVENT_CONCURRENT_EXECUTIONS)).thenReturn(true);
    when(jobDataMap.getString(Process.PROCESS_NAME)).thenReturn("TestProcess");
    when(jobDataMap.get(Process.PROCESS_ID)).thenReturn("TestProcessId");

    List<JobExecutionContext> emptyJobsList = new ArrayList<>();
    when(jobExecutionContext.getScheduler()).thenReturn(scheduler);
    when(scheduler.getCurrentlyExecutingJobs()).thenReturn(emptyJobsList);

    // Act
    boolean result = processMonitor.vetoJobExecution(trigger, jobExecutionContext);

    // Assert
    assertFalse(result);
  }

  /**
   * Tests that the monitor name is correctly returned.
   */
  @Test
  public void testGetName() {
    // Act
    String name = processMonitor.getName();

    // Assert
    assertEquals("TestMonitor", name);
  }

  /**
   * Tests the duration formatting for a typical duration value.
   */
  @Test
  public void testGetDuration() {
    // Arrange
    long duration = 3723456;

    // Act
    String result = ProcessMonitor.getDuration(duration);

    // Assert
    assertEquals("01:02:03.456", result);
  }

  /**
   * Tests the duration formatting for small duration values.
   * Verifies correct padding of zeros for milliseconds, seconds, and minutes.
   */
  @Test
  public void testGetDurationSmallValues() {
    // Arrange & Act & Assert
    assertEquals("00:00:01.005", ProcessMonitor.getDuration(1005));
    assertEquals("00:00:01.050", ProcessMonitor.getDuration(1050));
    assertEquals("00:00:01.005", ProcessMonitor.getDuration(1005));
    assertEquals("00:00:00.005", ProcessMonitor.getDuration(5));
  }

  private static final JobKey JOB_KEY = JobKey.jobKey("REQ1", OBScheduler.OB_GROUP);
  private static final TriggerKey TRIGGER_KEY = TriggerKey.triggerKey("REQ1", OBScheduler.OB_GROUP);

  private void stubOrphanTrigger(Date previousFireTime) {
    when(trigger.getKey()).thenReturn(TRIGGER_KEY);
    when(trigger.getJobKey()).thenReturn(JOB_KEY);
    when(jobDataMap.containsKey(ProcessBundle.KEY)).thenReturn(true);
    when(jobExecutionContext.getPreviousFireTime()).thenReturn(previousFireTime);
  }

  private static ProcessRequestData row(String id) {
    ProcessRequestData data = new ProcessRequestData();
    data.id = id;
    return data;
  }

  /**
   * An orphaned trigger (request deleted) that already fired is vetoed and its job removed.
   * Regression for ETP-6253: on develop the job is neither vetoed nor removed.
   */
  @Test
  public void testVetoJobExecutionVetoesAndRemovesOrphanedTrigger() throws Exception {
    stubOrphanTrigger(new Date());
    when(jobExecutionContext.getScheduler()).thenReturn(scheduler);
    try (MockedStatic<ProcessRequestData> req = mockStatic(ProcessRequestData.class);
        MockedStatic<ProcessRunData> run = mockStatic(ProcessRunData.class);
        MockedStatic<SessionInfo> session = mockStatic(SessionInfo.class)) {
      req.when(() -> ProcessRequestData.select(any(), anyString())).thenReturn(row(null));

      assertTrue(processMonitor.vetoJobExecution(trigger, jobExecutionContext));

      verify(scheduler, times(1)).deleteJob(JOB_KEY);
      run.verifyNoInteractions();
      session.verify(SessionInfo::init);
    }
  }

  /** On the first fire a missing row may be an uncommitted request: never remove it. */
  @Test
  public void testVetoJobExecutionKeepsJobOnFirstFireWhenRequestNotVisible() throws Exception {
    when(trigger.getJobKey()).thenReturn(JOB_KEY);
    when(jobDataMap.containsKey(ProcessBundle.KEY)).thenReturn(true);
    when(jobExecutionContext.getPreviousFireTime()).thenReturn(null);
    try (MockedStatic<ProcessRequestData> req = mockStatic(ProcessRequestData.class)) {
      assertFalse(processMonitor.vetoJobExecution(trigger, jobExecutionContext));

      req.verifyNoInteractions();
      verify(scheduler, never()).deleteJob(any());
    }
  }

  @Test
  public void testVetoJobExecutionKeepsExistingRequest() throws Exception {
    stubOrphanTrigger(new Date());
    try (MockedStatic<ProcessRequestData> req = mockStatic(ProcessRequestData.class)) {
      req.when(() -> ProcessRequestData.select(any(), anyString())).thenReturn(row("REQ1"));

      assertFalse(processMonitor.vetoJobExecution(trigger, jobExecutionContext));

      verify(scheduler, never()).deleteJob(any());
    }
  }

  @Test
  public void testVetoJobExecutionDoesNotRemoveJobWhenLookupFails() throws Exception {
    stubOrphanTrigger(new Date());
    try (MockedStatic<ProcessRequestData> req = mockStatic(ProcessRequestData.class)) {
      req.when(() -> ProcessRequestData.select(any(), anyString()))
          .thenThrow(new ServletException("This connection has been closed."));

      assertFalse(processMonitor.vetoJobExecution(trigger, jobExecutionContext));

      verify(scheduler, never()).deleteJob(any());
    }
  }

  @Test
  public void testVetoJobExecutionDoesNotThrowWhenDeleteJobFails() throws Exception {
    stubOrphanTrigger(new Date());
    when(jobExecutionContext.getScheduler()).thenReturn(scheduler);
    doThrow(new SchedulerException("boom")).when(scheduler).deleteJob(JOB_KEY);
    try (MockedStatic<ProcessRequestData> req = mockStatic(ProcessRequestData.class);
        MockedStatic<SessionInfo> session = mockStatic(SessionInfo.class)) {
      req.when(() -> ProcessRequestData.select(any(), anyString())).thenReturn(row(null));

      assertFalse(processMonitor.vetoJobExecution(trigger, jobExecutionContext));

      // the connection is released even when deleteJob fails
      session.verify(SessionInfo::init);
    }
  }

  private ProcessBundle misfiredBundle() {
    ProcessBundle bundle = mock(ProcessBundle.class);
    ProcessContext ctx = mock(ProcessContext.class);
    when(bundle.getContext()).thenReturn(ctx);
    when(bundle.getProcessRequestId()).thenReturn("REQ1");
    return bundle;
  }

  /** A misfire of an orphaned request does not try to insert a run (ETP-6253). */
  @Test
  public void testTriggerMisfiredSkipsInsertForOrphanedRequest() {
    ProcessBundle bundle = misfiredBundle();
    try (MockedStatic<ProcessBundle> bundles = mockStatic(ProcessBundle.class);
        MockedStatic<ProcessRequestData> req = mockStatic(ProcessRequestData.class);
        MockedStatic<ProcessRunData> run = mockStatic(ProcessRunData.class);
        MockedStatic<SessionInfo> session = mockStatic(SessionInfo.class)) {
      bundles.when(() -> ProcessBundle.mapToObject(any())).thenReturn(bundle);
      req.when(() -> ProcessRequestData.select(any(), anyString())).thenReturn(row(null));

      processMonitor.triggerMisfired(trigger);

      run.verifyNoInteractions();
      session.verify(SessionInfo::init);
    }
  }

  @Test
  public void testTriggerMisfiredInsertsWhenLookupFails() {
    ProcessBundle bundle = misfiredBundle();
    try (MockedStatic<ProcessBundle> bundles = mockStatic(ProcessBundle.class);
        MockedStatic<ProcessRequestData> req = mockStatic(ProcessRequestData.class);
        MockedStatic<ProcessRunData> run = mockStatic(ProcessRunData.class)) {
      bundles.when(() -> ProcessBundle.mapToObject(any())).thenReturn(bundle);
      req.when(() -> ProcessRequestData.select(any(), anyString()))
          .thenThrow(new ServletException("closed"));

      processMonitor.triggerMisfired(trigger);

      run.verify(() -> ProcessRunData.insert(any(), any(), any(), any(), any(), any(), any(),
          any(), any(), any(), any()));
    }
  }

  @Test
  public void testTriggerMisfiredInsertsForExistingRequest() {
    ProcessBundle bundle = misfiredBundle();
    try (MockedStatic<ProcessBundle> bundles = mockStatic(ProcessBundle.class);
        MockedStatic<ProcessRequestData> req = mockStatic(ProcessRequestData.class);
        MockedStatic<ProcessRunData> run = mockStatic(ProcessRunData.class)) {
      bundles.when(() -> ProcessBundle.mapToObject(any())).thenReturn(bundle);
      req.when(() -> ProcessRequestData.select(any(), anyString())).thenReturn(row("REQ1"));

      processMonitor.triggerMisfired(trigger);

      run.verify(() -> ProcessRunData.insert(any(), any(), any(), any(), any(), any(), any(),
          any(), any(), any(), any()));
    }
  }
}
