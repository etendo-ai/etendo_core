/*
 * Unit tests for AdvancedQueryBuilder.
 */
package org.openbravo.service.json;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;
import java.lang.reflect.InvocationTargetException;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockedStatic;
import org.mockito.junit.MockitoJUnitRunner;
import org.objenesis.ObjenesisStd;
import org.openbravo.base.exception.OBException;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.Property;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.ui.Tab;

/**
 * Tests for {@link AdvancedQueryBuilder}.
 *
 * @covers org.openbravo.service.json.AdvancedQueryBuilder
 */
@SuppressWarnings({"java:S1448", "java:S112"})
@RunWith(MockitoJUnitRunner.Silent.class)
public class AdvancedQueryBuilderTest {

  private static final String EQUALS = "equals";
  private static final String GREATER_THAN = "greaterThan";
  private static final String LESS_THAN = "lessThan";
  private static final String GREATER_OR_EQUAL = "greaterOrEqual";
  private static final String LESS_OR_EQUAL = "lessOrEqual";
  private static final String CONTAINS = "contains";
  private static final String ORG_IN_0 = "org in ('0')";
  private static final String TAB_ID = "TAB";
  private static final String ACCOUNTING_ORDER_BY = "accountingSchema.name, accountingDate, "
      + "abs(debit) desc, credit desc, value";
  private static final String ADD_PAYMENT_ORDER_BY = "obSelected desc, paymentPriority, "
      + "expectedDate, coalesce(orderDocumentno, invoiceorderDocumentno)";
  private static final String ORDER_BY_PLACEHOLDER = "@orderByClause@";

  private AdvancedQueryBuilder instance;
  /** Sets up test fixtures. */

  @Before
  public void setUp() {
    ObjenesisStd objenesis = new ObjenesisStd();
    instance = objenesis.newInstance(AdvancedQueryBuilder.class);
  }

  // --- getHqlOperator tests (public static method) ---
  /** Get hql operator equals. */

  @Test
  public void testGetHqlOperatorEquals() {
    assertEquals("=", AdvancedQueryBuilder.getHqlOperator(EQUALS));
  }
  /** Get hql operator not equal. */

  @Test
  public void testGetHqlOperatorNotEqual() {
    assertEquals("!=", AdvancedQueryBuilder.getHqlOperator("notEqual"));
  }
  /** Get hql operator i equals. */

  @Test
  public void testGetHqlOperatorIEquals() {
    assertEquals("=", AdvancedQueryBuilder.getHqlOperator("iEquals"));
  }
  /** Get hql operator i not equal. */

  @Test
  public void testGetHqlOperatorINotEqual() {
    assertEquals("!=", AdvancedQueryBuilder.getHqlOperator("iNotEqual"));
  }
  /** Get hql operator greater than. */

  @Test
  public void testGetHqlOperatorGreaterThan() {
    assertEquals(">", AdvancedQueryBuilder.getHqlOperator(GREATER_THAN));
  }
  /** Get hql operator less than. */

  @Test
  public void testGetHqlOperatorLessThan() {
    assertEquals("<", AdvancedQueryBuilder.getHqlOperator(LESS_THAN));
  }
  /** Get hql operator greater or equal. */

  @Test
  public void testGetHqlOperatorGreaterOrEqual() {
    assertEquals(">=", AdvancedQueryBuilder.getHqlOperator(GREATER_OR_EQUAL));
  }
  /** Get hql operator less or equal. */

  @Test
  public void testGetHqlOperatorLessOrEqual() {
    assertEquals("<=", AdvancedQueryBuilder.getHqlOperator(LESS_OR_EQUAL));
  }
  /** Get hql operator contains. */

  @Test
  public void testGetHqlOperatorContains() {
    assertEquals("like", AdvancedQueryBuilder.getHqlOperator(CONTAINS));
  }
  /** Get hql operator starts with. */

  @Test
  public void testGetHqlOperatorStartsWith() {
    assertEquals("like", AdvancedQueryBuilder.getHqlOperator("startsWith"));
  }
  /** Get hql operator ends with. */

  @Test
  public void testGetHqlOperatorEndsWith() {
    assertEquals("like", AdvancedQueryBuilder.getHqlOperator("endsWith"));
  }
  /** Get hql operator in set. */

  @Test
  public void testGetHqlOperatorInSet() {
    assertEquals("in", AdvancedQueryBuilder.getHqlOperator("inSet"));
  }
  /** Get hql operator not in set. */

  @Test
  public void testGetHqlOperatorNotInSet() {
    assertEquals("in", AdvancedQueryBuilder.getHqlOperator("notInSet"));
  }
  /** Get hql operator is null. */

  @Test
  public void testGetHqlOperatorIsNull() {
    assertEquals("is", AdvancedQueryBuilder.getHqlOperator("isNull"));
  }
  /** Get hql operator not null. */

