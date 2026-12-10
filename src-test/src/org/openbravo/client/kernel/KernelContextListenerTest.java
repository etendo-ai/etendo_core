package org.openbravo.client.kernel;

import static org.junit.Assert.assertNull;

import javax.servlet.ServletContextEvent;

import org.junit.After;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.objenesis.ObjenesisStd;
import org.openbravo.base.weld.WeldUtils;
import org.openbravo.dal.core.OBContext;

/** Tests for {@link KernelContextListener}. */
public class KernelContextListenerTest {

  @After
  public void tearDown() {
    OBContext.setOBContext((OBContext) null);
    OBContext.clearAdminModeStack();
  }

  /** Initializers set an OBContext in the container thread, which must be clean afterwards. */
  @Test
  public void contextInitializedCleansThread() {
    KernelInitializer initializer = Mockito.mock(KernelInitializer.class);
    Mockito.doAnswer(inv -> {
      OBContext.setOBContext(new ObjenesisStd().newInstance(OBContext.class));
      return null;
    }).when(initializer).initialize();
    try (MockedStatic<WeldUtils> weld = Mockito.mockStatic(WeldUtils.class)) {
      weld.when(() -> WeldUtils.getInstanceFromStaticBeanManager(KernelInitializer.class))
          .thenReturn(initializer);
      new KernelContextListener().contextInitialized((ServletContextEvent) null);
    }
    assertNull(OBContext.getOBContext());
  }
}
