/*
 * Copyright (C) 2026 Openbravo SLU
 * All Rights Reserved.
 */
package org.openbravo.client.application.window;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Logger;
import org.codehaus.jettison.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.utility.Image;
import org.openbravo.test.base.TestLogAppender;

/** Tests for the GETSIZE command of {@link ImagesActionHandler}. */
public class ImagesActionHandlerTest {

  private static final String IMAGE_ID = "IMG-1";

  private ImagesActionHandler handler;
  private OBDal obDal;
  private Image image;
  private MockedStatic<OBDal> obDalStatic;
  private MockedStatic<OBContext> obContextStatic;
  private TestLogAppender appender;
  private Logger logger;

  /** Sets up mocks and the log capture. */
  @Before
  public void setUp() {
    handler = new ImagesActionHandler();
    obDal = mock(OBDal.class);
    image = mock(Image.class);
    obDalStatic = Mockito.mockStatic(OBDal.class);
    obDalStatic.when(OBDal::getInstance).thenReturn(obDal);
    obContextStatic = Mockito.mockStatic(OBContext.class);
    when(obDal.get(Image.class, IMAGE_ID)).thenReturn(image);
    // no stored size by default (Mockito would answer 0 for a Long getter)
    when(image.getWidth()).thenReturn(null);
    when(image.getHeight()).thenReturn(null);

    appender = TestLogAppender.createAppender("ImagesActionHandlerTest", null);
    appender.start();
    appender.reset();
    logger = (Logger) LogManager.getLogger(ImagesActionHandler.class);
    logger.addAppender(appender);
  }

  /** Releases mocks and the log capture. */
  @After
  public void tearDown() {
    logger.removeAppender(appender);
    appender.stop();
    appender.reset();
    obContextStatic.close();
    obDalStatic.close();
  }

  private JSONObject getSize() throws Exception {
    Map<String, Object> params = new HashMap<>();
    params.put("command", "GETSIZE");
    params.put("inpimageId", IMAGE_ID);
    return handler.execute(params, null);
  }

  private static byte[] png(int w, int h) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
    return out.toByteArray();
  }

  private void assertNoErrorOneWarn() {
    assertTrue(appender.getMessages(Level.ERROR).isEmpty());
    List<String> warns = appender.getMessages(Level.WARN);
    assertEquals(1, warns.size());
    assertTrue(warns.get(0).contains(IMAGE_ID));
  }

  /** Undecodable bytes give an empty answer, a single WARN and no persistence. */
  @Test
  public void getSizeOfUndecodableImageReturnsEmptyWithoutError() throws Exception {
    when(image.getBindaryData()).thenReturn("<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes());

    JSONObject result = getSize();

    assertFalse(result.has("width"));
    assertFalse(result.has("height"));
    assertNoErrorOneWarn();
    verify(obDal, never()).save(any());
    verify(obDal, never()).flush();
  }

  /** An image without binary data gives an empty answer and a single WARN. */
  @Test
  public void getSizeOfImageWithoutBinaryDataReturnsEmptyWithoutError() throws Exception {
    when(image.getBindaryData()).thenReturn(null);

    JSONObject result = getSize();

    assertFalse(result.has("width"));
    assertFalse(result.has("height"));
    assertNoErrorOneWarn();
    verify(obDal, never()).save(any());
  }

  /** Decodable image without size: dimensions and mimetype are computed and persisted. */
  @Test
  public void getSizeComputesAndPersistsDimensionsForDecodableImage() throws Exception {
    when(image.getBindaryData()).thenReturn(png(3, 2));

    JSONObject result = getSize();

    assertEquals(3L, result.getLong("width"));
    assertEquals(2L, result.getLong("height"));
    verify(image).setWidth(3L);
    verify(image).setHeight(2L);
    verify(image).setMimetype("image/png");
    verify(obDal, Mockito.atLeastOnce()).save(image);
    verify(obDal, Mockito.atLeastOnce()).flush();
  }

  /** Stored dimensions are returned without decoding anything. */
  @Test
  public void getSizeReturnsStoredDimensionsWithoutDecoding() throws Exception {
    when(image.getWidth()).thenReturn(10L);
    when(image.getHeight()).thenReturn(20L);
    when(image.getMimetype()).thenReturn("image/png");

    JSONObject result = getSize();

    assertEquals(10L, result.getLong("width"));
    assertEquals(20L, result.getLong("height"));
    verify(image, never()).getBindaryData();
    assertTrue(appender.getAllMessages().isEmpty());
  }

  /** Unexpected failures are still logged as errors. */
  @Test
  public void getSizeLogsErrorOnUnexpectedFailure() throws Exception {
    when(image.getBindaryData()).thenReturn(png(3, 2));
    doThrow(new RuntimeException("db down")).when(obDal).flush();

    JSONObject result = getSize();

    assertFalse(result.has("width"));
    assertEquals(1, appender.getMessages(Level.ERROR).size());
    assertTrue(appender.getMessages(Level.ERROR).get(0).contains("Error while calculating image size"));
  }

  /** A missing image gives an empty answer and no logs. */
  @Test
  public void getSizeOfMissingImageReturnsEmpty() throws Exception {
    when(obDal.get(Image.class, IMAGE_ID)).thenReturn(null);

    JSONObject result = getSize();

    assertEquals(0, result.length());
    assertTrue(appender.getAllMessages().isEmpty());
  }

  /** Stored size with null mimetype and null data: the size is returned, nothing is persisted. */
  @Test
  public void getSizeWithStoredSizeAndNoDataReturnsSizeWithoutPersisting() throws Exception {
    when(image.getWidth()).thenReturn(10L);
    when(image.getHeight()).thenReturn(20L);
    when(image.getMimetype()).thenReturn(null);
    when(image.getBindaryData()).thenReturn(null);

    JSONObject result = getSize();

    assertEquals(10L, result.getLong("width"));
    assertEquals(20L, result.getLong("height"));
    verify(image, never()).setMimetype(any());
    verify(obDal, never()).save(any());
    assertTrue(appender.getMessages(Level.ERROR).isEmpty());
  }
}
