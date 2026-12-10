package org.openbravo.dal.core;

import static org.junit.Assert.assertNull;

import javax.servlet.ServletContextEvent;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openbravo.base.session.SessionFactoryController;

/** Tests for {@link DalContextListener}. */
public class DalContextListenerTest {

  @Before
  public void setUp() {
    DalThreadCleanerTest.dirtyThread();
  }

  @After
  public void tearDown() {
    DalThreadCleanerTest.resetThread();
  }

  /** Stopping the application must not leave DAL ThreadLocals in the stopping thread. */
  @Test
  public void contextDestroyedRemovesThreadContexts() {
    new DalContextListener().contextDestroyed((ServletContextEvent) null);
    DalThreadCleanerTest.assertThreadClean();
  }

  /** The existing contract of resetting the providers is kept. */
  @Test
  public void contextDestroyedStillResetsProviders() {
    new DalContextListener().contextDestroyed((ServletContextEvent) null);
    assertNull(SessionFactoryController.getInstance());
  }
}
