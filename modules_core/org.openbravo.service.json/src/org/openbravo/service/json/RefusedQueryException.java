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

import org.openbravo.base.exception.OBException;

/**
 * Thrown when client-supplied query text (a criterion field name, an exists query, a summary or a
 * sort) does not have one of the accepted shapes, so it is refused before any HQL is built.
 */
public class RefusedQueryException extends OBException {
  private static final long serialVersionUID = 1L;

  public RefusedQueryException(String message) {
    super(message);
  }
}