  @Test
  public void testGetHqlOperatorNotNull() {
    assertEquals("is not", AdvancedQueryBuilder.getHqlOperator("notNull"));
  }
  /** Get hql operator exists. */

  @Test
  public void testGetHqlOperatorExists() {
    assertEquals("exists", AdvancedQueryBuilder.getHqlOperator("exists"));
  }
  /** Get hql operator equals field. */

  @Test
  public void testGetHqlOperatorEqualsField() {
    assertEquals("=", AdvancedQueryBuilder.getHqlOperator("equalsField"));
  }
  /** Get hql operator not equal field. */

  @Test
  public void testGetHqlOperatorNotEqualField() {
    assertEquals("!=", AdvancedQueryBuilder.getHqlOperator("notEqualField"));
  }
  /** Get hql operator unknown returns null. */

  @Test
  public void testGetHqlOperatorUnknownReturnsNull() {
    assertNull(AdvancedQueryBuilder.getHqlOperator("unknownOperator"));
  }

  // --- isLike tests (private method via reflection) ---
  /**
   * Is like true for contains.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsLikeTrueForContains() throws Exception {
    assertTrue(invokeIsLike(CONTAINS));
  }
  /**
   * Is like true for i contains.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsLikeTrueForIContains() throws Exception {
    assertTrue(invokeIsLike("iContains"));
  }
  /**
   * Is like true for starts with.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsLikeTrueForStartsWith() throws Exception {
    assertTrue(invokeIsLike("startsWith"));
  }
  /**
   * Is like true for i starts with.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsLikeTrueForIStartsWith() throws Exception {
    assertTrue(invokeIsLike("iStartsWith"));
  }
  /**
   * Is like true for ends with.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsLikeTrueForEndsWith() throws Exception {
    assertTrue(invokeIsLike("endsWith"));
  }
  /**
   * Is like false for equals.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsLikeFalseForEquals() throws Exception {
    assertFalse(invokeIsLike(EQUALS));
  }
  /**
   * Is like false for greater than.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsLikeFalseForGreaterThan() throws Exception {
    assertFalse(invokeIsLike(GREATER_THAN));
  }

  // --- isNot tests (private method via reflection) ---
  /**
   * Is not true for not contains.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsNotTrueForNotContains() throws Exception {
    assertTrue(invokeIsNot("notContains"));
  }
  /**
   * Is not true for i not contains.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsNotTrueForINotContains() throws Exception {
    assertTrue(invokeIsNot("iNotContains"));
  }
  /**
   * Is not true for not in set.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsNotTrueForNotInSet() throws Exception {
    assertTrue(invokeIsNot("notInSet"));
  }
  /**
   * Is not true for not.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsNotTrueForNot() throws Exception {
    assertTrue(invokeIsNot("not"));
  }
  /**
   * Is not false for equals.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsNotFalseForEquals() throws Exception {
    assertFalse(invokeIsNot(EQUALS));
  }
  /**
   * Is not false for contains.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsNotFalseForContains() throws Exception {
    assertFalse(invokeIsNot(CONTAINS));
  }

  // --- isGreaterOperator tests ---
  /**
   * Is greater operator true.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsGreaterOperatorTrue() throws Exception {
    assertTrue(invokeIsGreater(GREATER_THAN));
    assertTrue(invokeIsGreater(GREATER_OR_EQUAL));
    assertTrue(invokeIsGreater("iGreaterThan"));
    assertTrue(invokeIsGreater("iGreaterOrEqual"));
  }
  /**
   * Is greater operator false.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsGreaterOperatorFalse() throws Exception {
    assertFalse(invokeIsGreater(LESS_THAN));
    assertFalse(invokeIsGreater(EQUALS));
    assertFalse(invokeIsGreater(null));
  }

  // --- isLesserOperator tests ---
  /**
   * Is lesser operator true.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsLesserOperatorTrue() throws Exception {
    assertTrue(invokeIsLesser(LESS_THAN));
    assertTrue(invokeIsLesser(LESS_OR_EQUAL));
    assertTrue(invokeIsLesser("iLessThan"));
    assertTrue(invokeIsLesser("iLessOrEqual"));
  }
  /**
   * Is lesser operator false.
   * @throws Exception if an error occurs
   */

  @Test
  public void testIsLesserOperatorFalse() throws Exception {
    assertFalse(invokeIsLesser(GREATER_THAN));
    assertFalse(invokeIsLesser(EQUALS));
    assertFalse(invokeIsLesser(null));
  }

  // --- createInClause tests ---
  /**
   * Create in clause with values.
   * @throws Exception if an error occurs
   */

  @Test
  public void testCreateInClauseWithValues() throws Exception {
    String result = invokeCreateInClause(new String[]{"org1", "org2", "org3"});
    assertEquals(" in ('org1', 'org2', 'org3')", result);
  }
  /**
   * Create in clause empty.
   * @throws Exception if an error occurs
   */

