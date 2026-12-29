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
package org.openbravo.service.json;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.codehaus.jettison.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.openbravo.base.provider.OBProvider;
import org.openbravo.base.weld.WeldUtils;
import org.openbravo.client.kernel.RequestContext;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.database.SessionInfo;
import org.openbravo.model.ad.ui.Tab;

/**
 * Unit tests for how {@link DefaultJsonDataService} relays the sort to its query service and
 * reports a refused query.
 *
 * @covers org.openbravo.service.json.DefaultJsonDataService
 */
public class DefaultJsonDataServiceTest {

  private static final String TAB_ID = "TAB";
  private static final String TAB_ORDER_BY = "accountingSchema.name, abs(debit) desc";
  private static final String REFUSED_SORT = "documentNo,pg_sleep(1)";

  private MockedStatic<OBDal> dal;
  private MockedStatic<OBContext> context;
  private MockedStatic<OBProvider> provider;
  private Tab tab;
  private DataEntityQueryService queryService;
  private DefaultJsonDataService service;

  /**
   * The class's static instance is looked up in Weld, which is not running here: initialize the
   * class once with that lookup stubbed.
   */
  @BeforeClass
  public static void initializeClassWithoutWeld() throws ClassNotFoundException {
    try (MockedStatic<WeldUtils> weld = mockStatic(WeldUtils.class)) {
      Class.forName(DefaultJsonDataService.class.getName(), true,
          DefaultJsonDataService.class.getClassLoader());
    }
  }

  /** Mocks the DAL, the tab and the query service the provider hands out. */
  @Before
  public void setUp() {
    dal = mockStatic(OBDal.class);
    context = mockStatic(OBContext.class);
    provider = mockStatic(OBProvider.class);
    OBDal obDal = mock(OBDal.class);
    OBProvider obProvider = mock(OBProvider.class);
    tab = mock(Tab.class);
    queryService = mock(DataEntityQueryService.class);
    dal.when(OBDal::getInstance).thenReturn(obDal);
    provider.when(OBProvider::getInstance).thenReturn(obProvider);
    when(obDal.get(Tab.class, TAB_ID)).thenReturn(tab);
    when(tab.getHqlorderbyclause()).thenReturn(TAB_ORDER_BY);
    when(obProvider.get(DataEntityQueryService.class)).thenReturn(queryService);
    service = new DefaultJsonDataService();
  }

  /** Closes the static mocks and clears the thread state the service sets. */
  @After
  public void tearDown() {
    provider.close();
    context.close();
    dal.close();
    SessionInfo.setQueryProfile(null);
    RequestContext.clear();
  }

  /** The tab's own HQL order by clause, relayed as _orderBy, is marked as AD configuration. */
  @Test
  public void testTabOrderByClauseIsRelayedToTheQueryService() {
    service.createSetQueryService(parameters(JsonConstants.ORDERBY_PARAMETER, TAB_ORDER_BY), true);
    verify(queryService).setTabOrderByClause(TAB_ORDER_BY);
    verify(queryService).setOrderBy(TAB_ORDER_BY + ",id");
  }

  /** An _orderBy that is not exactly the tab's clause is not marked. */
  @Test
  public void testMismatchingOrderByIsNotRelayed() {
    service.createSetQueryService(
        parameters(JsonConstants.ORDERBY_PARAMETER, TAB_ORDER_BY + ",pg_sleep(1)"), true);
    service.createSetQueryService(
        parameters(JsonConstants.ORDERBY_PARAMETER, TAB_ORDER_BY.replace(", ", ",")), true);
    verify(queryService, never()).setTabOrderByClause(anyString());
  }

  /** A client _sortBy is never marked, even equal to the tab's clause and next to its _orderBy. */
  @Test
  public void testSortByIsNeverRelayed() {
    Map<String, String> parameters = parameters(JsonConstants.SORTBY_PARAMETER, TAB_ORDER_BY);
    parameters.put(JsonConstants.ORDERBY_PARAMETER, TAB_ORDER_BY);
    service.createSetQueryService(parameters, true);
    verify(queryService, never()).setTabOrderByClause(anyString());
    verify(queryService).setOrderBy(TAB_ORDER_BY + ",id");
  }

  /**
   * A sort refused by the query builder comes back as the JSON error envelope, and its message does
   * not echo the refused text.
   */
  @Test
  public void testRefusedSortReturnsTheErrorEnvelope() throws Exception {
    doAnswer(inv -> {
      AdvancedQueryBuilder.validateSortExpression(inv.getArgument(0));
      return null;
    }).when(queryService).setOrderBy(anyString());
    DefaultJsonDataService fetching = new DefaultJsonDataService() {
      @Override
      protected String doPreAction(Map<String, String> parameters, String content,
          DataSourceAction action) {
        return "";
      }
    };

    String result = fetching
        .fetch(parameters(JsonConstants.SORTBY_PARAMETER, REFUSED_SORT));

    JSONObject response = new JSONObject(result).getJSONObject(JsonConstants.RESPONSE_RESPONSE);
    assertEquals(JsonConstants.RPCREQUEST_STATUS_FAILURE,
        response.getInt(JsonConstants.RESPONSE_STATUS));
    assertEquals(0, response.getInt(JsonConstants.RESPONSE_TOTALROWS));
    String message = response.getJSONObject(JsonConstants.RESPONSE_ERROR).getString("message");
    assertEquals("Refused sort: unsupported sort expression", message);
    assertFalse(message, message.contains("pg_sleep"));
  }

  private static Map<String, String> parameters(String sortParameter, String sort) {
    Map<String, String> parameters = new HashMap<>();
    parameters.put(JsonConstants.ENTITYNAME, "AccountingFact");
    parameters.put(JsonConstants.TAB_PARAMETER, TAB_ID);
    parameters.put(JsonConstants.STARTROW_PARAMETER, "0");
    parameters.put(JsonConstants.ENDROW_PARAMETER, "75");
    parameters.put(sortParameter, sort);
    return parameters;
  }
}
