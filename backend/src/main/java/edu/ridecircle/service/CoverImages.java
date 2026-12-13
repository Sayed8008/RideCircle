package edu.ridecircle.service;

import javax.imageio.*;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;

/** Decode and resize outside the ride transaction so database locks stay short. */
public final class CoverImages {
	private CoverImages() {
	}

	public static byte[] prepare(byte[] input, String mime) {
		return resize(input, mime, false);
	}

	public static byte[] portrait(byte[] input, String mime) {
		return resize(input, mime, true);
	}

	private static byte[] resize(byte[] input, String mime, boolean square) {
		if (input == null)
			return null;
		if (input.length > 5 * 1024 * 1024 || input.length == 0
				|| !("image/jpeg".equals(mime) || "image/png".equals(mime)))
			throw new IllegalArgumentException("Invalid image");
		try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(input))) {
			java.util.Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
			if (!readers.hasNext())
				throw new IllegalArgumentException("Unsupported image");
			ImageReader reader = readers.next();
			try {
				reader.setInput(stream, true, true);
				String detected = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
				boolean jpeg = detected.equals("jpeg") || detected.equals("jpg");
				if (!(jpeg && mime.equals("image/jpeg") || detected.equals("png") && mime.equals("image/png")))
					throw new IllegalArgumentException("Image type does not match its contents");
				int w = reader.getWidth(0), h = reader.getHeight(0);
				if (w <= 0 || h <= 0 || (long) w * h > 16_000_000)
					throw new IllegalArgumentException("Image too large");
				BufferedImage src = reader.read(0);
				int targetW = square ? Math.min(384, Math.min(w, h)) : Math.min(1500, w);
				int targetH = square ? targetW : Math.min(600, (int) Math.round(targetW / 2.5));
				if (targetH < 1)
					targetH = 1;
				BufferedImage dst = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
				Graphics2D g = dst.createGraphics();
				try {
					g.setColor(Color.WHITE);
					g.fillRect(0, 0, targetW, targetH);
					g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
							RenderingHints.VALUE_INTERPOLATION_BICUBIC);
					double scale = Math.max((double) targetW / w, (double) targetH / h);
					int drawW = (int) Math.ceil(w * scale), drawH = (int) Math.ceil(h * scale);
					g.drawImage(src, (targetW - drawW) / 2, (targetH - drawH) / 2, drawW, drawH, null);
				} finally {
					g.dispose();
				}
				for (float quality : new float[] { .85f, .70f, .55f, .40f }) {
					ByteArrayOutputStream bytes = new ByteArrayOutputStream();
					ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
					try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
						writer.setOutput(out);
						ImageWriteParam params = writer.getDefaultWriteParam();
						params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
						params.setCompressionQuality(quality);
						writer.write(null, new IIOImage(dst, null, null), params);
					} finally {
						writer.dispose();
					}
					if (bytes.size() <= 1024 * 1024)
						return bytes.toByteArray();
				}
				throw new IllegalArgumentException("Image cannot fit 1 MiB");
			} finally {
				reader.dispose();
			}
		} catch (IOException e) {
			throw new IllegalArgumentException("Invalid image", e);
		}
	}
}
