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
 * All portions are Copyright (C) 2017 Openbravo SLU 
 * All Rights Reserved. 
 * Contributor(s):  ______________________________________.
 ************************************************************************
 */
package org.openbravo.client.kernel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import javax.enterprise.inject.Any;
import javax.enterprise.inject.Instance;
import javax.inject.Inject;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.openbravo.base.session.OBPropertiesProvider;
import org.openbravo.model.ad.module.Module;

/**
 * This class generates other components called session dynamic resources. This kind of resources
 * are loaded before the javascript content used in the application and they are provided by those
 * classes extending the {@link SessionDynamicTemplateComponent} class.
 * <p>
 * When the whole generation takes at least the number of milliseconds set in the
 * {@value #SLOW_THRESHOLD_PROPERTY} Openbravo.properties property (default
 * {@value #DEFAULT_SLOW_THRESHOLD_MS}), a single WARN line is logged with the time spent in each
 * component (slowest first) and whether it is the first generation since the JVM started, e.g.
 * <code>ApplicationMenu=12000 ms, Labels=250 ms, UserInfo=60 ms</code>.
 */
public class SessionDynamicResourceComponent extends BaseComponent {

  private static final Logger log = LogManager.getLogger();

  static final String SLOW_THRESHOLD_PROPERTY = "session.dynamic.slow.threshold.ms";
  static final long DEFAULT_SLOW_THRESHOLD_MS = 5000;

  // true until the first generation since the JVM started has been reported
  // follow-up: Warm up session dynamic caches at startup
  private static final AtomicBoolean FIRST_GENERATION = new AtomicBoolean(true);

  @Inject
  @Any
  private Instance<SessionDynamicTemplateComponent> components;

  @Override
  public String generate() {
    StringBuilder result = new StringBuilder();
    Map<String, Long> timings = new LinkedHashMap<>();
    long start = System.nanoTime();
    for (SessionDynamicTemplateComponent component : getSortedComponentList()) {
      component.setParameters(getParameters());
      long t = System.nanoTime();
      result.append(component.generate());
      long componentMs = (System.nanoTime() - t) / 1_000_000;
      timings.put(component.getId(), componentMs);
      log.debug("Generation of session dynamic resource {} took {} ms", component.getId(),
          componentMs);
    }
    reportGeneration((System.nanoTime() - start) / 1_000_000, timings);
    return escapeInvalidJSCharacters(result.toString());
  }

  /**
   * Logs a WARN with the time spent in each component if the total generation time reaches the
   * configured threshold. The message contains no user, role, organization or client data.
   */
  void reportGeneration(long totalMs, Map<String, Long> timings) {
    boolean firstGeneration = FIRST_GENERATION.getAndSet(false);
    long threshold = getSlowGenerationThresholdMs();
    if (totalMs < threshold) {
      return;
    }
    String breakdown = timings.entrySet()
        .stream()
        .sorted(Map.Entry.<String, Long> comparingByValue().reversed())
        .map(e -> e.getKey() + "=" + e.getValue() + " ms")
        .collect(Collectors.joining(", "));
    log.warn("Session dynamic resources took {} ms (threshold {} ms, firstGeneration={}): {}",
        totalMs, threshold, firstGeneration, breakdown);
  }

  /**
   * Reads the slow generation threshold on every call so it can be changed at runtime. A missing,
   * non-numeric or negative value falls back to the default.
   */
  long getSlowGenerationThresholdMs() {
    String value = OBPropertiesProvider.getInstance()
        .getOpenbravoProperties()
        .getProperty(SLOW_THRESHOLD_PROPERTY);
    if (value == null) {
      return DEFAULT_SLOW_THRESHOLD_MS;
    }
    try {
      long threshold = Long.parseLong(value.trim());
      return threshold >= 0 ? threshold : DEFAULT_SLOW_THRESHOLD_MS;
    } catch (NumberFormatException e) {
      return DEFAULT_SLOW_THRESHOLD_MS;
    }
  }

  /** Test-only hook: marks the next report as the first generation of the JVM. */
  static void resetFirstGeneration() {
    FIRST_GENERATION.set(true);
  }

  @Override
  public Object getData() {
    return this;
  }

  @Override
  public String getETag() {
    // session dynamic resources are never cached
    return "" + System.currentTimeMillis();
  }

  public List<SessionDynamicTemplateComponent> getSortedComponentList() {
    List<SessionDynamicTemplateComponent> componentList = new ArrayList<>();
    final List<Module> modules = KernelUtils.getInstance().getModulesOrderedByDependency();
    for (Module module : modules) {
      for (SessionDynamicTemplateComponent component : components) {
        if (!component.getModule().getId().equals(module.getId())) {
          continue;
        }
        componentList.add(component);
      }
    }
    return componentList;
  }

  private String escapeInvalidJSCharacters(String js) {
    if (js == null) {
      return null;
    }

    // TODO: workaround for issue in current freemarker version, it should be removed once it gets
    // updated (see issue #36857)
    return js.replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
  }
}