  @Test
  public void testCreateInClauseEmpty() throws Exception {
    String result = invokeCreateInClause(new String[]{});
    assertEquals(" in ('') ", result);
  }
  /**
   * Create in clause single value.
   * @throws Exception if an error occurs
   */

  @Test
  public void testCreateInClauseSingleValue() throws Exception {
    String result = invokeCreateInClause(new String[]{"only"});
    assertEquals(" in ('only')", result);
  }

  // --- buildLocalWhereClause tests ---
  /**
   * Build local where clause with both parts.
   * @throws Exception if an error occurs
   */

  @Test
  public void testBuildLocalWhereClauseWithBothParts() throws Exception {
    String result = invokeBuildLocalWhereClause("condition = 1", new StringBuilder(ORG_IN_0));
    assertEquals("(condition = 1) and org in ('0')", result);
  }
  /**
   * Build local where clause with where only.
   * @throws Exception if an error occurs
   */

  @Test
  public void testBuildLocalWhereClauseWithWhereOnly() throws Exception {
    String result = invokeBuildLocalWhereClause("condition = 1", new StringBuilder());
    assertEquals("(condition = 1)", result);
  }
  /**
   * Build local where clause with org only.
   * @throws Exception if an error occurs
   */

  @Test
  public void testBuildLocalWhereClauseWithOrgOnly() throws Exception {
    String result = invokeBuildLocalWhereClause("", new StringBuilder(ORG_IN_0));
    assertEquals(ORG_IN_0, result);
  }
  /**
   * Build local where clause with null where.
   * @throws Exception if an error occurs
   */

  @Test
  public void testBuildLocalWhereClauseWithNullWhere() throws Exception {
    String result = invokeBuildLocalWhereClause(null, new StringBuilder(ORG_IN_0));
    assertEquals(ORG_IN_0, result);
  }
  /**
   * Build local where clause both empty.
   * @throws Exception if an error occurs
   */

  @Test
  public void testBuildLocalWhereClauseBothEmpty() throws Exception {
    String result = invokeBuildLocalWhereClause("", new StringBuilder());
    assertEquals("", result);
  }

  // --- unEscapeOperator tests ---
  /**
   * Un escape operator replaces escaped and.
   * @throws Exception if an error occurs
   */

  @Test
  public void testUnEscapeOperatorReplacesEscapedAnd() throws Exception {
    String result = invokeUnEscapeOperator("value\\andmore");
    assertEquals("valueandmore", result);
  }
  /**
   * Un escape operator replaces escaped or.
   * @throws Exception if an error occurs
   */

  @Test
  public void testUnEscapeOperatorReplacesEscapedOr() throws Exception {
    String result = invokeUnEscapeOperator("value\\ormore");
    assertEquals("valueormore", result);
  }
  /**
   * Un escape operator null returns null.
   * @throws Exception if an error occurs
   */

  @Test
  public void testUnEscapeOperatorNullReturnsNull() throws Exception {
    Object result = invokeUnEscapeOperatorRaw(null);
    assertNull(result);
  }

  // --- getBetweenOperator tests ---
  /**
   * Get between operator between right clause.
   * @throws Exception if an error occurs
   */

  @Test
  public void testGetBetweenOperatorBetweenRightClause() throws Exception {
    String result = invokeGetBetweenOperator("between", true);
    assertEquals(LESS_THAN, result);
  }
  /**
   * Get between operator between left clause.
   * @throws Exception if an error occurs
   */

  @Test
  public void testGetBetweenOperatorBetweenLeftClause() throws Exception {
    String result = invokeGetBetweenOperator("between", false);
    assertEquals(GREATER_THAN, result);
  }
  /**
   * Get between operator i between right clause.
   * @throws Exception if an error occurs
   */

  @Test
  public void testGetBetweenOperatorIBetweenRightClause() throws Exception {
    String result = invokeGetBetweenOperator("iBetween", true);
    assertEquals("iLessThan", result);
  }
  /**
   * Get between operator between inclusive right clause.
   * @throws Exception if an error occurs
   */

  @Test
  public void testGetBetweenOperatorBetweenInclusiveRightClause() throws Exception {
    String result = invokeGetBetweenOperator("betweenInclusive", true);
    assertEquals(LESS_OR_EQUAL, result);
  }
  /**
   * Get between operator between inclusive left clause.
   * @throws Exception if an error occurs
   */

  @Test
  public void testGetBetweenOperatorBetweenInclusiveLeftClause() throws Exception {
    String result = invokeGetBetweenOperator("betweenInclusive", false);
    assertEquals(GREATER_OR_EQUAL, result);
  }
  /**
   * Get between operator unsupported.
   * @throws Exception if an error occurs
   */

  @Test(expected = IllegalArgumentException.class)
  public void testGetBetweenOperatorUnsupported() throws Exception {
    invokeGetBetweenOperator(EQUALS, false);
  }

  // --- escapeLike tests (private method via reflection) ---
  /**
   * Escape like null returns null.
   * @throws Exception if an error occurs
   */

