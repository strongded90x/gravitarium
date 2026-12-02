package studio.gravitarium.lab;

import java.util.Arrays;
import java.util.Random;

final class ParticleWorld {
    static final byte SAND = 1;
    static final byte WATER = 2;
    static final byte EMBER = 3;
    final int width, height;
    final boolean[] walls;
    final byte[] matter;
    final byte[] life;
    final Silhouette camera;
    private final int[] moved;
    private final Random random;
    private int tick;
    private int gravityX;
    private int gravityY = 1;
    private float emitterX = .5f;
    private float emitterY = .11f;
    private boolean emitterMoved;
    boolean flow = true;
    byte material = SAND;

    ParticleWorld(int width, int height, long seed) {
        this.width = width;
        this.height = height;
        walls = new boolean[width * height];
        matter = new byte[walls.length];
        life = new byte[walls.length];
        moved = new int[walls.length];
        camera = new Silhouette(width, height);
        random = new Random(seed);
    }

    void clear() {
        Arrays.fill(walls, false);
        Arrays.fill(matter, (byte) 0);
    }

    void gravity(float x, float y) {
        float longest = Math.max(Math.abs(x), Math.abs(y));
        if (longest < .14f) {
            gravityX = 0;
            gravityY = 1;
            return;
        }
        gravityX = Math.abs(x) < longest * .44f ? 0 : (x > 0 ? 1 : -1);
        gravityY = Math.abs(y) < longest * .44f ? 0 : (y > 0 ? 1 : -1);
    }

    float emitterX() { return emitterX; }
    float emitterY() { return emitterY; }

    void moveEmitter(float x, float y) {
        emitterMoved = true;
        emitterX = Math.max(.035f, Math.min(.965f, x));
        emitterY = Math.max(.035f, Math.min(.965f, y));
    }

    void use(byte next) {
        material = next;
        if (!emitterMoved) emitterY = next == EMBER ? .87f : .11f;
    }

    void wall(float ax, float ay, float bx, float by, float radius, boolean erase) {
        int left = Math.max(0, (int) Math.floor(Math.min(ax, bx) - radius));
        int right = Math.min(width - 1, (int) Math.ceil(Math.max(ax, bx) + radius));
        int top = Math.max(0, (int) Math.floor(Math.min(ay, by) - radius));
        int bottom = Math.min(height - 1, (int) Math.ceil(Math.max(ay, by) + radius));
        float xDelta = bx - ax;
        float yDelta = by - ay;
        float length = xDelta * xDelta + yDelta * yDelta;
        float radiusSquared = radius * radius;
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                float t = length == 0 ? 0 : ((x - ax) * xDelta + (y - ay) * yDelta) / length;
                t = Math.max(0, Math.min(1, t));
                float dx = x - ax - xDelta * t;
                float dy = y - ay - yDelta * t;
                if (dx * dx + dy * dy <= radiusSquared) {
                    int i = y * width + x;
                    walls[i] = !erase;
                    if (!erase) matter[i] = 0;
                }
            }
        }
    }

    void step() {
        tick++;
        int startY = gravityY < 0 ? 0 : height - 1;
        int endY = gravityY < 0 ? height : -1;
        int stepY = gravityY < 0 ? 1 : -1;
        boolean rightToLeft = gravityX == 0 ? (tick & 1) == 0 : gravityX > 0;
        int startX = rightToLeft ? width - 1 : 0;
        int endX = rightToLeft ? -1 : width;
        int stepX = rightToLeft ? -1 : 1;
        for (int y = startY; y != endY; y += stepY) {
            for (int x = startX; x != endX; x += stepX) {
                int i = y * width + x;
                byte kind = matter[i];
                if (kind == 0 || moved[i] == tick) continue;
                if (kind == EMBER && --life[i] <= 0) {
                    matter[i] = 0;
                    continue;
                }
                int tx = kind == EMBER ? -gravityX : gravityX;
                int ty = kind == EMBER ? -gravityY : gravityY;
                int side = ((x * 31 + y + tick) & 1) == 0 ? 1 : -1;
                int next = advance(i, x, y, tx, ty, side, kind);
                if (next >= 0 && kind == WATER) {
                    advance(next, next % width, next / width, tx, ty, -side, kind);
                }
            }
        }
        if (flow) emit();
    }

    private int advance(int i, int x, int y, int gx, int gy, int side, byte kind) {
        int sx = -gy * side;
        int sy = gx * side;
        int result;
        if (camera.solid[i]) {
            result = move(i, x, y, -gx, -gy);
            if (result == -2) result = move(i, x, y, sx, sy);
            if (result == -2) result = move(i, x, y, -sx, -sy);
            return result;
        }
        if (kind == EMBER && (life[i] & 3) == 0) {
            result = move(i, x, y, sx, sy);
            if (result != -2) return result;
        }
        result = move(i, x, y, gx, gy);
        if (result != -2) return result;
        result = move(i, x, y, Integer.signum(gx + sx), Integer.signum(gy + sy));
        if (result != -2) return result;
        result = move(i, x, y, Integer.signum(gx - sx), Integer.signum(gy - sy));
        if (result != -2 || kind == SAND) return result;
        result = move(i, x, y, sx, sy);
        return result != -2 ? result : move(i, x, y, -sx, -sy);
    }

    // A blocked move returns -2. Leaving the open field removes the particle and returns -1.
    private int move(int from, int x, int y, int dx, int dy) {
        int nx = x + dx;
        int ny = y + dy;
        if (nx < 0 || nx >= width || ny < 0 || ny >= height) {
            matter[from] = 0;
            return -1;
        }
        int to = ny * width + nx;
        if (filled(to)) return -2;
        if (dx != 0 && dy != 0 && filled(y * width + nx) && filled(ny * width + x)) return -2;
        matter[to] = matter[from];
        life[to] = life[from];
        moved[to] = tick;
        matter[from] = 0;
        return to;
    }

    private boolean filled(int i) {
        return walls[i] || camera.solid[i] || matter[i] != 0;
    }

    private void emit() {
        int centerX = Math.round(emitterX * (width - 1));
        int centerY = Math.round(emitterY * (height - 1));
        int amount = material == SAND ? 6 : material == WATER ? 10 : 8;
        for (int count = 0; count < amount; count++) {
            int x = centerX + random.nextInt(17) - 8;
            int y = centerY + random.nextInt(7) - 3;
            if (x < 0 || x >= width || y < 0 || y >= height) continue;
            int i = y * width + x;
            if (filled(i)) continue;
            matter[i] = material;
            life[i] = material == EMBER ? (byte) (38 + random.nextInt(58)) : 0;
        }
    }
}
