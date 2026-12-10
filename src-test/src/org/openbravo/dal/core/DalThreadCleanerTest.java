/*
 *************************************************************************
 * The contents of this file are subject to the Openbravo  Public  License
 * Version  1.1  (the  "License"),  being   the  Mozilla   Public  License
 * Version 1.1  with a permitted attribution clause; you may not  use this
 * file except in compliance with the License. You  may  obtain  a copy of
 * the License at http://www.openbravo.com/legal/license.html 
 * Software distributed under the License  is  distributed  on  an "AS IS"
 * basis, WITHOUT WARRANTY OF ANY KIND, either express or implied. See the
 * License for the specific  language  governing  rights  and  limitations
 * under the License. 
 * The Original Code is Openbravo ERP. 
 * The Initial Developer of the Original Code is Openbravo SLU 
 * All portions are Copyright (C) 2026 Openbravo SLU 
 * All Rights Reserved. 
 * Contributor(s):  ______________________________________.
 ************************************************************************
 */

package org.openbravo.dal.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;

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
    assertNotNull(OBContext.getOBContext());
  }

  static void resetThread() {
    OBContext.setOBContext((OBContext) null);
    OBContext.clearAdminModeStack();
    SessionHandler.deleteSessionHandler();
    OBProvider.getInstance().register(SessionHandler.class, SessionHandler.class, false);
  }

  static void assertThreadClean() {
    assertNull("OBContext left in thread", OBContext.getOBContext());
    // the admin mode stack is only visible through a context: a fresh one must not be in admin mode
    OBContext.setOBContext(new ObjenesisStd().newInstance(OBContext.class));
    assertFalse("admin mode left in thread", OBContext.getOBContext().isInAdministratorMode());
    OBContext.setOBContext((OBContext) null);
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
  }
}
