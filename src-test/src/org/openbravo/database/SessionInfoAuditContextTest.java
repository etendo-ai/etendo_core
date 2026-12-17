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
 * All portions are Copyright (C) 2026 FUTIT SERVICES, S.L
 * All Rights Reserved.
 * Contributor(s): Futit Services S.L.
 *************************************************************************
 */
package org.openbravo.database;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.Assume.assumeThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.stream.Collectors;

import org.apache.logging.log4j.Level;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openbravo.dal.service.OBDal;
import org.openbravo.test.base.OBBaseTest;

/**
 * Tests how {@link SessionInfo#saveContextInfoIntoDB(Connection)} reports failures: an aborted
 * transaction is a warning with the audit context, other failures are errors with the context.
 */
public class SessionInfoAuditContextTest extends OBBaseTest {

  private static final String PROCESS_ID = "TESTPROCESSID";
  private static final String ERROR_PREFIX = "Error setting audit info";
  private static final String ABORTED_PREFIX = "Audit info not saved";

  private boolean originalAuditActive;

  /** Activates the audit for the test, remembering the previous value. */
  @Before
  public void activateAudit() throws Exception {
    Field field = SessionInfo.class.getDeclaredField("isAuditActive");
    field.setAccessible(true);
    originalAuditActive = field.getBoolean(null);
    SessionInfo.setAuditActive(true);
    SessionInfo.setUserId("100");
    SessionInfo.setProcessType("P");
    SessionInfo.setProcessId(PROCESS_ID);
    setTestLogAppenderLevel(Level.WARN);
  }

  /** Restores the audit state and the thread session information. */
  @After
  public void restoreAudit() {
    SessionInfo.setAuditActive(originalAuditActive);
    SessionInfo.init();
    OBDal.getInstance().rollbackAndClose();
  }

  private Connection failingConnection(SQLException failure) throws SQLException {
    Connection conn = mock(Connection.class);
    PreparedStatement ps = mock(PreparedStatement.class);
    when(conn.prepareStatement(anyString(), anyInt(), anyInt())).thenReturn(ps);
    when(ps.executeUpdate()).thenThrow(failure);
    return conn;
  }

  /**
   * The test appender tracks the raw message of the log event: the pattern and its arguments.
   */
  private List<String> messages(Level level, String prefix) {
    return getTestLogAppender().getMessages(level)
        .stream()
        .filter(m -> m.contains(prefix))
        .collect(Collectors.toList());
  }

  private void assertAbortedWarningWithContext() {
    List<String> warnings = messages(Level.WARN, ABORTED_PREFIX);
    assertThat(warnings, hasSize(1));
    assertThat(warnings.get(0), containsString(PROCESS_ID));
    assertThat(warnings.get(0), containsString("processType=P"));
    assertThat(warnings.get(0), containsString(Thread.currentThread().getName()));
    assertThat(messages(Level.ERROR, ERROR_PREFIX), hasSize(0));
  }

  /** An aborted transaction (25P02) is a warning with context, not an error. */
  @Test
  public void abortedTransactionIsLoggedAsWarningWithContext() throws Exception {
    Connection conn = failingConnection(
        new SQLException("current transaction is aborted, commands ignored", "25P02"));
    SessionInfo.saveContextInfoIntoDB(conn);
    assertAbortedWarningWithContext();
  }

  /** Same as above with a real aborted PostgreSQL transaction. */
  @Test
  public void realDalTransactionAbortedIsLoggedAsWarning() throws Exception {
    assumeThat("Executing only in PostgreSQL", getConnectionProvider().getRDBMS(),
        is(equalTo("POSTGRE")));
    Connection conn = OBDal.getInstance().getConnection(false);
    try (Statement st = conn.createStatement()) {
      st.execute("select 1/0");
    } catch (SQLException expected) {
      // the transaction is now aborted
    }
    SessionInfo.saveContextInfoIntoDB(conn);
    assertAbortedWarningWithContext();
  }

  /** Any other SQL failure is still an error, now with the audit context. */
  @Test
  public void otherSqlFailureIsLoggedAsErrorWithContext() throws Exception {
    Connection conn = failingConnection(
        new SQLException("relation \"ad_context_info\" does not exist", "42P01"));
    SessionInfo.saveContextInfoIntoDB(conn);
    List<String> errors = messages(Level.ERROR, ERROR_PREFIX);
    assertThat(errors, hasSize(1));
    assertThat(errors.get(0), containsString(PROCESS_ID));
    assertThat(errors.get(0), containsString("42P01"));
    assertThat(messages(Level.WARN, ABORTED_PREFIX), hasSize(0));
  }

  /** A successful save runs the clean up and the insert and logs nothing. */
  @Test
  public void successfulSaveExecutesCleanupAndInsertWithoutLogging() throws Exception {
    Connection conn = mock(Connection.class);
    PreparedStatement cleanUp = mock(PreparedStatement.class);
    PreparedStatement insert = mock(PreparedStatement.class);
    when(conn.prepareStatement(anyString(), anyInt(), anyInt())).thenReturn(cleanUp, insert);
    SessionInfo.saveContextInfoIntoDB(conn);
    verify(cleanUp).executeUpdate();
    verify(insert).setString(1, "100");
    verify(insert).setString(3, "P");
    verify(insert).setString(4, PROCESS_ID);
    verify(insert).executeUpdate();
    assertThat(messages(Level.WARN, ABORTED_PREFIX), hasSize(0));
    assertThat(messages(Level.ERROR, ERROR_PREFIX), hasSize(0));
  }

  /** With the audit inactive nothing is done on the connection. */
  @Test
  public void auditInactiveDoesNothing() {
    SessionInfo.setAuditActive(false);
    Connection conn = mock(Connection.class);
    SessionInfo.saveContextInfoIntoDB(conn);
    verifyNoInteractions(conn);
  }
}
