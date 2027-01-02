package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The foreground pixels of an image: pink ink in the scene, dark strokes in the reference logo.
 *
 * @since 0.3.0
 */
public record ForegroundMask(boolean[] pixels, int width, int height) {
    /** Two pixels this close belong to the same icon, which joins strokes JPEG compression broke apart. */
    private static final int JOIN_RADIUS = 3;

    public ForegroundMask {
        if (pixels.length != width * height) {
            throw new IllegalArgumentException("mask needs width * height pixels");
        }
    }

    /** The scene's icons are pink (strong red, weak green) on black. */
    public static ForegroundMask pink(BufferedImage image) {
        return of(image, (red, green, blue) -> red > 110 && red - green > 70);
    }

    /** The reference logo is dark strokes on a light background; in the scene the same strokes are pink on black. */
    public static ForegroundMask dark(BufferedImage image) {
        return of(image, (red, green, blue) -> red + green + blue < 200);
    }

    public boolean at(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height && pixels[y * width + x];
    }

    /** The connected icons whose box sides lie within {@code [minSide, maxSide]} and that hold {@code minArea} pixels. */
    public List<IconBox> icons(int minArea, int minSide, int maxSide) {
        int[] label = new int[pixels.length];
        int[] stack = new int[pixels.length];
        List<IconBox> icons = new ArrayList<>();
        int next = 0;
        for (int start = 0; start < pixels.length; start++) {
            if (!pixels[start] || label[start] != 0) {
                continue;
            }
            next++;
            IconBox box = flood(start, next, label, stack);
            if (box.area() >= minArea && box.width() >= minSide && box.height() >= minSide
                    && box.width() <= maxSide && box.height() <= maxSide) {
                icons.add(box);
            }
        }
        return icons;
    }

    private IconBox flood(int start, int id, int[] label, int[] stack) {
        int size = 0;
        int left = width;
        int top = height;
        int right = 0;
        int bottom = 0;
        int area = 0;
        stack[size++] = start;
        label[start] = id;
        while (size > 0) {
            int pixel = stack[--size];
            int x = pixel % width;
            int y = pixel / width;
            area++;
            left = Math.min(left, x);
            right = Math.max(right, x);
            top = Math.min(top, y);
            bottom = Math.max(bottom, y);
            for (int ny = Math.max(0, y - JOIN_RADIUS); ny <= Math.min(height - 1, y + JOIN_RADIUS); ny++) {
                for (int nx = Math.max(0, x - JOIN_RADIUS); nx <= Math.min(width - 1, x + JOIN_RADIUS); nx++) {
                    int neighbour = ny * width + nx;
                    if (pixels[neighbour] && label[neighbour] == 0) {
                        label[neighbour] = id;
                        stack[size++] = neighbour;
                    }
                }
            }
        }
        return new IconBox(left, top, right, bottom, area);
    }

    private static ForegroundMask of(BufferedImage image, ColorTest test) {
        int width = image.getWidth();
        int height = image.getHeight();
        boolean[] pixels = new boolean[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int rgb = image.getRGB(x, y);
                pixels[y * width + x] = test.foreground((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
            }
        }
        return new ForegroundMask(pixels, width, height);
    }

    @FunctionalInterface
    private interface ColorTest {
        boolean foreground(int red, int green, int blue);
    }
}
