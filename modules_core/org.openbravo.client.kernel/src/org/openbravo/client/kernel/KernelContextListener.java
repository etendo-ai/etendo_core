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
 * All portions are Copyright (C) 2011 Openbravo SLU 
 * All Rights Reserved. 
 * Contributor(s):  ______________________________________.
 ************************************************************************
 */

package org.openbravo.client.kernel;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;

import org.openbravo.base.weld.WeldUtils;
import org.openbravo.dal.core.DalThreadCleaner;
import org.openbravo.dal.service.OBDal;

/**
 * Initializes the kernel layer in a servlet environment.
 * 
 * @see KernelInitializer
 * 
 * @author mtaal
 */
public class KernelContextListener implements ServletContextListener {

  @Override
  public void contextInitialized(ServletContextEvent event) {
    try {
      WeldUtils.getInstanceFromStaticBeanManager(KernelInitializer.class).initialize();
      // persist what the initializers wrote, the cleanup below rolls back open transactions
      // (no-op if there is no open session)
      OBDal.getInstance().commitAndClose();
    } finally {
      // initializers use the DAL in the container thread, do not leave its state in it
      DalThreadCleaner.getInstance().cleanLifecycleThread();
    }
  }

  @Override
  public void contextDestroyed(ServletContextEvent event) {
  }
}
