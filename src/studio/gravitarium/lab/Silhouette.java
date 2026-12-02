package studio.gravitarium.lab;

import java.util.Arrays;

final class Silhouette {
    private final int width;
    private final int height;
    private final int[] reference;
    private final int[] histogram = new int[511];
    private final boolean[] candidate;
    private final byte[] confidence;
    final boolean[] solid;
    private boolean captured;

    Silhouette(int width, int height) {
        this.width = width;
        this.height = height;
        reference = new int[width * height];
        candidate = new boolean[reference.length];
        confidence = new byte[reference.length];
        solid = new boolean[reference.length];
    }

    void reset() {
        captured = false;
        Arrays.fill(reference, 0);
        Arrays.fill(solid, false);
        Arrays.fill(confidence, (byte) 0);
    }

    void capture(int[] colors) {
        reset();
        for (int i = 0; i < reference.length; i++) reference[i] = sample(colors[i]);
        captured = true;
    }

    void update(int[] colors) {
        if (!captured) return;
        Arrays.fill(histogram, 0);
        for (int i = 0; i < reference.length; i++) {
            int delta = luminance(colors[i]) - (reference[i] >>> 20);
            histogram[delta + 255]++;
        }
        int brightness = -255;
        int count = 0;
        while (count + histogram[brightness + 255] < reference.length / 2) {
            count += histogram[brightness + 255];
            brightness++;
        }
        for (int i = 0; i < reference.length; i++) {
            int current = sample(colors[i]);
            int base = reference[i];
            int light = Math.abs((current >>> 20) - (base >>> 20) - brightness);
            int red = Math.abs((current >>> 10 & 1023) - (base >>> 10 & 1023));
            int blue = Math.abs((current & 1023) - (base & 1023));
            candidate[i] = light * 2 + red + blue > 55;
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int hits = 0;
                int samples = 0;
                for (int ny = Math.max(0, y - 1); ny <= Math.min(height - 1, y + 1); ny++) {
                    for (int nx = Math.max(0, x - 1); nx <= Math.min(width - 1, x + 1); nx++) {
                        samples++;
                        if (candidate[ny * width + nx]) hits++;
                    }
                }
                int i = y * width + x;
                confidence[i] = (byte) (hits * 2 >= samples ? Math.min(3, confidence[i] + 2) :
                    Math.max(0, confidence[i] - 1));
                solid[i] = confidence[i] >= 2 || (solid[i] && confidence[i] > 0);
            }
        }
    }

    private static int luminance(int color) {
        return (54 * (color >>> 16 & 255) + 183 * (color >>> 8 & 255) + 19 * (color & 255)) >>> 8;
    }

    private static int sample(int color) {
        int green = color >>> 8 & 255;
        int red = (color >>> 16 & 255) - green + 255;
        int blue = (color & 255) - green + 255;
        return luminance(color) << 20 | red << 10 | blue;
    }
}
