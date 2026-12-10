package org.openbravo.dal.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.objenesis.ObjenesisStd;
import org.openbravo.base.provider.OBProvider;

/** Tests for the cleanup of lifecycle threads done by {@link DalThreadCleaner}. */
public class DalThreadCleanerTest {

  /** SessionHandler that needs no database. */
  public static class FakeSessionHandler extends SessionHandler {
  }

  private static SessionHandler handlerBefore;

  @Before
  public void setUp() {
    dirtyThread();
  }

  @After
  public void tearDown() {
    resetThread();
  }

  /** Leaves a SessionHandler, an OBContext and an admin mode stack in the current thread. */
  static void dirtyThread() {
    OBProvider.getInstance().register(SessionHandler.class, FakeSessionHandler.class, false);
    handlerBefore = SessionHandler.getInstance();
    OBContext.setOBContext(new ObjenesisStd().newInstance(OBContext.class));
    OBContext.setAdminMode();
    assertTrue(OBContext.getOBContext() != null);
  }

  static void resetThread() {
    OBContext.setOBContext((OBContext) null);
    OBContext.clearAdminModeStack();
    SessionHandler.deleteSessionHandler();
    OBProvider.getInstance().register(SessionHandler.class, SessionHandler.class, false);
  }

  static void assertThreadClean() {
    assertNull("OBContext left in thread", OBContext.getOBContext());
    // a new handler is created only if the previous one was removed from the thread
    assertNotSame("SessionHandler left in thread", handlerBefore, SessionHandler.getInstance());
  }

  @Test
  public void cleanLifecycleThreadRemovesContextAndHandler() {
    DalThreadCleaner.getInstance().cleanLifecycleThread();
    assertThreadClean();
  }

  @Test
  public void cleanLifecycleThreadNeverThrows() {
    try (MockedStatic<SessionHandler> mocked = Mockito.mockStatic(SessionHandler.class,
        Mockito.CALLS_REAL_METHODS)) {
      mocked.when(SessionHandler::isSessionHandlerPresent)
          .thenThrow(new IllegalStateException("forced failure"));
      DalThreadCleaner.getInstance().cleanLifecycleThread();
    }
    assertNull(OBContext.getOBContext());
    assertFalse(OBContext.getOBContext() != null);
  }
}