  @Test
  public void testEscapeLikeNull() throws Exception {
    assertNull(invokeEscapeLike(null));
  }
  /**
   * Escape like empty returns empty.
   * @throws Exception if an error occurs
   */

  @Test
  public void testEscapeLikeEmpty() throws Exception {
    assertEquals("", invokeEscapeLike(""));
  }
  /**
   * Escape like with underscore.
   * @throws Exception if an error occurs
   */

  @Test
  public void testEscapeLikeWithUnderscore() throws Exception {
    assertEquals("test|_value", invokeEscapeLike("test_value"));
  }
  /**
   * Escape like with percent.
   * @throws Exception if an error occurs
   */

  @Test
  public void testEscapeLikeWithPercent() throws Exception {
    assertEquals("test|%value", invokeEscapeLike("test%value"));
  }
  /**
   * Escape like with pipe.
   * @throws Exception if an error occurs
   */

  @Test
  public void testEscapeLikeWithPipe() throws Exception {
    assertEquals("test||value", invokeEscapeLike("test|value"));
  }
  /**
   * Escape like no special chars.
   * @throws Exception if an error occurs
   */

  @Test
  public void testEscapeLikeNoSpecialChars() throws Exception {
    assertEquals("normal", invokeEscapeLike("normal"));
  }

  // --- setMainAlias tests ---
  /**
   * Set main alias.
   * @throws Exception if an error occurs
   */

  @Test
  public void testSetMainAlias() throws Exception {
    instance.setMainAlias("testAlias");
    Field aliasField = AdvancedQueryBuilder.class.getDeclaredField("mainAlias");
    aliasField.setAccessible(true);
    assertEquals("testAlias", aliasField.get(instance));
  }

  // --- setOrderBy tests ---
  /**
   * Set order by simple.
   * @throws Exception if an error occurs
   */

  @Test
  public void testSetOrderBySimple() throws Exception {
    instance.setOrderBy("name");
    assertEquals("name", instance.getOrderBy());
  }
  /**
   * Set order by with multiple dots sets main alias.
   * @throws Exception if an error occurs
   */

  @Test
  public void testSetOrderByWithMultipleDots() throws Exception {
    instance.setOrderBy("product.category.name");
    assertEquals("product.category.name", instance.getOrderBy());
    Field aliasField = AdvancedQueryBuilder.class.getDeclaredField("mainAlias");
    aliasField.setAccessible(true);
    assertEquals("e", aliasField.get(instance));
  }

  // --- clearCachedValues tests ---
  /**
   * Clear cached values.
   * @throws Exception if an error occurs
   */

  @Test
  public void testClearCachedValues() throws Exception {
    Field joinClauseField = AdvancedQueryBuilder.class.getDeclaredField("joinClause");
    joinClauseField.setAccessible(true);
    joinClauseField.set(instance, "some join");

    Field whereClauseField = AdvancedQueryBuilder.class.getDeclaredField("whereClause");
    whereClauseField.setAccessible(true);
    whereClauseField.set(instance, "some where");

    Field orderByClauseField = AdvancedQueryBuilder.class.getDeclaredField("orderByClause");
    orderByClauseField.setAccessible(true);
    orderByClauseField.set(instance, "some order");

    // Initialize collections that clearCachedValues calls .clear() on
    Field joinDefsField = AdvancedQueryBuilder.class.getDeclaredField("joinDefinitions");
    joinDefsField.setAccessible(true);
    joinDefsField.set(instance, new java.util.ArrayList<>());

    Field typedParamsField = AdvancedQueryBuilder.class.getDeclaredField("typedParameters");
    typedParamsField.setAccessible(true);
    typedParamsField.set(instance, new java.util.ArrayList<>());

    instance.clearCachedValues();

    assertNull(joinClauseField.get(instance));
    assertNull(whereClauseField.get(instance));
    assertNull(orderByClauseField.get(instance));
  }

  // --- Client query text is validated, never spliced (ETP-6748) ---

  private static final String CHARACTERISTICS_EXISTS = "exists (from ProductCharacteristicValue v"
      + " where %s = v.product and v.characteristicValue.id in ($value))";

  /** The Classic characteristics filter template is accepted for every product path it builds. */
  @Test
  public void testExistsQueryAcceptsCharacteristicsTemplate() {
    for (String path : new String[] { "e", "e.product", "e.product.productCategory",
        "p.product" }) {
      String query = String.format(CHARACTERISTICS_EXISTS, path);
      assertEquals(query, AdvancedQueryBuilder.validateExistsQuery(query));
    }
  }

  /** Any other exists text is refused, including a template followed by a breakout. */
  @Test
  public void testExistsQueryRefusesInjectedText() {
    String[] payloads = { "exists (from Order o where 1=1) or (1=1)",
        String.format(CHARACTERISTICS_EXISTS, "e") + ") or (1=1",
        String.format(CHARACTERISTICS_EXISTS, "e) or (1=1 or e"),
        String.format(CHARACTERISTICS_EXISTS, "e").replace("$value", "$value) or (1=1"),
        "1=1", "", null };
    for (String payload : payloads) {
      expectThrows(payload, OBException.class,
          () -> AdvancedQueryBuilder.validateExistsQuery(payload));
    }
  }

