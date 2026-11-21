package org.openbravo.test.preference;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

import java.math.BigDecimal;
import java.util.Date;

import org.hibernate.criterion.Restrictions;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openbravo.advpaymentmngt.test.TestUtility;
import org.openbravo.base.provider.OBProvider;
import org.openbravo.base.weld.test.WeldBaseTest;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBCriteria;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.domain.Preference;
import org.openbravo.model.ad.system.Client;
import org.openbravo.model.common.businesspartner.BusinessPartner;
import org.openbravo.model.common.businesspartner.Location;
import org.openbravo.model.common.currency.Currency;
import org.openbravo.model.common.enterprise.DocumentType;
import org.openbravo.model.common.enterprise.Organization;
import org.openbravo.model.common.enterprise.Warehouse;
import org.openbravo.model.common.invoice.Invoice;
import org.openbravo.model.common.order.Order;
import org.openbravo.model.common.plm.Product;
import org.openbravo.model.financialmgmt.payment.FIN_PaymentMethod;
import org.openbravo.model.financialmgmt.payment.PaymentTerm;
import org.openbravo.model.financialmgmt.tax.TaxRate;
import org.openbravo.model.pricing.pricelist.PriceList;

/**
 * Tests the extension point that lets a module allow changing the price list (and currency on
 * orders) of a draft document that already has lines, through the system-level preference
 * AllowPriceListChangeWithLines. Without the preference the original Core restrictions apply.
 * Each test runs in its own transaction that is rolled back, so no document or preference is left.
 */
public class PriceListChangeWithLinesPreferenceTest extends WeldBaseTest {

  private static final String PROPERTY = "AllowPriceListChangeWithLines";
  private static final String PRICELIST_ID = "8366EAF1EDF442A98377D74A199084A8"; // General Sales
  private static final String BPARTNER_ID = "2C4C71BC828B47A0AF2A79855FD3BA7A"; // Sleep Well Hotels
  private static final String OTHER_BPARTNER_ID = "A6750F0D15334FB890C254369AC750A8";
  private static final String PAYMENT_TERM_ID = "66BA1164A7394344BB9CD1A6ECEED05D"; // 30 days
  private static final String PRODUCT_ID = "34560A057833457D962F7A573F76F5BB"; // Ale Beer
  private static final String TAXRATE_ID = "3CCDACCCF02C4D209174159A8AF43127"; // NY Sales Tax
  private static final String INVOICE_DOCTYPE_ID = "61D7AC2360F0417C80237B5D2131BACD"; // AR Invoice
  private static final String ORDER_DOCTYPE_ID = "466AF4B0136A4A3F9F84129711DA8BD3"; // Standard Order
  private static final String PAYMENT_METHOD_ID = "1ECC7ADB9EA2442FA4E4DA566AFD806D"; // Cash
  private static final String WAREHOUSE_ID = "4028E6C72959682B01295ECFE2E20270"; // Main Warehouse
  private static final String USD_ID = "100";
  private static final String EUR_ID = "102";
  private static final String ERROR_20502 = "20502";
  private static final String ERROR_20501 = "20501";

  @Before
  public void setUpTest() throws Exception {
    super.setUp();
    TestUtility.setTestContext();
  }

  @After
  public void rollback() {
    OBDal.getInstance().rollbackAndClose();
  }

  @Test
  public void invoicePriceListChangeBlockedWithoutPreference() throws Exception {
    Invoice invoice = createInvoice();
    assertBlocked(() -> changePriceList(invoice), ERROR_20502);
  }

  @Test
  public void invoicePriceListChangeAllowedWithPreference() throws Exception {
    savePreference("Y");
    Invoice invoice = createInvoice();
    changePriceList(invoice);
  }

  @Test
  public void invoiceBusinessPartnerChangeStillBlockedWithPreference() throws Exception {
    savePreference("Y");
    Invoice invoice = createInvoice();
    assertBlocked(() -> {
      invoice.setBusinessPartner(OBDal.getInstance().get(BusinessPartner.class, OTHER_BPARTNER_ID));
      OBDal.getInstance().flush();
    }, ERROR_20502);
  }

