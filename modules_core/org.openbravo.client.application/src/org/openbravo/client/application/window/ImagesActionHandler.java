/*
 *************************************************************************
 * The contents of this file are subject to the Openbravo  Public  License
 * Version  1.1  (the  "License"),  being   the  Mozilla   Public  License
 * Version 1.1  with a permitted attribution clause; you may not  use this
 * file except in compliance with the License. You  may  obtain  a copy of
 * the License at http://www.openbravo.com/legal/license.html 
 * Software distributed under the License  is  distributed  on  an "AS IS"
 * basis, WITHOUT WARRANTY OF ANY KIND, either express or implied. See the
 * License for the specific  language  governing  rights  and  limitations
 * under the License. 
 * The Original Code is Openbravo ERP. 
 * The Initial Developer of the Original Code is Openbravo SLU 
 * All portions are Copyright (C) 2011-2014 Openbravo SLU 
 * All Rights Reserved. 
 * Contributor(s):  ______________________________________.
 ************************************************************************
 */
package org.openbravo.client.application.window;

import java.io.IOException;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.base.model.Entity;
import org.openbravo.base.model.ModelProvider;
import org.openbravo.base.structure.BaseOBObject;
import org.openbravo.client.kernel.BaseActionHandler;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.erpCommon.utility.MimeTypeUtil;
import org.openbravo.erpCommon.utility.Utility;
import org.openbravo.model.ad.datamodel.Table;
import org.openbravo.model.ad.ui.Tab;
import org.openbravo.model.ad.utility.Image;
import org.openbravo.portal.PortalAccessible;

/**
 * This ActionHandler implements the DELETE and GETSIZE actions which are used by the ImageBLOB
 * reference components in the OB3 windows.
 * 
 * The DELETE action deletes an image from the database, and its reference from the referencing
 * table
 * 
 * The GETSIZE action gets the size of an image. If the image doesn't yet have size properties, it
 * will create them and save them in the image object in the database. Also, it will compute the
 * MIME type if it hasn't yet been computed
 * 
 */
public class ImagesActionHandler extends BaseActionHandler implements PortalAccessible {

  private static final Logger log = LogManager.getLogger();

  @Override
  protected JSONObject execute(Map<String, Object> parameters, String content) {
    if (parameters.get("command").equals("DELETE")) {
      OBContext.setAdminMode(true);
      String imageID = (String) parameters.get("inpimageId");
      String tabId = (String) parameters.get("inpTabId");
      Table table = null;
      try {
        Tab tab = OBDal.getInstance().get(Tab.class, tabId);
        table = tab.getTable();
        Image image = OBDal.getInstance().get(Image.class, imageID);
        OBDal.getInstance().flush();
        OBDal.getInstance().remove(image);
      } finally {
        OBContext.restorePreviousMode();
      }
      String columnName = (String) parameters.get("inpColumnName");
      String parentObjectId = (String) parameters.get("parentObjectId");
      Entity entity = ModelProvider.getInstance().getEntityByTableName(table.getDBTableName());
      String propertyName = entity.getPropertyByColumnName(columnName).getName();
      BaseOBObject parentObject = OBDal.getInstance().get(entity.getName(), parentObjectId);
      parentObject.set(propertyName, null);
      return new JSONObject();
    } else if (parameters.get("command").equals("GETSIZE")) {
      return getSize((String) parameters.get("inpimageId"));
    } else {
      return new JSONObject();
    }
  }

  private JSONObject getSize(String imageID) {
    try {
      OBContext.setAdminMode(true);
      Image image = OBDal.getInstance().get(Image.class, imageID);
      if (image == null) {
        return new JSONObject();
      }
      Long[] size = getOrComputeSize(image, imageID);
      if (size == null) {
        return new JSONObject();
      }
      updateMimeType(image);
      JSONObject obj = new JSONObject();
      obj.put("width", size[0]);
      obj.put("height", size[1]);
      return obj;
    } catch (Exception e) {
      log.error("Error while calculating image size", e);
      return new JSONObject();
    } finally {
      OBContext.restorePreviousMode();
    }
  }

  /**
   * Returns the stored size of the image, computing and saving it if it is not stored yet. Returns
   * null if the size cannot be computed because the image data is missing or cannot be decoded.
   */
  private Long[] getOrComputeSize(Image image, String imageID) {
    if (image.getHeight() != null && image.getWidth() != null) {
      return new Long[] { image.getWidth(), image.getHeight() };
    }
    Long[] size;
    try {
      size = Utility.computeImageSize(image.getBindaryData());
    } catch (IOException e) {
      // follow-up: Persist a size marker for images ImageIO cannot decode
      log.warn("Cannot compute size of image {}: {}", imageID, e.getMessage());
      return null;
    }
    image.setWidth(size[0]);
    image.setHeight(size[1]);
    OBDal.getInstance().save(image);
    OBDal.getInstance().flush();
    return size;
  }

  private void updateMimeType(Image image) {
    if (image.getMimetype() != null) {
      return;
    }
    byte[] data = image.getBindaryData();
    if (data != null) {
      image.setMimetype(MimeTypeUtil.getInstance().getMimeTypeName(data));
      OBDal.getInstance().save(image);
      OBDal.getInstance().flush();
    }
  }
}
