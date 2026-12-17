/*
 *************************************************************************
 * The contents of this file are subject to the Etendo License
 * (the "License"), you may not use this file except in compliance with
 * the License.
 * You may obtain a copy of the License at
 * https://github.com/etendosoftware/etendo_core/blob/main/legal/Etendo_license.txt
 * Software distributed under the License is distributed on an
 * "AS IS" basis, WITHOUT WARRANTY OF ANY KIND, either express or
 * implied. See the License for the specific language governing rights
 * and limitations under the License.
 * All portions are Copyright (C) 2021-2026 FUTIT SERVICES, S.L
 * All Rights Reserved.
 * Contributor(s): Futit Services S.L.
 *************************************************************************
 */
package org.openbravo.userinterface.selector;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.objenesis.ObjenesisStd;
import org.openbravo.base.exception.OBException;
import org.openbravo.service.json.AdvancedQueryBuilder;

/**
 * Tests that the exists criterion of a custom query selector accepts only the characteristics
 * template and binds its values as parameters instead of quoting them into the query.
 *
 * @covers org.openbravo.userinterface.selector.CustomQuerySelectorDatasource
 */
public class CustomQuerySelectorDatasourceTest {

  private static final String CHARACTERISTICS_EXISTS = "exists (from ProductCharacteristicValue v"
      + " where e.product = v.product and v.characteristicValue.id in ($value))";

  private CustomQuerySelectorDatasource instance;

  /** Sets up the instance without running its constructor. */
  @Before
  public void setUp() {
    instance = new ObjenesisStd().newInstance(CustomQuerySelectorDatasource.class);
  }

  /** The values of an exists criterion become typed parameters, never quoted literals. */
  @Test
  public void testExistsValuesAreBoundAsParameters() throws Exception {
    String quoteBreakout = "x') or (1=1) or ('";
    HashMap<String, String[]> criteria = invokeGetCriteria(
        new JSONArray().put(existsCriterion(CHARACTERISTICS_EXISTS, "A1", quoteBreakout)));
    String[] operatorValue = criteria.get("product");
    assertEquals(AdvancedQueryBuilder.EXISTS_QUERY_KEY, operatorValue[0]);

    List<Object> typedParameters = new ArrayList<>();
    String clause = invokeGetExistsWhereClause(operatorValue, typedParameters);

    assertFalse(clause.contains(quoteBreakout));
    assertFalse(clause.contains("$value"));
    assertTrue(clause.contains("in (:"));
    assertEquals(Arrays.asList("A1", quoteBreakout), typedParameters);
  }

  /** Two exists criteria on the same field are joined with and, each with its own parameters. */
  @Test
  public void testTwoExistsCriteriaOnSameField() throws Exception {
    HashMap<String, String[]> criteria = invokeGetCriteria(
        new JSONArray().put(existsCriterion(CHARACTERISTICS_EXISTS, "A1"))
            .put(existsCriterion(CHARACTERISTICS_EXISTS, "B1", "B2")));
    List<Object> typedParameters = new ArrayList<>();
    String clause = invokeGetExistsWhereClause(criteria.get("product"), typedParameters);
    assertTrue(clause.contains(") and exists ("));
    assertEquals(Arrays.asList("A1", "B1", "B2"), typedParameters);
  }

  /** An exists query that is not the characteristics template is refused. */
  @Test
  public void testExistsQueryBreakoutIsRefused() throws Exception {
    JSONArray criteria = new JSONArray()
        .put(existsCriterion("exists (from Order o where 1=1) or (1=1)", "A1"));
    InvocationTargetException e = expectThrows(InvocationTargetException.class,
        () -> invokeGetCriteria(criteria));
    assertTrue(e.getCause() instanceof OBException);
  }

  /** Stored exists values that are not a JSON array fail with a clear OBException. */
  @Test
  public void testMalformedExistsValuesAreRefused() {
    String[] operatorValue = { AdvancedQueryBuilder.EXISTS_QUERY_KEY, CHARACTERISTICS_EXISTS,
        "not-json" };
    InvocationTargetException e = expectThrows(InvocationTargetException.class,
        () -> invokeGetExistsWhereClause(operatorValue, new ArrayList<>()));
    assertTrue(String.valueOf(e.getCause()), e.getCause() instanceof OBException);
    assertEquals("Invalid exists criterion values", e.getCause().getMessage());
  }

  private static JSONObject existsCriterion(String query, String... values) throws Exception {
    JSONObject criterion = new JSONObject();
    criterion.put("operator", AdvancedQueryBuilder.OPERATOR_EXISTS);
    criterion.put("fieldName", "product");
    criterion.put(AdvancedQueryBuilder.EXISTS_QUERY_KEY, query);
    criterion.put("value", new JSONArray(Arrays.asList(values)));
    return criterion;
  }

  @SuppressWarnings("unchecked")
  private HashMap<String, String[]> invokeGetCriteria(JSONArray criteria) throws Exception {
    Method method = CustomQuerySelectorDatasource.class.getDeclaredMethod("getCriteria",
        JSONArray.class);
    method.setAccessible(true);
    return (HashMap<String, String[]>) method.invoke(instance, criteria);
  }

  private String invokeGetExistsWhereClause(String[] operatorValue, List<Object> typedParameters)
      throws Exception {
    Method method = CustomQuerySelectorDatasource.class.getDeclaredMethod("getExistsWhereClause",
        String[].class, List.class);
    method.setAccessible(true);
    return (String) method.invoke(instance, operatorValue, typedParameters);
  }

  /** A call that may throw; stands in for JUnit 4.13's ThrowingRunnable (core runs JUnit 4.12). */
  @FunctionalInterface
  private interface ThrowingCall {
    void run() throws Throwable;
  }

  /** JUnit 4.12-compatible assertThrows: returns the expected throwable or fails. */
  private static <T extends Throwable> T expectThrows(Class<T> expected, ThrowingCall call) {
    return expectThrows(null, expected, call);
  }

  /** JUnit 4.12-compatible assertThrows with a failure message prefix. */
  private static <T extends Throwable> T expectThrows(String message, Class<T> expected,
      ThrowingCall call) {
    String prefix = message == null ? "" : message + ": ";
    try {
      call.run();
    } catch (Throwable actual) {
      if (expected.isInstance(actual)) {
        return expected.cast(actual);
      }
      throw new AssertionError(prefix + "unexpected exception type thrown; expected "
          + expected.getSimpleName() + " but was " + actual.getClass().getSimpleName(), actual);
    }
    throw new AssertionError(
        prefix + "expected " + expected.getSimpleName() + " to be thrown, but nothing was thrown");
  }
}