  @Test
  public void processedInvoicePriceListChangeStillBlockedWithPreference() throws Exception {
    savePreference("Y");
    Invoice invoice = createInvoice();
    invoice.setProcessed(true);
    OBDal.getInstance().flush();
    assertBlocked(() -> changePriceList(invoice), ERROR_20501);
  }

  @Test
  public void invoicePriceListChangeBlockedWithConflictingPreference() throws Exception {
    savePreference("Y");
    savePreference("N"); // second record, same visibility, different value: a conflict
    Invoice invoice = createInvoice();
    assertBlocked(() -> changePriceList(invoice), ERROR_20502);
  }

  @Test
  public void orderPriceListAndCurrencyChangeBlockedWithoutPreference() throws Exception {
    Order order = createOrder();
    assertBlocked(() -> changePriceListAndCurrency(order), ERROR_20502);
  }

  @Test
  public void orderPriceListAndCurrencyChangeAllowedWithPreference() throws Exception {
    savePreference("Y");
    Order order = createOrder();
    changePriceListAndCurrency(order);
  }

  @Test
  public void orderCurrencyOnlyChangeBlockedWithoutPreference() throws Exception {
    Order order = createOrder();
    assertBlocked(() -> changeCurrencyOnly(order), ERROR_20502);
  }

  @Test
  public void orderCurrencyOnlyChangeAllowedWithPreference() throws Exception {
    savePreference("Y");
    Order order = createOrder();
    changeCurrencyOnly(order);
  }

  @Test
  public void orderBusinessPartnerChangeStillBlockedWithPreference() throws Exception {
    savePreference("Y");
    Order order = createOrder();
    assertBlocked(() -> {
      order.setBusinessPartner(OBDal.getInstance().get(BusinessPartner.class, OTHER_BPARTNER_ID));
      OBDal.getInstance().flush();
    }, ERROR_20502);
  }

  @Test
  public void orderPriceListChangeBlockedWithConflictingPreference() throws Exception {
    savePreference("Y");
    savePreference("N"); // second record, same visibility, different value: a conflict
    Order order = createOrder();
    assertBlocked(() -> changePriceListAndCurrency(order), ERROR_20502);
  }

  /** Builds the record a module ships: client 0 / org 0, no role, user or window restriction. */
  private void savePreference(String value) {
    try {
      OBContext.setAdminMode(true);
      Preference preference = OBProvider.getInstance().get(Preference.class);
      preference.setClient(OBDal.getInstance().get(Client.class, "0"));
      preference.setOrganization(OBDal.getInstance().get(Organization.class, "0"));
      preference.setPropertyList(true);
      preference.setProperty(PROPERTY);
      preference.setSearchKey(value);
      OBDal.getInstance().save(preference);
      OBDal.getInstance().flush();
    } finally {
      OBContext.restorePreviousMode();
    }
  }

  private PriceList otherPriceList() {
    OBCriteria<PriceList> criteria = OBDal.getInstance().createCriteria(PriceList.class);
    criteria.add(Restrictions.ne(PriceList.PROPERTY_ID, PRICELIST_ID));
    criteria.add(Restrictions.eq(PriceList.PROPERTY_SALESPRICELIST, true));
    criteria.add(Restrictions.eq(PriceList.PROPERTY_ACTIVE, true));
    criteria.add(Restrictions.eq(PriceList.PROPERTY_CLIENT, OBContext.getOBContext().getCurrentClient()));
    criteria.setMaxResults(1);
    PriceList other = (PriceList) criteria.uniqueResult();
    assertNotNull("The test client needs a second active sales price list", other);
    return other;
  }

  private void changePriceList(Invoice invoice) {
    PriceList other = otherPriceList();
    invoice.setPriceList(other);
    OBDal.getInstance().flush();
    OBDal.getInstance().refresh(invoice);
    assertEquals(other.getId(), invoice.getPriceList().getId());
  }

  private void changePriceListAndCurrency(Order order) {
    PriceList other = otherPriceList();
    order.setPriceList(other);
    Currency newCurrency = differentCurrency(order);
    order.setCurrency(newCurrency);
    OBDal.getInstance().flush();
    OBDal.getInstance().refresh(order);
    assertEquals(other.getId(), order.getPriceList().getId());
    assertEquals(newCurrency.getId(), order.getCurrency().getId());
  }