  /** The exists criterion binds its values and keeps the accepted template. */
  @Test
  public void testParseExistsCriterionUsesTemplateAndBindsValues() throws Exception {
    setTypedParameters();
    JSONObject criterion = new JSONObject();
    criterion.put("operator", "exists");
    criterion.put("fieldName", "product");
    criterion.put("existsQuery", String.format(CHARACTERISTICS_EXISTS, "e.product"));
    criterion.put("value", new JSONArray().put("A1").put("B2"));
    String clause = invokeParseSingleClause(criterion);
    assertTrue(clause.startsWith("exists (from ProductCharacteristicValue v where e.product"));
    assertFalse(clause.contains("$value"));
  }

  /** An exists criterion carrying injected text is refused, not dropped. */
  @Test
  public void testParseExistsCriterionRefusesBreakout() throws Exception {
    setTypedParameters();
    JSONObject criterion = new JSONObject();
    criterion.put("operator", "exists");
    criterion.put("fieldName", "product");
    criterion.put("existsQuery", "exists (from Order o where 1=1) or (1=1)");
    criterion.put("value", new JSONArray().put("A1"));
    InvocationTargetException e = expectThrows(InvocationTargetException.class,
        () -> invokeParseSingleClause(criterion));
    assertTrue(e.getCause() instanceof OBException);
  }

  /** Summary functions outside sum/avg/min/max/count are refused before the select is built. */
  @Test
  public void testSummaryRefusesUnknownFunction() {
    for (String fn : new String[] { "upper", "sum(e.id)) from Order o where (1=1", "SUM", "" }) {
      expectThrows(fn, OBException.class,
          () -> instance.addSelectFunctionPart(fn, "grandTotalAmount"));
    }
  }

  /** A summary key that is not a property path is refused, also for count. */
  @Test
  public void testSummaryRefusesNonPathField() {
    expectThrows(OBException.class,
        () -> instance.addSelectFunctionPart("sum", "grandTotalAmount) , (select 1"));
    expectThrows(OBException.class,
        () -> instance.addSelectFunctionPart("count", "id) from Order o where (1=1"));
  }

  /** The five Classic summary functions on a property path pass validation. */
  @Test
  public void testSummaryAcceptsClassicFunctions() {
    for (String fn : new String[] { "sum", "avg", "min", "max", "count" }) {
      AdvancedQueryBuilder.validateSummary(fn, "businessPartner.name");
    }
  }

  /** Sort tokens Classic sends, and upper/lower on a path, pass validation. */
  @Test
  public void testSortAcceptsPlainPathsAndUpperLower() {
    for (String sort : new String[] { "documentNo", "-documentNo", "documentNo desc",
        "documentNo DESC", "documentNo asc", "businessPartner._identifier", "e.documentNo",
        "upper(name)", "-lower(name)", "upper(name) desc", "lower(-name)" }) {
      AdvancedQueryBuilder.validateSortExpression(sort);
    }
  }

  /** Function, subquery and direction-token payloads in a sort are refused before any HQL. */
  @Test
  public void testSortRefusesInjectedText() {
    for (String sort : new String[] { "pg_sleep(1)", "coalesce(name)", "(select 1)",
        "documentNo desc,(case", "documentNo (select", "upper(name) || 1",
        "documentNo) or (1=1", "upper((select 1))", "" }) {
      expectThrows(sort, OBException.class, () -> instance.getOrderByClausePart(sort));
    }
  }

  /**
   * A field name whose tail is not a property path is refused. Before, the first segments were
   * resolved and the rest reached the where clause verbatim.
   */
  @Test
  public void testFieldNameWithTrailingHqlIsRefused() {
    for (String fieldName : new String[] { "businessPartner.id is not null) or (e.businessPartner",
        "businessPartner.name) or (1=1", "documentNo or 1=1" }) {
      InvocationTargetException e = expectThrows(fieldName, InvocationTargetException.class,
          () -> invokeBuildFieldClause(fieldName));
      assertTrue(e.getCause() instanceof OBException);
    }
  }

  /**
   * The HQL order by clause shipped on the core Accounting tabs (Fact_Acct), which Classic relays as
   * _orderBy. Its function term is resolved as before when it is the tab's own clause.
   */
  @Test
  public void testTabOrderByClauseTermsSkipTheSortAllowlist() {
    AdvancedQueryBuilder builder = resolvingBuilder();
    builder.setOrderBy(ACCOUNTING_ORDER_BY + ",id");
    builder.setTabOrderByClause(ACCOUNTING_ORDER_BY);
    assertEquals(" order by r(accountingSchema.name),r(accountingDate),r(abs(debit) desc),"
        + "r(credit desc),r(value),r(id)", builder.getOrderByClause());
  }

