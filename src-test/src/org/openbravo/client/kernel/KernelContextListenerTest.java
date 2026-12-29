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

package org.openbravo.client.kernel;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import javax.servlet.ServletContextEvent;

import org.junit.After;
import org.junit.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.objenesis.ObjenesisStd;
import org.openbravo.base.weld.WeldUtils;
import org.openbravo.dal.core.DalThreadCleaner;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;

/** Tests for {@link KernelContextListener}. */
public class KernelContextListenerTest {

  @After
  public void tearDown() {
    OBContext.setOBContext((OBContext) null);
    OBContext.clearAdminModeStack();
  }

  /**
   * Initializers set an OBContext and admin mode in the container thread, which must be clean
   * afterwards.
   */
  @Test
  public void contextInitializedCleansThread() {
    KernelInitializer initializer = Mockito.mock(KernelInitializer.class);
    Mockito.doAnswer(inv -> {
      OBContext.setOBContext(new ObjenesisStd().newInstance(OBContext.class));
      OBContext.setAdminMode();
      return null;
    }).when(initializer).initialize();
    try (MockedStatic<WeldUtils> weld = Mockito.mockStatic(WeldUtils.class);
        MockedStatic<OBDal> obDal = Mockito.mockStatic(OBDal.class)) {
      obDal.when(OBDal::getInstance).thenReturn(Mockito.mock(OBDal.class));
      weld.when(() -> WeldUtils.getInstanceFromStaticBeanManager(KernelInitializer.class))
          .thenReturn(initializer);
      new KernelContextListener().contextInitialized((ServletContextEvent) null);
    }
    assertNull(OBContext.getOBContext());
    OBContext.setOBContext(new ObjenesisStd().newInstance(OBContext.class));
    assertFalse(OBContext.getOBContext().isInAdministratorMode());
  }

  /** Work left pending by the initializers is committed before the thread cleanup rolls back. */
  @Test
  public void successfulInitializeCommitsBeforeCleanup() {
    KernelInitializer initializer = Mockito.mock(KernelInitializer.class);
    OBDal dal = Mockito.mock(OBDal.class);
    DalThreadCleaner cleaner = Mockito.mock(DalThreadCleaner.class);
    try (MockedStatic<WeldUtils> weld = Mockito.mockStatic(WeldUtils.class);
        MockedStatic<OBDal> obDal = Mockito.mockStatic(OBDal.class);
        MockedStatic<DalThreadCleaner> threadCleaner = Mockito
            .mockStatic(DalThreadCleaner.class)) {
      weld.when(() -> WeldUtils.getInstanceFromStaticBeanManager(KernelInitializer.class))
          .thenReturn(initializer);
      obDal.when(OBDal::getInstance).thenReturn(dal);
      threadCleaner.when(DalThreadCleaner::getInstance).thenReturn(cleaner);
      new KernelContextListener().contextInitialized((ServletContextEvent) null);
    }
    InOrder order = Mockito.inOrder(initializer, dal, cleaner);
    order.verify(initializer).initialize();
    order.verify(dal).commitAndClose();
    order.verify(cleaner).cleanLifecycleThread();
  }

  /** A failing initialization is not committed, the thread cleanup rolls it back. */
  @Test
  public void failedInitializeDoesNotCommit() {
    KernelInitializer initializer = Mockito.mock(KernelInitializer.class);
    Mockito.doThrow(new IllegalStateException()).when(initializer).initialize();
    OBDal dal = Mockito.mock(OBDal.class);
    DalThreadCleaner cleaner = Mockito.mock(DalThreadCleaner.class);
    try (MockedStatic<WeldUtils> weld = Mockito.mockStatic(WeldUtils.class);
        MockedStatic<OBDal> obDal = Mockito.mockStatic(OBDal.class);
        MockedStatic<DalThreadCleaner> threadCleaner = Mockito
            .mockStatic(DalThreadCleaner.class)) {
      weld.when(() -> WeldUtils.getInstanceFromStaticBeanManager(KernelInitializer.class))
          .thenReturn(initializer);
      obDal.when(OBDal::getInstance).thenReturn(dal);
      threadCleaner.when(DalThreadCleaner::getInstance).thenReturn(cleaner);
      KernelContextListener listener = new KernelContextListener();
      try {
        listener.contextInitialized((ServletContextEvent) null);
        fail("Expected IllegalStateException");
      } catch (IllegalStateException expected) {
        // The initializer failure is propagated to the container
      }
    }
    Mockito.verify(dal, Mockito.never()).commitAndClose();
    Mockito.verify(cleaner).cleanLifecycleThread();
  }
}
