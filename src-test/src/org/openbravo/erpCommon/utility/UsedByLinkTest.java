package org.openbravo.erpCommon.utility;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.hibernate.engine.spi.EntityKey;
import org.hibernate.stat.SessionStatistics;
import org.junit.Test;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.ModelProvider;
import org.openbravo.base.model.Property;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.dal.core.SessionHandler;
import org.openbravo.database.ConnectionProvider;
import org.openbravo.service.db.DalConnectionProvider;
import org.openbravo.model.ad.datamodel.Table;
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
    String bpId = firstBusinessPartnerWithOrder(cp);

    assertConsistent(cp, bpId, "", true);
    assertConsistent(cp, "-1", "", false);
    assertConsistent(cp, bpId, " AND 1=0", false);
    assertConsistent(cp, bpId, " AND EXISTS (SELECT 1 FROM C_BPARTNER WHERE "
        + "C_BPARTNER.C_BPARTNER_ID = C_ORDER.C_BPARTNER_ID)", true);
  }

  private void assertConsistent(ConnectionProvider cp, String keyId, String where,
      boolean expected) throws Exception {
    String count = UsedByLinkData.countLinks(cp, "C_ORDER", "C_BPARTNER_ID", keyId, where);
    String exists = UsedByLinkData.existsLinks(cp, "C_ORDER", "C_BPARTNER_ID", keyId, where);
    assertEquals("count>0 for " + where, expected, Integer.parseInt(count) > 0);
    assertEquals("exists for " + where, expected ? "Y" : "N", exists);
  }

  private String firstBusinessPartnerWithOrder(ConnectionProvider cp) throws Exception {
    OBContext.setAdminMode(true);
    try {
      Object id = OBDal.getInstance()
          .getSession()
          .createNativeQuery("select c_bpartner_id from c_order where c_bpartner_id is not null limit 1")
          .uniqueResult();
      return id == null ? "-1" : id.toString();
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