  /** The same clause sent by a client without matching the tab's clause is still refused. */
  @Test
  public void testOrderByClauseNotFromTabIsRefused() {
    AdvancedQueryBuilder builder = resolvingBuilder();
    builder.setOrderBy(ACCOUNTING_ORDER_BY + ",id");
    expectThrows(RefusedQueryException.class, builder::getOrderByClause);
  }

  /** A term the tab's clause does not hold is validated even when the rest comes from the tab. */
  @Test
  public void testTermOutsideTabOrderByClauseIsRefused() {
    AdvancedQueryBuilder builder = resolvingBuilder();
    builder.setOrderBy(ACCOUNTING_ORDER_BY + ",pg_sleep(debit)");
    builder.setTabOrderByClause(ACCOUNTING_ORDER_BY);
    expectThrows(RefusedQueryException.class, builder::getOrderByClause);
  }

  /**
   * Only the exact clause of the requested tab is trusted: the shipped Accounting, Add Payment and
   * Create Lines From Order (transformer placeholder) clauses, never a variant or another tab's.
   */
  @Test
  public void testIsTabOrderByClauseMatchesOnlyTheTabClause() {
    for (String clause : new String[] { ACCOUNTING_ORDER_BY, ADD_PAYMENT_ORDER_BY,
        ORDER_BY_PLACEHOLDER }) {
      try (MockedStatic<OBDal> dal = mockStatic(OBDal.class);
          MockedStatic<OBContext> ctx = mockStatic(OBContext.class)) {
        OBDal obDal = mock(OBDal.class);
        Tab tab = mock(Tab.class);
        dal.when(OBDal::getInstance).thenReturn(obDal);
        when(obDal.get(Tab.class, TAB_ID)).thenReturn(tab);
        when(tab.getHqlorderbyclause()).thenReturn(clause);
        assertTrue(clause, AdvancedQueryBuilder.isTabOrderByClause(TAB_ID, clause));
        assertFalse(clause,
            AdvancedQueryBuilder.isTabOrderByClause(TAB_ID, clause + ",pg_sleep(1)"));
        assertFalse(clause, AdvancedQueryBuilder.isTabOrderByClause("OTHER", clause));
        assertFalse(clause, AdvancedQueryBuilder.isTabOrderByClause(null, clause));
        assertFalse(clause, AdvancedQueryBuilder.isTabOrderByClause(TAB_ID, null));
      }
    }
  }

