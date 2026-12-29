/*
 * *************************************************************************
 * The contents of this file are subject to the Etendo License
 * (the "License"), you may not use this file except in compliance with
 * the License.
 * You may obtain a copy of the License at
 * https://github.com/etendosoftware/etendo_core/blob/main/legal/Etendo_license.txt
 * Software distributed under the License is distributed on an
 * "AS IS" basis, WITHOUT WARRANTY OF ANY KIND, either express or
 * implied. See the License for the specific language governing rights
 * and limitations under the License.
 * All portions are Copyright (C) 2026 FUTIT SERVICES, S.L
 * All Rights Reserved.
 * Contributor(s): Futit Services S.L.
 * *************************************************************************
 */
package org.openbravo.test.accounting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;

import org.hibernate.criterion.Restrictions;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openbravo.base.provider.OBProvider;
import org.openbravo.base.secureApp.VariablesSecureApp;
import org.openbravo.base.structure.BaseOBObject;
import org.openbravo.dal.core.DalUtil;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.core.TriggerHandler;
import org.openbravo.dal.service.OBCriteria;
import org.openbravo.dal.service.OBDal;
import org.openbravo.erpCommon.ad_forms.AcctServer;
import org.openbravo.model.common.currency.Currency;
import org.openbravo.model.common.enterprise.Organization;
import org.openbravo.model.common.plm.Product;
import org.openbravo.model.materialmgmt.cost.Costing;
import org.openbravo.model.materialmgmt.transaction.ShipmentInOut;
import org.openbravo.model.materialmgmt.transaction.ShipmentInOutLine;
import org.openbravo.service.db.DalConnectionProvider;
import org.openbravo.test.base.OBBaseTest;

/**
 * Posting of shipments and stock movements under the System context used by the background
 * accounting process, whose readable clients do not include the tenant. Everything is rolled back.
 *
 * @covers org.openbravo.erpCommon.ad_forms.DocInOut
 * @covers org.openbravo.erpCommon.ad_forms.DocMovement
 * @covers org.openbravo.erpCommon.ad_forms.AcctServer
 * @covers org.openbravo.costing.CostingUtils
 */
public class DocInOutConfirmationTest extends OBBaseTest {

  private static final String CLIENT_ID = "4028E6C72959682B01295A070852010D";
  private static final String ORG_ID = "357947E87C284935AD1D783CF6F099A1";
  private static final String OTHER_ORG_ID = "5EFF95EB540740A3B10510D9814EFAD5";
  private static final String ROLE_ID = "4028E6C72959682B01295A071429011E";
  private static final String USER_ID = "100";

  private static final String SHIPMENT_TEMPLATE_ID = "8BEAC8CAFFCE444FA15D0170F897B641";
  private static final String SERVICE_PRODUCT_ID = "4028E6C72959682B01295ADC195D021E";
  private static final String MOVEMENT_ID = "366B4B3EA3C041798D8D90A21BE5C192";

  private static final String SHIPMENT_TABLE_ID = "319";
  private static final String MOVEMENT_TABLE_ID = "323";

  private static final Date LONG_AGO = new GregorianCalendar(2000, Calendar.JANUARY, 1).getTime();
  private static final Date EXPIRED = new GregorianCalendar(2001, Calendar.JANUARY, 1).getTime();
  private static final Date FAR_AHEAD = new GregorianCalendar(9999, Calendar.DECEMBER, 31)
      .getTime();

  @Before
  public void useSampleClient() {
    setTenantContext();
  }

  /** Nothing may reach the database. */
  @After
  public void rollBack() {
    try {
      if (TriggerHandler.getInstance().isDisabled()) {
        TriggerHandler.getInstance().enable();
      }
    } finally {
      OBDal.getInstance().rollbackAndClose();
      setTenantContext();
    }
  }

  @Test
  public void validCostConfirmsInSystemContext() throws Exception {
    String shipmentId = createShipmentWithCost();
    setSystemContext();

    assertTrue(confirm(shipmentId).confirmed);
  }

