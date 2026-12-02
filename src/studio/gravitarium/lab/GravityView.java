package studio.gravitarium.lab;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

final class GravityView extends View {
    private static final int WIDTH = 132;
    private static final int HEIGHT = 176;
    private static final int SAND = 0xffffca7a;
    private static final int RAIN = 0xff88def0;
    private static final int EMBER = 0xffff9179;
    private static final long STEP = 20_000_000;
    private final ParticleWorld world = new ParticleWorld(WIDTH, HEIGHT, System.nanoTime());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cameraPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint pixels = new Paint();
    private final Bitmap grid = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
    private final int[] colors = new int[WIDTH * HEIGHT];
    private final int[] cameraGrid = new int[colors.length];
    private final RectF stage = new RectF();
    private final RectF cameraBounds = new RectF();
    private final Path clip = new Path();
    private final Path shape = new Path();
    private final float density;
    private Bitmap background;
    private Bitmap camera;
    private boolean running;
    private boolean erasing;
    private boolean cameraMode;
    private boolean hasReference;
    private boolean movingSource;
    private int finger = -1;
    private float lastX, lastY;
    private long previous;

    GravityView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        pixels.setFilterBitmap(false);
        ColorMatrix grade = new ColorMatrix();
        grade.setSaturation(.23f);
        cameraPaint.setColorFilter(new ColorMatrixColorFilter(grade));
        setContentDescription("Песочница. Нарисуйте преграду пальцем. Кольцо — подвижный источник частиц.");
        setSource(false);
    }

    void setRunning(boolean value) {
        running = value;
        previous = 0;
        invalidate();
    }

    void setSource(boolean cameraMode) {
        this.cameraMode = cameraMode;
        camera = null;
        hasReference = false;
        world.camera.reset();
        world.clear();
        if (!cameraMode) seedWalls();
        invalidate();
    }

    void stopCamera() {
        camera = null;
        hasReference = false;
        world.camera.reset();
        invalidate();
    }

    void frame(int[] data, int width, int height) {
        if (camera == null || camera.getWidth() != width || camera.getHeight() != height) {
            camera = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            camera.setHasAlpha(false);
        }
        camera.setPixels(data, 0, width, 0, 0, width, height);
        float scale = Math.max(getWidth() / (float) width, getHeight() / (float) height);
        if (scale <= 0) return;
        float sw = width * scale;
        float sh = height * scale;
        cameraBounds.set((getWidth() - sw) / 2, (getHeight() - sh) / 2,
            (getWidth() + sw) / 2, (getHeight() + sh) / 2);
        for (int y = 0; y < HEIGHT; y++) {
            int sy = Math.max(0, Math.min(height - 1, (int) (((y + .5f) * getHeight() / HEIGHT - cameraBounds.top) / scale)));
            for (int x = 0; x < WIDTH; x++) {
                int sx = Math.max(0, Math.min(width - 1, (int) (((x + .5f) * getWidth() / WIDTH - cameraBounds.left) / scale)));
                cameraGrid[y * WIDTH + x] = data[sy * width + sx];
            }
        }
        if (hasReference) world.camera.update(cameraGrid);
        invalidate();
    }

    boolean captureReference() {
        if (camera == null) return false;
        world.camera.capture(cameraGrid);
        hasReference = true;
        invalidate();
        return true;
    }

    void gravity(float x, float y) {
        world.gravity(x, y);
    }

    void use(byte type) {
        world.use(type);
        invalidate();
    }

    void setFlow(boolean value) {
        world.flow = value;
        invalidate();
    }

    void setErasing(boolean value) {
        erasing = value;
        invalidate();
    }

    void clear() {
        world.clear();
        invalidate();
    }

    private void seedWalls() {
        ridge(.17f, .30f, .42f, .42f);
        ridge(.42f, .42f, .56f, .44f);
        ridge(.83f, .41f, .64f, .54f);
        ridge(.64f, .54f, .42f, .56f);
        ridge(.15f, .62f, .23f, .73f);
        ridge(.23f, .73f, .40f, .79f);
        ridge(.40f, .79f, .55f, .81f);
        ridge(.55f, .81f, .71f, .77f);
        ridge(.71f, .77f, .82f, .66f);
    }

    private void ridge(float ax, float ay, float bx, float by) {
        world.wall(ax * WIDTH, ay * HEIGHT, bx * WIDTH, by * HEIGHT, 2.1f, false);
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        stage.set(0, 0, width, height);
        clip.reset();
        clip.addRoundRect(stage, 21 * density, 21 * density, Path.Direction.CW);
        background = null;
        if (cameraMode) stopCamera();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() == 0 || getHeight() == 0) return;
        long now = SystemClock.elapsedRealtimeNanos();
        if (running) {
            if (previous == 0 || now - previous > 3 * STEP) previous = now - STEP;
            while (now - previous >= STEP) {
                world.step();
                previous += STEP;
            }
        }

        canvas.save();
        canvas.clipPath(clip);
        if (cameraMode && camera != null) {
            canvas.drawBitmap(camera, null, cameraBounds, cameraPaint);
            canvas.drawColor(0x56070a16);
        } else {
            if (background == null) background = drawBackground();
            canvas.drawBitmap(background, 0, 0, null);
        }
        buildGrid();
        canvas.drawBitmap(grid, null, stage, pixels);
        drawEmitter(canvas, now);
        canvas.restore();
        if (running) postInvalidateOnAnimation();
    }

    private Bitmap drawBackground() {
        Bitmap sky = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sky);
        float w = getWidth(), h = getHeight();
        paint.setShader(new LinearGradient(0, 0, w * .65f, h,
            new int[]{0xff191831, 0xff212043, 0xff171c37}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(stage, paint);
        paint.setShader(null);
        Random stars = new Random(53);
        for (int i = 0; i < 220; i++) {
            paint.setColor(i % 9 == 0 ? 0x80d7cbff : 0x4a9b91c7);
            float dot = i % 9 == 0 ? 1.15f : .68f;
            canvas.drawCircle(stars.nextFloat() * w, stars.nextFloat() * h, dot * density, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.65f * density);
        paint.setColor(0x4f8b80bb);
        for (int ring = 0; ring < 4; ring++) {
            float inset = ring * .057f * w;
            canvas.drawOval(w * .11f + inset, h * .22f + inset, w * .89f - inset, h * .74f - inset, paint);
        }
        canvas.drawLine(w * .5f, h * .15f, w * .5f, h * .93f, paint);
        canvas.drawLine(w * .075f, h * .48f, w * .925f, h * .48f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xff1a1d38);
        shape.reset();
        shape.moveTo(0, h * .89f);
        shape.lineTo(w * .14f, h * .83f);
        shape.lineTo(w * .28f, h * .9f);
        shape.lineTo(w * .46f, h * .84f);
        shape.lineTo(w * .74f, h * .91f);
        shape.lineTo(w * .9f, h * .85f);
        shape.lineTo(w, h * .88f);
        shape.lineTo(w, h);
        shape.lineTo(0, h);
        shape.close();
        canvas.drawPath(shape, paint);
        return sky;
    }

    private void buildGrid() {
        byte[] matter = world.matter;
        boolean[] wall = world.walls;
        boolean[] real = world.camera.solid;
        for (int i = 0; i < colors.length; i++) {
            int color = 0;
            int shade = (i * 739 + i / WIDTH * 37) ^ (i >>> 4);
            if (wall[i]) {
                color = i < WIDTH || !wall[i - WIDTH] ? 0xffb8a8fa : 0xff635a92;
            } else if (real[i]) {
                boolean edge = i < WIDTH || !real[i - WIDTH] || i + WIDTH >= colors.length ||
                    !real[i + WIDTH] || i % WIDTH == 0 || !real[i - 1] || i % WIDTH == WIDTH - 1 || !real[i + 1];
                color = edge ? 0xff8cead8 : 0x3335d6ba;
            } else if (matter[i] == ParticleWorld.SAND) {
                color = (shade & 7) == 1 ? 0xffffe1a1 : (shade & 7) == 4 ? 0xffeaa35f : SAND;
            } else if (matter[i] == ParticleWorld.WATER) {
                color = (shade & 7) == 2 ? 0xffc7f8ff : RAIN;
            } else if (matter[i] == ParticleWorld.EMBER) {
                color = world.life[i] > 45 ? EMBER : 0xffc46a90;
            }
            colors[i] = color;
        }
        grid.setPixels(colors, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
    }

    private void drawEmitter(Canvas canvas, long now) {
        float x = world.emitterX() * getWidth();
        float y = world.emitterY() * getHeight();
        int color = world.material == ParticleWorld.WATER ? RAIN : world.material == ParticleWorld.EMBER ? EMBER : SAND;
        paint.setColor(0xe5222038);
        canvas.drawCircle(x, y, 10 * density, paint);
        paint.setColor(world.flow ? color : 0xffb3a8d5);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f * density);
        canvas.drawCircle(x, y, 11 * density, paint);
        float pulse = world.flow ? (now % 900_000_000L) / 900_000_000f : 0;
        paint.setAlpha(145 - (int) (pulse * 110));
        canvas.drawCircle(x, y, (16 + pulse * 7) * density, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        canvas.drawCircle(x, y, 3 * density, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int index = event.getActionIndex();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                finger = event.getPointerId(0);
                float sourceDistance = (float) Math.hypot(event.getX() - world.emitterX() * getWidth(),
                    event.getY() - world.emitterY() * getHeight());
                movingSource = !erasing && sourceDistance < 28 * density;
                lastX = event.getX() * WIDTH / getWidth();
                lastY = event.getY() * HEIGHT / getHeight();
                drag(event.getX(), event.getY());
                break;
            case MotionEvent.ACTION_MOVE:
                index = event.findPointerIndex(finger);
                if (index >= 0) {
                    for (int i = 0; i < event.getHistorySize(); i++) {
                        drag(event.getHistoricalX(index, i), event.getHistoricalY(index, i));
                    }
                    drag(event.getX(index), event.getY(index));
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(index) == finger) endGesture();
                break;
            case MotionEvent.ACTION_CANCEL:
                endGesture();
                break;
            default:
                break;
        }
        return true;
    }

    private void drag(float x, float y) {
        if (movingSource) {
            world.moveEmitter(x / getWidth(), y / getHeight());
        } else {
            float gx = x * WIDTH / getWidth(), gy = y * HEIGHT / getHeight();
            world.wall(lastX, lastY, gx, gy, erasing ? 6 : 2.25f, erasing);
            lastX = gx;
            lastY = gy;
        }
        invalidate();
    }

    private void endGesture() {
        finger = -1;
        movingSource = false;
        getParent().requestDisallowInterceptTouchEvent(false);
    }
}
