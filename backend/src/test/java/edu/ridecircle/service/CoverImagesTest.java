package edu.ridecircle.service;

import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import static org.junit.jupiter.api.Assertions.*;

class CoverImagesTest {
	@Test
	void validPngBecomesSmallWideJpeg() throws Exception {
		BufferedImage original = new BufferedImage(1800, 900, BufferedImage.TYPE_INT_RGB);
		var graphics = original.createGraphics();
		try {
			graphics.setColor(Color.GREEN);
			graphics.fillRect(0, 0, 1800, 900);
		} finally {
			graphics.dispose();
		}
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(original, "png", png);
		byte[] cover = CoverImages.prepare(png.toByteArray(), "image/png");
		assertTrue(cover.length <= 1024 * 1024);
		BufferedImage resized = ImageIO.read(new ByteArrayInputStream(cover));
		assertEquals(1500, resized.getWidth());
		assertEquals(600, resized.getHeight());
		assertThrows(IllegalArgumentException.class, () -> CoverImages.prepare(png.toByteArray(), "image/jpeg"));
	}
}
