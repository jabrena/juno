package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Writes {@code SCENE.565}: the scene shrunk (area-averaged) to fit the panel, as its width and height (u16) then
 * RGB565 pixels row by row, big-endian, so the board streams one row at a time without holding the image.
 *
 * @since 0.3.0
 */
public final class SceneThumbnail {
    private final int panelWidth;
    private final int panelHeight;

    public SceneThumbnail(int panelWidth, int panelHeight) {
        this.panelWidth = panelWidth;
        this.panelHeight = panelHeight;
    }

    public byte[] write(BufferedImage scene) throws IOException {
        double scale = Math.min(panelWidth / (double) scene.getWidth(), panelHeight / (double) scene.getHeight());
        int width = (int) Math.round(scene.getWidth() * scale);
        int height = (int) Math.round(scene.getHeight() * scale);
        BufferedImage small = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = small.createGraphics();
        graphics.drawImage(scene.getScaledInstance(width, height, Image.SCALE_AREA_AVERAGING), 0, 0, null);
        graphics.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeShort(width);
            out.writeShort(height);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int rgb = small.getRGB(x, y);
                    int red = (rgb >> 16) & 0xFF;
                    int green = (rgb >> 8) & 0xFF;
                    int blue = rgb & 0xFF;
                    out.writeShort(((red & 0xF8) << 8) | ((green & 0xFC) << 3) | (blue >> 3));
                }
            }
        }
        return bytes.toByteArray();
    }
}
