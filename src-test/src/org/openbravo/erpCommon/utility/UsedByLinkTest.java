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
package org.openbravo.erpCommon.utility;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javax.servlet.ServletException;

import org.hibernate.engine.spi.EntityKey;
import org.hibernate.stat.SessionStatistics;
import org.junit.Test;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.ModelProvider;
import org.openbravo.base.model.Property;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.core.SessionHandler;
import org.openbravo.dal.service.OBDal;
import org.openbravo.database.ConnectionProvider;
import org.openbravo.model.ad.datamodel.Table;
import org.openbravo.model.common.order.Order;
import org.openbravo.service.db.DalConnectionProvider;
import org.openbravo.test.base.OBBaseTest;

/**
 * Tests for the optimized queries of {@link UsedByLink}: in-memory filtering in
 * getLinkedTables and existsLinks vs countLinks.
 */
public class UsedByLinkTest extends OBBaseTest {

  private static final String BPARTNER_TABLE_ID = "291";
  private static final String[] TABLE_IDS = { BPARTNER_TABLE_ID, "208", "155", "259" };

  /** The in-memory flags are equivalent to the dataOriginType of the table. */
  @Test
  public void entityFlagsMatchDataOriginType() {
    OBContext.setAdminMode(true);
    try {
      for (Entity entity : ModelProvider.getInstance().getModel()) {
        if (entity.isVirtualEntity()) {
          continue;
        }
        Table t = OBDal.getInstance().get(Table.class, entity.getTableId());
        boolean legacyIsTable = "TABLE".equalsIgnoreCase(t.getDataOriginType());
        boolean inMemoryIsTable = !entity.isDataSourceBased() && !entity.isHQLBased();
        assertEquals("Entity " + entity.getName(), legacyIsTable, inMemoryIsTable);
      }
    } finally {
      OBContext.restorePreviousMode();
    }
  }

  /** getLinkedTables returns the same columns as the previous implementation. */
  @Test
  public void getLinkedTablesEquivalentToLegacy() {
    OBContext.setAdminMode(true);
    try {
      for (String tableId : TABLE_IDS) {
        List<String> expected = legacyLinkedColumns(tableId);
        List<String> actual = new ArrayList<>();
        for (UsedByLink.LinkedTable lt : new UsedByLink().getLinkedTables(tableId)) {
          actual.add(lt.getColumnId());
        }
        assertEquals("Table " + tableId, expected, actual);
      }
    } finally {
      OBContext.restorePreviousMode();
    }
  }

  /** getLinkedTables must not load one AD_Table per entity. */
  @Test
  public void getLinkedTablesDoesNotLoadTablePerEntity() {
    OBContext.setAdminMode(true);
    try {
      OBDal.getInstance().getSession().clear();
      new UsedByLink().getLinkedTables(BPARTNER_TABLE_ID);
      SessionStatistics stats = SessionHandler.getInstance().getSession().getStatistics();
      int loaded = 0;
      @SuppressWarnings("unchecked")
      Set<EntityKey> keys = stats.getEntityKeys();
      for (EntityKey k : keys) {
        if (Table.ENTITY_NAME.equals(k.getEntityName())) {
          loaded++;
        }
      }
      assertTrue("Too many AD_Table objects loaded: " + loaded, loaded <= 1);
    } finally {
      OBContext.restorePreviousMode();
    }
  }

  /** existsLinks gives the same answer as countLinks > 0. */
  @Test
  public void existsLinksMatchesCountLinks() throws Exception {
    ConnectionProvider cp = new DalConnectionProvider(false);
    String bpId = firstBusinessPartnerWithOrder();

    assertConsistent(cp, bpId, "", true);
    assertConsistent(cp, "-1", "", false);
    assertConsistent(cp, bpId, " AND 1=0", false);
    assertConsistent(cp, bpId, " AND EXISTS (SELECT 1 FROM C_BPARTNER WHERE "
        + "C_BPARTNER.C_BPARTNER_ID = C_ORDER.C_BPARTNER_ID)", true);
  }

  private void assertConsistent(ConnectionProvider cp, String keyId, String where,
      boolean expected) throws ServletException {
    String count = UsedByLinkData.countLinks(cp, "C_ORDER", "C_BPARTNER_ID", keyId, where);
    String exists = UsedByLinkData.existsLinks(cp, "C_ORDER", "C_BPARTNER_ID", keyId, where);
    assertEquals("count>0 for " + where, expected, Integer.parseInt(count) > 0);
    assertEquals("exists for " + where, expected ? "Y" : "N", exists);
  }

  private String firstBusinessPartnerWithOrder() {
    OBContext.setAdminMode(true);
    try {
      Order order = (Order) OBDal.getInstance()
          .createCriteria(Order.class)
          .setMaxResults(1)
          .uniqueResult();
      assumeTrue("No sales/purchase order available in the test database", order != null);
      return order.getBusinessPartner().getId();
    } finally {
      OBContext.restorePreviousMode();
    }
  }

  /** Copy of the previous getLinkedTables algorithm. */
  private List<String> legacyLinkedColumns(String tableId) {
    Table table = OBDal.getInstance().get(Table.class, tableId);
    String tableName = table.getDBTableName();
    List<String> result = new ArrayList<>();
    for (Entity entity : ModelProvider.getInstance().getModel()) {
      if (entity.isVirtualEntity()) {
        continue;
      }
      Table linked = OBDal.getInstance().get(Table.class, entity.getTableId());
      if (!"TABLE".equalsIgnoreCase(linked.getDataOriginType())) {
        continue;
      }
      for (Property property : entity.getProperties()) {
        if (!property.isOneToMany() && property.getColumnName() != null
            && property.getTargetEntity() != null
            && property.getTargetEntity().getTableName().equalsIgnoreCase(tableName)
            && !property.isComputedColumn()) {
          result.add(property.getColumnId());
        }
      }
    }
    return result;
  }
}