  @Test
  public void validCostConfirmsInTenantContext() throws Exception {
    String shipmentId = createShipmentWithCost();

    assertTrue(confirm(shipmentId).confirmed);
  }

  @Test
  public void missingCostIsReportedAsInvalidCost() throws Exception {
    String shipmentId = createShipment(false);
    setSystemContext();

    assertRejected(AcctServer.STATUS_InvalidCost, confirm(shipmentId));
  }

  @Test
  public void purchaseOrderPriceWithoutOrderLineIsReportedAsNoRelatedPO() throws Exception {
    String shipmentId = createShipment(true);
    setSystemContext();

    assertRejected(AcctServer.STATUS_NoRelatedPO, confirm(shipmentId));
  }

  @Test
  public void expiredCostIsReportedAsInvalidCost() throws Exception {
    String shipmentId = createShipment(false);
    addCost(shipmentId, ORG_ID, EXPIRED, null);
    setSystemContext();

    assertRejected(AcctServer.STATUS_InvalidCost, confirm(shipmentId));
  }

  @Test
  public void costOfAnotherOrganizationIsReportedAsInvalidCost() throws Exception {
    String shipmentId = createShipment(false);
    addCost(shipmentId, OTHER_ORG_ID, FAR_AHEAD, null);
    setSystemContext();

    assertRejected(AcctServer.STATUS_InvalidCost, confirm(shipmentId));
  }

  @Test
  public void costWithoutConversionRateSavesErrorInTenantContext() throws Exception {
    assertUnconvertibleCostSavesError(false);
  }

  @Test
  public void costWithoutConversionRateSavesErrorInSystemContext() throws Exception {
    assertUnconvertibleCostSavesError(true);
  }

  @Test
  public void movementPostsTheSameEntryInSystemAndTenantContext() throws Exception {
    prepareMovement(false);
    post(MOVEMENT_TABLE_ID, MOVEMENT_ID, false);
    assertEquals(AcctServer.STATUS_Posted, postedStatusOfMovement());
    List<String> tenantEntry = accountingEntry(MOVEMENT_ID);
    assertFalse("Tenant posting created no entry", tenantEntry.isEmpty());
    OBDal.getInstance().rollbackAndClose();

    setTenantContext();
    prepareMovement(false);
    post(MOVEMENT_TABLE_ID, MOVEMENT_ID, true);

    assertEquals(AcctServer.STATUS_Posted, postedStatusOfMovement());
    assertEquals(tenantEntry, accountingEntry(MOVEMENT_ID));
  }

  @Test
  public void movementWithPendingCostIsNotCalculatedInSystemContext() throws Exception {
    prepareMovement(true);
    post(MOVEMENT_TABLE_ID, MOVEMENT_ID, true);

    assertEquals(AcctServer.STATUS_NotCalculatedCost, postedStatusOfMovement());
  }

  /** DocInOut returns false with no status when its query fails with a ServletException. */
  @Test
  public void rejectionWithoutStatusSavesErrorAndUnlocksTheDocument() throws Exception {
    String shipmentId = createShipment(false);
    setSystemContext();
    AcctServer server = spy(newServer(SHIPMENT_TABLE_ID));
    doReturn(false).when(server).getDocumentConfirmation(any(), anyString());

    post(server, shipmentId);

    assertSavedAsError(shipmentId);
  }

  private void assertUnconvertibleCostSavesError(boolean systemContext) throws Exception {
    String shipmentId = createShipment(false);
    addCost(shipmentId, ORG_ID, FAR_AHEAD, "JPY");
    post(SHIPMENT_TABLE_ID, shipmentId, systemContext);

    assertSavedAsError(shipmentId);
  }

  private void assertSavedAsError(String shipmentId) throws SQLException {
    assertEquals("posted, processing", List.of(AcctServer.STATUS_Error + "|N"),
        query("SELECT posted, processing FROM m_inout WHERE m_inout_id = ?", shipmentId));
  }

