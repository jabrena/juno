package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.ForegroundMask;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconBox;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconGrid;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.Comparator;
import java.util.Random;

/**
 * Renders the reference logo the way it might appear in the scene: icon-sized (26 to 37 px), slightly rotated and
 * stretched, with thinner or thicker strokes and a little speckle, so one clean logo yields many positive examples.
 */
public final class LogoAugmenter {
    private static final int CANVAS = 60;
    private final ForegroundMask logo;
    private final IconGrid grid;
    private final Random random;

    public LogoAugmenter(ForegroundMask logo, IconGrid grid, Random random) {
        this.logo = logo;
        this.grid = grid;
        this.random = random;
    }

    /** The features of the undistorted logo, scaled to icon size. */
    public int[] clean() {
        return features(render(32, 0, 1, 128, 0));
    }

    public int[] next() {
        int side = 26 + random.nextInt(12);
        double degrees = random.nextGaussian() * 6;
        double stretch = 1 + random.nextGaussian() * 0.05;
        int threshold = 60 + random.nextInt(80);
        return features(render(side, degrees, stretch, threshold, 2));
    }

    private int[] features(ForegroundMask rendered) {
        IconBox icon = rendered.icons(1, 1, CANVAS).stream()
                .max(Comparator.comparingInt(IconBox::area))
                .orElseThrow(() -> new IllegalStateException("the logo rendered empty"));
        return grid.features(rendered, icon);
    }

    private ForegroundMask render(int side, double degrees, double stretch, int threshold, int speckle) {
        BufferedImage source = new BufferedImage(logo.width(), logo.height(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < logo.height(); y++) {
            for (int x = 0; x < logo.width(); x++) {
                if (logo.at(x, y)) {
                    source.setRGB(x, y, 0xFFFFFF);
                }
            }
        }
        BufferedImage canvas = new BufferedImage(CANVAS, CANVAS, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = canvas.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        AffineTransform transform = new AffineTransform();
        transform.translate(CANVAS / 2.0, CANVAS / 2.0);
        transform.rotate(Math.toRadians(degrees));
        transform.scale(side * stretch / logo.width(), side / (double) logo.height());
        transform.translate(-logo.width() / 2.0, -logo.height() / 2.0);
        graphics.drawImage(source, transform, null);
        graphics.dispose();
        boolean[] pixels = new boolean[CANVAS * CANVAS];
        for (int y = 0; y < CANVAS; y++) {
            for (int x = 0; x < CANVAS; x++) {
                boolean ink = (canvas.getRGB(x, y) & 0xFF) > threshold;
                pixels[y * CANVAS + x] = random.nextInt(100) < speckle != ink;
            }
        }
        return new ForegroundMask(pixels, CANVAS, CANVAS);
    }
}
