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
package org.openbravo.service.datasource;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.objenesis.ObjenesisStd;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.ModelProvider;
import org.openbravo.base.model.Property;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.datamodel.Column;
import org.openbravo.model.ad.datamodel.Table;
import org.openbravo.model.ad.ui.Tab;
import org.openbravo.service.json.JsonConstants;
import org.openbravo.service.json.RefusedQueryException;

/**
 * Tests the sort of an HQL-based table: a sort that is not an entity property goes into the HQL as
 * is, so it must be a plain sort expression unless it is the requested tab's own HQL order by
 * clause.
 *
 * @covers org.openbravo.service.datasource.HQLDataSourceService
 */
public class HQLDataSourceServiceTest {

  private static final String TABLE_ID = "TABLE";
  private static final String TAB_ID = "TAB";
  private static final String ADD_PAYMENT_ORDER_BY = "obSelected desc, paymentPriority, "
      + "expectedDate, coalesce(orderDocumentno, invoiceorderDocumentno)";
  private static final String ORDER_BY_PLACEHOLDER = "@orderByClause@";

  private MockedStatic<OBDal> dal;
  private MockedStatic<OBContext> context;
  private MockedStatic<ModelProvider> modelProvider;
  private Tab tab;
  private HQLDataSourceService service;

  /** Mocks the table, the tab and an entity with no property matching the sort. */
  @Before
  public void setUp() {
    dal = mockStatic(OBDal.class);
    context = mockStatic(OBContext.class);
    modelProvider = mockStatic(ModelProvider.class);
    OBDal obDal = mock(OBDal.class);
    Table table = mock(Table.class);
    tab = mock(Tab.class);
    ModelProvider provider = mock(ModelProvider.class);
    Entity entity = mock(Entity.class);
    dal.when(OBDal::getInstance).thenReturn(obDal);
    modelProvider.when(ModelProvider::getInstance).thenReturn(provider);
    when(obDal.get(Table.class, TABLE_ID)).thenReturn(table);
    when(obDal.get(Tab.class, TAB_ID)).thenReturn(tab);
    when(table.getId()).thenReturn(TABLE_ID);
    when(provider.getEntityByTableId(TABLE_ID)).thenReturn(entity);
    when(entity.getProperty(anyString(), eq(false))).thenReturn(null);
    service = new ObjenesisStd().newInstance(HQLDataSourceService.class);
  }

  /** Closes the static mocks. */
  @After
  public void tearDown() {
    modelProvider.close();
    context.close();
    dal.close();
  }

  /** Add Payment (Pick and Edit Lines) sends its tab clause, which holds a two-argument function. */
  @Test
  public void testTabOrderByClauseWithFunctionIsAccepted() throws Exception {
    when(tab.getHqlorderbyclause()).thenReturn(ADD_PAYMENT_ORDER_BY);
    assertEquals(" ORDER BY " + ADD_PAYMENT_ORDER_BY,
        sortByClause(orderByParameters(ADD_PAYMENT_ORDER_BY)));
  }

  /** Create Lines From Order sends a placeholder that its HQL transformer replaces later. */
  @Test
  public void testTabOrderByPlaceholderIsAccepted() throws Exception {
    when(tab.getHqlorderbyclause()).thenReturn(ORDER_BY_PLACEHOLDER);
    assertEquals(" ORDER BY " + ORDER_BY_PLACEHOLDER,
        sortByClause(orderByParameters(ORDER_BY_PLACEHOLDER)));
  }

  /** The same _orderBy is refused when it is not the requested tab's clause. */
  @Test
  public void testOrderByNotMatchingTheTabIsRefused() throws Exception {
    when(tab.getHqlorderbyclause()).thenReturn("documentNo");
    assertRefused(orderByParameters(ADD_PAYMENT_ORDER_BY));
    Map<String, String> noTab = orderByParameters(ORDER_BY_PLACEHOLDER);
    noTab.remove(JsonConstants.TAB_PARAMETER);
    assertRefused(noTab);
  }

