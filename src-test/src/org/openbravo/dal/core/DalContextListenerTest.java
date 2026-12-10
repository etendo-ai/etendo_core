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

import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import javax.servlet.ServletContextEvent;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.openbravo.base.model.ModelProvider;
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

  /**
   * Stopping the application must not leave DAL ThreadLocals in the stopping thread. The JVM-wide
   * providers are mocked so the test does not reset the ones other tests may be using.
   */
  @Test
  public void contextDestroyedRemovesThreadContexts() {
    try (MockedStatic<ModelProvider> model = mockStatic(ModelProvider.class);
        MockedStatic<SessionFactoryController> sfc = mockStatic(SessionFactoryController.class)) {
      new DalContextListener().contextDestroyed((ServletContextEvent) null);
    }
    DalThreadCleanerTest.assertThreadClean();
  }

  /** The existing contract of resetting the providers is kept. */
  @Test
  public void contextDestroyedStillResetsProviders() {
    try (MockedStatic<ModelProvider> model = mockStatic(ModelProvider.class);
        MockedStatic<SessionFactoryController> sfc = mockStatic(SessionFactoryController.class)) {
      new DalContextListener().contextDestroyed((ServletContextEvent) null);
      model.verify(() -> ModelProvider.setInstance(null), times(1));
      sfc.verify(() -> SessionFactoryController.setInstance(null), times(1));
    }
  }
}