  private void changeCurrencyOnly(Order order) {
    Currency newCurrency = differentCurrency(order);
    order.setCurrency(newCurrency);
    OBDal.getInstance().flush();
    OBDal.getInstance().refresh(order);
    assertEquals(newCurrency.getId(), order.getCurrency().getId());
  }

  /** A currency guaranteed to differ from the current one of the order. */
  private Currency differentCurrency(Order order) {
    String id = USD_ID.equals(order.getCurrency().getId()) ? EUR_ID : USD_ID;
    return OBDal.getInstance().get(Currency.class, id);
  }

  private Invoice createInvoice() {
    Product product = OBDal.getInstance().get(Product.class, PRODUCT_ID);
    BusinessPartner bp = OBDal.getInstance().get(BusinessPartner.class, BPARTNER_ID);
    Location location = TestUtility.getOneInstance(Location.class,
        new org.openbravo.advpaymentmngt.test.Value(Location.PROPERTY_BUSINESSPARTNER, bp));
    Invoice invoice = TestUtility.createInvoice(OBContext.getOBContext().getCurrentClient(),
        OBContext.getOBContext().getCurrentOrganization(), new Date(), new Date(), new Date(),
        OBDal.getInstance().get(DocumentType.class, INVOICE_DOCTYPE_ID), bp, location,
        OBDal.getInstance().get(PriceList.class, PRICELIST_ID),
        OBDal.getInstance().get(Currency.class, EUR_ID),
        OBDal.getInstance().get(FIN_PaymentMethod.class, PAYMENT_METHOD_ID),
        OBDal.getInstance().get(PaymentTerm.class, PAYMENT_TERM_ID), product, product.getUOM(),
        new BigDecimal("5"), new BigDecimal("2.04"), new BigDecimal("2.04"), BigDecimal.ONE,
        OBDal.getInstance().get(TaxRate.class, TAXRATE_ID), new BigDecimal("10.20"), true);
    OBDal.getInstance().flush();
    return invoice;
  }

  private Order createOrder() throws Exception {
    Product product = OBDal.getInstance().get(Product.class, PRODUCT_ID);
    BusinessPartner bp = OBDal.getInstance().get(BusinessPartner.class, BPARTNER_ID);
    Location location = TestUtility.getOneInstance(Location.class,
        new org.openbravo.advpaymentmngt.test.Value(Location.PROPERTY_BUSINESSPARTNER, bp));
    Order order = TestUtility.createNewOrder(OBContext.getOBContext().getCurrentClient(),
        OBContext.getOBContext().getCurrentOrganization(), new Date(), new Date(), new Date(),
        OBDal.getInstance().get(DocumentType.class, ORDER_DOCTYPE_ID), bp, location,
        OBDal.getInstance().get(Warehouse.class, WAREHOUSE_ID), "I",
        OBDal.getInstance().get(PriceList.class, PRICELIST_ID),
        OBDal.getInstance().get(Currency.class, EUR_ID),
        OBDal.getInstance().get(FIN_PaymentMethod.class, PAYMENT_METHOD_ID),
        OBDal.getInstance().get(PaymentTerm.class, PAYMENT_TERM_ID), product, product.getUOM(),
        new BigDecimal("5"), new BigDecimal("2.04"), new BigDecimal("2.04"), BigDecimal.ONE,
        OBDal.getInstance().get(TaxRate.class, TAXRATE_ID), new BigDecimal("10.20"), true);
    OBDal.getInstance().flush();
    return order;
  }

  private void assertBlocked(ThrowingRunnable action, String expectedError) {
    try {
      action.run();
      fail("The change should have been blocked with error " + expectedError);
    } catch (Exception e) {
      Throwable root = e;
      StringBuilder messages = new StringBuilder();
      while (root != null) {
        messages.append(root.getMessage()).append(' ');
        root = root.getCause();
      }
      assertThat(messages.toString(), containsString(expectedError));
    }
  }

  @FunctionalInterface
  private interface ThrowingRunnable {
    void run() throws Exception;
  }
}