  /** A client _sortBy is always validated, even when _orderBy carries the tab's clause. */
  @Test
  public void testSortByIsValidatedEvenWithTabOrderBy() throws Exception {
    when(tab.getHqlorderbyclause()).thenReturn(ADD_PAYMENT_ORDER_BY);
    Map<String, String> parameters = orderByParameters(ADD_PAYMENT_ORDER_BY);
    parameters.put(JsonConstants.SORTBY_PARAMETER, "pg_sleep(1)");
    assertRefused(parameters);
    parameters.put(JsonConstants.SORTBY_PARAMETER, "documentNo desc");
    assertEquals(" ORDER BY documentNo desc", sortByClause(parameters));
  }

  /** A non-property _distinct is validated even when _orderBy is the tab's own clause. */
  @Test
  public void testDistinctIsValidatedEvenWithTabOrderBy() throws Exception {
    when(tab.getHqlorderbyclause()).thenReturn(ADD_PAYMENT_ORDER_BY);
    Map<String, String> parameters = orderByParameters(ADD_PAYMENT_ORDER_BY);
    parameters.put(JsonConstants.DISTINCT_PARAMETER, "pg_sleep(1)");
    assertRefused(parameters);
  }

  /** The leading minus is stripped before validation, so a negated function is still refused. */
  @Test
  public void testNegatedFunctionSortIsRefused() throws Exception {
    Map<String, String> parameters = orderByParameters(null);
    parameters.remove(JsonConstants.ORDERBY_PARAMETER);
    parameters.put(JsonConstants.SORTBY_PARAMETER, "-pg_sleep(1)");
    assertRefused(parameters);
  }

  /** Every comma-separated term is validated: a valid first term does not let the second in. */
  @Test
  public void testSecondSortTermIsValidated() throws Exception {
    Map<String, String> parameters = orderByParameters(null);
    parameters.remove(JsonConstants.ORDERBY_PARAMETER);
    parameters.put(JsonConstants.SORTBY_PARAMETER, "documentNo");
    assertEquals(" ORDER BY documentNo", sortByClause(parameters));
    parameters.put(JsonConstants.SORTBY_PARAMETER, "documentNo,pg_sleep(1)");
    assertRefused(parameters);
  }

  /** A property-backed sort still resolves to the column alias, its identifier and the id. */
  @Test
  public void testPropertySortReturnsTheAliasForm() throws Exception {
    Entity entity = ModelProvider.getInstance().getEntityByTableId(TABLE_ID);
    Property property = mock(Property.class);
    Entity target = mock(Entity.class);
    Property identifier = mock(Property.class);
    Column column = mock(Column.class);
    Table table = OBDal.getInstance().get(Table.class, TABLE_ID);
    when(entity.getProperty("businessPartner", false)).thenReturn(property);
    when(property.getColumnId()).thenReturn("COLUMN");
    when(property.getTargetEntity()).thenReturn(target);
    when(target.getIdentifierProperties()).thenReturn(Collections.singletonList(identifier));
    when(identifier.getName()).thenReturn("name");
    when(OBDal.getInstance().get(Column.class, "COLUMN")).thenReturn(column);
    when(column.getEntityAlias()).thenReturn("bp");
    when(table.getEntityAlias()).thenReturn("e");

    Map<String, String> parameters = orderByParameters(null);
    parameters.remove(JsonConstants.ORDERBY_PARAMETER);
    parameters.put(JsonConstants.SORTBY_PARAMETER, "-businessPartner");
    assertEquals(" ORDER BY bp.name desc , e.id", sortByClause(parameters));
  }

  private static Map<String, String> orderByParameters(String orderBy) {
    Map<String, String> parameters = new HashMap<>();
    parameters.put("tableId", TABLE_ID);
    parameters.put(JsonConstants.TAB_PARAMETER, TAB_ID);
    parameters.put(JsonConstants.ORDERBY_PARAMETER, orderBy);
    return parameters;
  }

  private void assertRefused(Map<String, String> parameters) throws Exception {
    try {
      sortByClause(parameters);
      fail("expected the sort to be refused");
    } catch (InvocationTargetException e) {
      assertTrue(String.valueOf(e.getCause()), e.getCause() instanceof RefusedQueryException);
    }
  }

  private String sortByClause(Map<String, String> parameters) throws Exception {
    Method method = HQLDataSourceService.class.getDeclaredMethod("getSortByClause", Map.class,
        boolean.class);
    method.setAccessible(true);
    return (String) method.invoke(service, parameters, true);
  }
}