  private static void assertRejected(String expectedStatus, Confirmation confirmation) {
    assertFalse(confirmation.confirmed);
    assertEquals(expectedStatus, confirmation.status);
  }

  private void setTenantContext() {
    OBContext.setOBContext(USER_ID, ROLE_ID, CLIENT_ID, ORG_ID);
  }

  /** Context of the background accounting process: readable clients are just "0". */
  private void setSystemContext() {
    OBContext.setOBContext(USER_ID, "0", "0", "0");
  }

  private static final class Confirmation {
    private boolean confirmed;
    private String status;
  }

  private Confirmation confirm(String shipmentId) throws Exception {
    AcctServer server = newServer(SHIPMENT_TABLE_ID);
    server.Record_ID = shipmentId;
    Confirmation result = new Confirmation();
    result.confirmed = server.getDocumentConfirmation(new DalConnectionProvider(false), shipmentId);
    result.status = server.getStatus();
    return result;
  }

  /** Posts as the scheduled batch does: a new AcctServer that is not flagged as background. */
  private void post(String tableId, String recordId, boolean systemContext) throws Exception {
    if (systemContext) {
      setSystemContext();
    }
    post(newServer(tableId), recordId);
  }

  private static AcctServer newServer(String tableId) throws Exception {
    return AcctServer.get(tableId, CLIENT_ID, "0", new DalConnectionProvider(false));
  }

  private static void post(AcctServer server, String recordId) throws Exception {
    server.post(recordId, false, new VariablesSecureApp(USER_ID, CLIENT_ID, "0"),
        new DalConnectionProvider(false), OBDal.getInstance().getConnection(false));
    OBDal.getInstance().flush();
  }

  private String createShipmentWithCost() throws SQLException {
    String shipmentId = createShipment(false);
    addCost(shipmentId, ORG_ID, FAR_AHEAD, null);
    return shipmentId;
  }

  /**
   * Draft-for-accounting copy of a completed shipment with a single line of a new service product:
   * no material transaction and no cost.
   */
  private String createShipment(boolean bookUsingPurchaseOrderPrice) throws SQLException {
    TriggerHandler.getInstance().disable();
    try {
      Product product = copy(OBDal.getInstance().get(Product.class, SERVICE_PRODUCT_ID));
      product.setSearchKey("rolled-back-service");
      product.setName("rolled-back-service");
      product.setBookUsingPurchaseOrderPrice(bookUsingPurchaseOrderPrice);
      OBDal.getInstance().save(product);

      ShipmentInOut template = OBDal.getInstance()
          .get(ShipmentInOut.class, SHIPMENT_TEMPLATE_ID);
      ShipmentInOut shipment = copy(template);
      shipment.setDocumentNo("rolled-back");
      shipment.setPosted(AcctServer.STATUS_NotPosted);
      shipment.setProcessNow(false);
      shipment.setMaterialMgmtShipmentInOutLineList(new ArrayList<>());
      OBDal.getInstance().save(shipment);

      ShipmentInOutLine line = copy(template.getMaterialMgmtShipmentInOutLineList().get(0));
      line.setShipmentReceipt(shipment);
      line.setSalesOrderLine(null);
      line.setProduct(product);
      line.setUOM(product.getUOM());
      line.setAttributeSetValue(null);
      line.setMaterialMgmtMaterialTransactionList(new ArrayList<>());
      OBDal.getInstance().save(line);

      enableAccounting(SHIPMENT_TABLE_ID);
      OBDal.getInstance().flush();
      return shipment.getId();
    } finally {
      TriggerHandler.getInstance().enable();
      // Objects cached by the tenant context would bypass the filters under test.
      OBDal.getInstance().getSession().clear();
    }
  }

  @SuppressWarnings("unchecked")
  private static <T extends BaseOBObject> T copy(T template) {
    T copy = (T) DalUtil.copy(template, false);
    copy.setId(null);
    copy.setNewOBObject(true);
    return copy;
  }