  /** Blank ids or clauses never match, and no tab is read for them. */
  @Test
  public void testIsTabOrderByClauseRefusesBlankInput() {
    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class);
        MockedStatic<OBContext> ctx = mockStatic(OBContext.class)) {
      for (String blank : new String[] { "", "   ", "\t" }) {
        assertFalse(AdvancedQueryBuilder.isTabOrderByClause(blank, ACCOUNTING_ORDER_BY));
        assertFalse(AdvancedQueryBuilder.isTabOrderByClause(TAB_ID, blank));
      }
      dal.verifyNoInteractions();
    }
  }

  /** A tab without HQL order by clause, or a re-spaced copy of its clause, does not match. */
  @Test
  public void testIsTabOrderByClauseRefusesNullTabClauseAndRespacedClause() {
    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class);
        MockedStatic<OBContext> ctx = mockStatic(OBContext.class)) {
      OBDal obDal = mock(OBDal.class);
      Tab tab = mock(Tab.class);
      dal.when(OBDal::getInstance).thenReturn(obDal);
      when(obDal.get(Tab.class, TAB_ID)).thenReturn(tab);

      when(tab.getHqlorderbyclause()).thenReturn(null);
      assertFalse(AdvancedQueryBuilder.isTabOrderByClause(TAB_ID, ACCOUNTING_ORDER_BY));

      when(tab.getHqlorderbyclause()).thenReturn(ACCOUNTING_ORDER_BY);
      assertFalse(AdvancedQueryBuilder.isTabOrderByClause(TAB_ID,
          ACCOUNTING_ORDER_BY.replace(", ", ",")));
      assertFalse(AdvancedQueryBuilder.isTabOrderByClause(TAB_ID, " " + ACCOUNTING_ORDER_BY));
    }
  }

  /** Admin mode is restored even when the tab lookup fails. */
  @Test
  public void testIsTabOrderByClauseRestoresModeWhenLookupFails() {
    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class);
        MockedStatic<OBContext> ctx = mockStatic(OBContext.class)) {
      OBDal obDal = mock(OBDal.class);
      dal.when(OBDal::getInstance).thenReturn(obDal);
      when(obDal.get(Tab.class, TAB_ID)).thenThrow(new IllegalStateException("db down"));

      expectThrows(IllegalStateException.class,
          () -> AdvancedQueryBuilder.isTabOrderByClause(TAB_ID, ACCOUNTING_ORDER_BY));
      ctx.verify(() -> OBContext.setAdminMode(true));
      ctx.verify(OBContext::restorePreviousMode);
    }
  }

  /** The exists values end up as one typed parameter, bound to the alias in the query. */
  @Test
  public void testParseExistsCriterionAddsValuesToTypedParameters() throws Exception {
    setTypedParameters();
    JSONObject criterion = new JSONObject();
    criterion.put("operator", "exists");
    criterion.put("fieldName", "product");
    criterion.put("existsQuery", String.format(CHARACTERISTICS_EXISTS, "e.product"));
    criterion.put("value", new JSONArray().put("A1").put("B2"));
    String clause = invokeParseSingleClause(criterion);
    assertTrue(clause, clause.contains("in (:alias_0)"));
    assertEquals(java.util.Collections.singletonList(java.util.Arrays.asList("A1", "B2")),
        typedParameters());
  }

  /** An exists criterion without existsQuery is refused, not failed with a JSONException. */
  @Test
  public void testParseExistsCriterionWithoutQueryIsRefused() throws Exception {
    setTypedParameters();
    JSONObject criterion = new JSONObject();
    criterion.put("operator", "exists");
    criterion.put("fieldName", "product");
    criterion.put("value", new JSONArray().put("A1"));
    InvocationTargetException e = expectThrows(InvocationTargetException.class,
        () -> invokeParseSingleClause(criterion));
    assertTrue(String.valueOf(e.getCause()), e.getCause() instanceof RefusedQueryException);
  }

  /**
   * The value of a *Field operator is a property path too: trailing HQL is refused, both as a
   * single clause and inside a structured one, while a plain path still builds the comparison.
   */
  @Test
  public void testFieldOperatorValueWithTrailingHqlIsRefused() throws Exception {
    setTypedParameters();
    preparePathBuilder();
    Property documentNo = primitiveProperty("documentNo");
    try (MockedStatic<JsonUtils> json = mockStatic(JsonUtils.class)) {
      json.when(() -> JsonUtils.getPropertiesOnPath(any(), anyString()))
          .thenAnswer(inv -> new java.util.ArrayList<>(Collections.singletonList(documentNo)));

      assertEquals("e.documentNo = e.businessPartner.name",
          invokeParseSingleClause(fieldCriterion("businessPartner.name")));

      for (String operator : new String[] { "equalsField", "notEqualField",
          "greaterOrEqualField" }) {
        JSONObject criterion = fieldCriterion("businessPartner.name) or (1=1");
        criterion.put("operator", operator);
        InvocationTargetException single = expectThrows(operator,
            InvocationTargetException.class, () -> invokeParseSingleClause(criterion));
        assertTrue(operator, single.getCause() instanceof RefusedQueryException);

        InvocationTargetException structured = expectThrows(operator,
            InvocationTargetException.class,
            () -> invokeParseStructuredClause(new JSONArray().put(criterion)));
        assertTrue(operator, structured.getCause() instanceof RefusedQueryException);
      }
    }
  }

  /** The field names Classic sends keep resolving after the property path gate. */
  @Test
  public void testBuildFieldClauseKeepsLegitimateFieldNames() throws Exception {
    preparePathBuilder();
    Property id = primitiveProperty("id");
    Property name = primitiveProperty("name");
    when(name.isMandatory()).thenReturn(true);
    when(name.isTextualType()).thenReturn(true);
    Entity bpEntity = mock(Entity.class);
    when(name.getEntity()).thenReturn(bpEntity);
    when(bpEntity.getIdentifierProperties()).thenReturn(Collections.singletonList(name));
    Property businessPartner = mock(Property.class);

    assertEquals("e.id", invokeBuildFieldClause(Collections.singletonList(id), id, "id"));
    assertEquals("e.businessPartner.name", invokeBuildFieldClause(
        Arrays.asList(businessPartner, name), name, "businessPartner.name"));
    assertEquals("(e.name)",
        invokeBuildFieldClause(Collections.singletonList(name), name, "_identifier"));
    assertEquals("(e.businessPartner.name)", invokeBuildFieldClause(
        Arrays.asList(businessPartner, name), name, "businessPartner$_identifier"));
  }

  private static JSONObject fieldCriterion(String value) throws Exception {
    JSONObject criterion = new JSONObject();
    criterion.put("operator", "equalsField");
    criterion.put("fieldName", "documentNo");
    criterion.put("value", value);
    return criterion;
  }

  private static Property primitiveProperty(String propertyName) {
    Property property = mock(Property.class);
    when(property.getName()).thenReturn(propertyName);
    when(property.isPrimitive()).thenReturn(true);
    return property;
  }

  /** Main alias "e", no joins: resolved paths read as e.&lt;path&gt;. */
  private void preparePathBuilder() throws Exception {
    instance.setMainAlias("e");
    instance.preventCreatingJoinsInWhereClause(true);
    Field joins = AdvancedQueryBuilder.class.getDeclaredField("joinDefinitions");
    joins.setAccessible(true);
    joins.set(instance, new java.util.ArrayList<>());
  }

  private String invokeBuildFieldClause(List<Property> properties, Property property,
      String fieldName) throws Exception {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("buildFieldClause", List.class,
        Property.class, String.class, String.class);
    method.setAccessible(true);
    return (String) method.invoke(instance, properties, property, fieldName, EQUALS);
  }

  private String invokeParseStructuredClause(JSONArray clauses) throws Exception {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("parseStructuredClause",
        JSONArray.class, String.class);
    method.setAccessible(true);
    return (String) method.invoke(instance, clauses, "and");
  }

  private Object typedParameters() throws Exception {
    Field typedParamsField = AdvancedQueryBuilder.class.getDeclaredField("typedParameters");
    typedParamsField.setAccessible(true);
    return typedParamsField.get(instance);
  }

  /** A builder whose term resolution is stubbed, so only the validation gate is exercised. */
  private AdvancedQueryBuilder resolvingBuilder() {
    AdvancedQueryBuilder builder = spy(instance);
    doAnswer(inv -> "r(" + inv.getArgument(0) + ")").when(builder)
        .resolveOrderByClausePart(anyString());
    return builder;
  }

  private String invokeBuildFieldClause(String fieldName) throws Exception {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("buildFieldClause",
        java.util.List.class, org.openbravo.base.model.Property.class, String.class,
        String.class);
    method.setAccessible(true);
    return (String) method.invoke(instance, null, null, fieldName, EQUALS);
  }

  private void setTypedParameters() throws Exception {
    Field typedParamsField = AdvancedQueryBuilder.class.getDeclaredField("typedParameters");
    typedParamsField.setAccessible(true);
    typedParamsField.set(instance, new java.util.ArrayList<>());
  }

  private String invokeParseSingleClause(JSONObject criterion) throws Exception {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("parseSingleClause",
        JSONObject.class);
    method.setAccessible(true);
    return (String) method.invoke(instance, criterion);
  }

  // --- Helper methods for reflection-based testing ---

  private boolean invokeIsLike(String operator) throws IllegalAccessException, InvocationTargetException, NoSuchMethodException {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("isLike", String.class);
    method.setAccessible(true);
    return (boolean) method.invoke(instance, operator);
  }

  private boolean invokeIsNot(String operator) throws IllegalAccessException, InvocationTargetException, NoSuchMethodException {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("isNot", String.class);
    method.setAccessible(true);
    return (boolean) method.invoke(instance, operator);
  }

  private boolean invokeIsGreater(String operator) throws IllegalAccessException, InvocationTargetException, NoSuchMethodException {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("isGreaterOperator", String.class);
    method.setAccessible(true);
    return (boolean) method.invoke(instance, operator);
  }

  private boolean invokeIsLesser(String operator) throws IllegalAccessException, InvocationTargetException, NoSuchMethodException {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("isLesserOperator", String.class);
    method.setAccessible(true);
    return (boolean) method.invoke(instance, operator);
  }

  private String invokeCreateInClause(String[] values) throws IllegalAccessException, InvocationTargetException, NoSuchMethodException {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("createInClause", String[].class);
    method.setAccessible(true);
    return (String) method.invoke(instance, (Object) values);
  }

  private String invokeBuildLocalWhereClause(String localWhere, StringBuilder orgPart) throws IllegalAccessException, InvocationTargetException, NoSuchMethodException {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("buildLocalWhereClause", String.class, StringBuilder.class);
    method.setAccessible(true);
    return (String) method.invoke(instance, localWhere, orgPart);
  }

  @SuppressWarnings("unchecked")
  private String invokeUnEscapeOperator(String val) throws IllegalAccessException, InvocationTargetException, NoSuchMethodException {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("unEscapeOperator", Object.class);
    method.setAccessible(true);
    return (String) method.invoke(instance, val);
  }

  private Object invokeUnEscapeOperatorRaw(Object val) throws IllegalAccessException, InvocationTargetException, NoSuchMethodException {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("unEscapeOperator", Object.class);
    method.setAccessible(true);
    return method.invoke(instance, val);
  }

  private String invokeGetBetweenOperator(String operator, boolean rightClause) throws IllegalAccessException, InvocationTargetException, NoSuchMethodException {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("getBetweenOperator", String.class, boolean.class);
    method.setAccessible(true);
    try {
      return (String) method.invoke(instance, operator, rightClause);
    } catch (java.lang.reflect.InvocationTargetException e) {
      if (e.getCause() instanceof IllegalArgumentException) {
        throw (IllegalArgumentException) e.getCause();
      }
      throw e;
    }
  }

  private String invokeEscapeLike(String value) throws Exception {
    Method method = AdvancedQueryBuilder.class.getDeclaredMethod("escapeLike", String.class);
    method.setAccessible(true);
    return (String) method.invoke(instance, value);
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
