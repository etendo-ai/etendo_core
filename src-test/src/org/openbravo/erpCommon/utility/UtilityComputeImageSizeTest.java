/*
 * Copyright (C) 2026 Openbravo SLU
 * All Rights Reserved.
 */
package org.openbravo.erpCommon.utility;

import static org.junit.Assert.assertArrayEquals;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.junit.Test;

/** Tests for {@link Utility#computeImageSize(byte[])}. */
public class UtilityComputeImageSizeTest {

  private static byte[] png(int w, int h) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
    return out.toByteArray();
  }

  /** The size of a decodable PNG is returned as width, height. */
  @Test
  public void computeImageSizeOfPng() throws IOException {
    assertArrayEquals(new Long[] { 3L, 2L }, Utility.computeImageSize(png(3, 2)));
  }

  /** Bytes no ImageIO reader understands raise an IOException instead of an NPE. */
  @Test(expected = IOException.class)
  public void computeImageSizeOfUndecodableBytesThrowsIOException() throws IOException {
    byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes();
    Utility.computeImageSize(svg);
  }

  /** Missing data raises an IOException instead of an NPE. */
  @Test(expected = IOException.class)
  public void computeImageSizeOfNullThrowsIOException() throws IOException {
    Utility.computeImageSize(null);
  }
}