  /** Standard cost for the shipment's product; null isoCode means the organization's currency. */
  private void addCost(String shipmentId, String orgId, Date endingDate, String isoCode) {
    Product product = OBDal.getInstance()
        .get(ShipmentInOut.class, shipmentId)
        .getMaterialMgmtShipmentInOutLineList()
        .get(0)
        .getProduct();
    Organization org = OBDal.getInstance().get(Organization.class, orgId);
    Costing cost = OBProvider.getInstance().get(Costing.class);
    cost.setClient(product.getClient());
    cost.setOrganization(org);
    cost.setProduct(product);
    cost.setStartingDate(LONG_AGO);
    cost.setEndingDate(endingDate);
    cost.setCostType("STA");
    cost.setCost(BigDecimal.TEN);
    cost.setManual(true);
    cost.setPermanent(true);
    if (isoCode != null) {
      cost.setCurrency(currency(isoCode));
    } else {
      cost.setCurrency(org.getCurrency() != null ? org.getCurrency()
          : product.getClient().getCurrency());
    }
    TriggerHandler.getInstance().disable();
    try {
      OBDal.getInstance().save(cost);
      OBDal.getInstance().flush();
    } finally {
      TriggerHandler.getInstance().enable();
      OBDal.getInstance().getSession().clear();
    }
  }

  private static Currency currency(String isoCode) {
    OBCriteria<Currency> criteria = OBDal.getInstance().createCriteria(Currency.class);
    criteria.add(Restrictions.eq(Currency.PROPERTY_ISOCODE, isoCode));
    return (Currency) criteria.uniqueResult();
  }

  private void prepareMovement(boolean pendingCost) throws SQLException {
    TriggerHandler.getInstance().disable();
    try {
      update("UPDATE m_movement SET posted = 'N', processing = 'N' WHERE m_movement_id = ?",
          MOVEMENT_ID);
      if (pendingCost) {
        update("UPDATE m_transaction SET iscostcalculated = 'N', transactioncost = NULL "
            + "WHERE m_movementline_id IN "
            + "(SELECT m_movementline_id FROM m_movementline WHERE m_movement_id = ?)",
            MOVEMENT_ID);
      }
      enableAccounting(MOVEMENT_TABLE_ID);
    } finally {
      TriggerHandler.getInstance().enable();
      OBDal.getInstance().getSession().clear();
    }
  }

  /** The sample client ships with accounting disabled for these tables. */
  private void enableAccounting(String tableId) throws SQLException {
    update("UPDATE c_acctschema_table SET isactive = 'Y' WHERE ad_table_id = ? "
        + "AND ad_client_id = '" + CLIENT_ID + "'", tableId);
  }

  private String postedStatusOfMovement() throws SQLException {
    return query("SELECT posted FROM m_movement WHERE m_movement_id = ?", MOVEMENT_ID).get(0);
  }

  private List<String> accountingEntry(String recordId) throws SQLException {
    return query("SELECT c_acctschema_id, account_id, m_product_id, sum(amtacctdr), "
        + "sum(amtacctcr) FROM fact_acct WHERE record_id = ? GROUP BY 1, 2, 3 ORDER BY 1, 2, 3",
        recordId);
  }

  private static void update(String sql, String parameter) throws SQLException {
    try (PreparedStatement statement = OBDal.getInstance()
        .getConnection(false)
        .prepareStatement(sql)) {
      statement.setString(1, parameter);
      statement.executeUpdate();
    }
  }

  private static List<String> query(String sql, String parameter) throws SQLException {
    try (PreparedStatement statement = OBDal.getInstance()
        .getConnection(false)
        .prepareStatement(sql)) {
      statement.setString(1, parameter);
      try (ResultSet result = statement.executeQuery()) {
        List<String> rows = new ArrayList<>();
        int columns = result.getMetaData().getColumnCount();
        while (result.next()) {
          List<String> row = new ArrayList<>();
          for (int i = 1; i <= columns; i++) {
            row.add(result.getString(i));
          }
          rows.add(String.join("|", row));
        }
        return rows;
      }
    }
  }
}
