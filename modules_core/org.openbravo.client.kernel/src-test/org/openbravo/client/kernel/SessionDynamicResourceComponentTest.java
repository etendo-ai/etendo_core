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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThan;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.apache.logging.log4j.Level;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openbravo.base.session.OBPropertiesProvider;
import org.openbravo.test.base.OBBaseTest;

/**
 * Tests the slow generation report of the {@link SessionDynamicResourceComponent}.
 */
public class SessionDynamicResourceComponentTest extends OBBaseTest {
  private static final String PROPERTY = SessionDynamicResourceComponent.SLOW_THRESHOLD_PROPERTY;

  private String originalThreshold;
  private final SessionDynamicResourceComponent component = new SessionDynamicResourceComponent();

  @Before
  public void saveState() {
    originalThreshold = props().getProperty(PROPERTY);
    SessionDynamicResourceComponent.resetFirstGeneration();
    setTestLogAppenderLevel(Level.WARN);
  }

  @After
  public void restoreState() {
    if (originalThreshold == null) {
      props().remove(PROPERTY);
    } else {
      props().setProperty(PROPERTY, originalThreshold);
    }
    SessionDynamicResourceComponent.resetFirstGeneration();
  }

  @Test
  public void slowGenerationLogsWarnWithComponentBreakdown() {
    props().setProperty(PROPERTY, "100");
    Map<String, Long> timings = new LinkedHashMap<>();
    timings.put("Labels", 250L);
    timings.put("ApplicationMenu", 12000L);
    timings.put("UserInfo", 60L);

    component.reportGeneration(12645, timings);

    List<String> warns = getTestLogAppender().getMessages(Level.WARN);
    assertThat(warns, hasSize(1));
    String msg = warns.get(0);
    // TestLogAppender records the raw parameterized message: the arguments are in stringArgs
    assertThat(msg, containsString("stringArgs=[12645, 100, "));
    assertThat(msg, containsString("Labels=250 ms"));
    assertThat(msg, containsString("ApplicationMenu=12000 ms"));
    assertThat(msg, containsString("UserInfo=60 ms"));
    assertThat("components are sorted by descending time", msg.indexOf("ApplicationMenu"),
        lessThan(msg.indexOf("Labels=")));
    assertThat(msg.indexOf("Labels="), lessThan(msg.indexOf("UserInfo=")));
  }

  @Test
  public void fastGenerationLogsNoWarn() {
    props().setProperty(PROPERTY, "5000");
    Map<String, Long> timings = new LinkedHashMap<>();
    timings.put("Labels", 10L);

    component.reportGeneration(10, timings);

    assertThat(getTestLogAppender().getMessages(Level.WARN), empty());
  }

  @Test
  public void firstGenerationFlagOnlyOnFirstReport() {
    props().setProperty(PROPERTY, "0");
    Map<String, Long> timings = new LinkedHashMap<>();
    timings.put("Labels", 1L);

    component.reportGeneration(1, timings);
    component.reportGeneration(1, timings);

    List<String> warns = getTestLogAppender().getMessages(Level.WARN);
    assertThat(warns, hasSize(2));
    assertThat(warns.get(0), containsString("stringArgs=[1, 0, true,"));
    assertThat(warns.get(1), containsString("stringArgs=[1, 0, false,"));
  }

  @Test
  public void invalidThresholdFallsBackToDefault() {
    long expected = SessionDynamicResourceComponent.DEFAULT_SLOW_THRESHOLD_MS;
    assertThat(expected, equalTo(5000L));

    props().remove(PROPERTY);
    assertThat(component.getSlowGenerationThresholdMs(), equalTo(expected));
    props().setProperty(PROPERTY, "abc");
    assertThat(component.getSlowGenerationThresholdMs(), equalTo(expected));
    props().setProperty(PROPERTY, "-1");
    assertThat(component.getSlowGenerationThresholdMs(), equalTo(expected));
    props().setProperty(PROPERTY, " 250 ");
    assertThat(component.getSlowGenerationThresholdMs(), equalTo(250L));
  }

  private static Properties props() {
    return OBPropertiesProvider.getInstance().getOpenbravoProperties();
  }
}
