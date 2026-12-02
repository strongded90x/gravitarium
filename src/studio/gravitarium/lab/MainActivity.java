package studio.gravitarium.lab;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.Surface;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity implements CameraFeed.Listener, SensorEventListener {
    private static final int BG = 0xff131323;
    private static final int INK = 0xfff2edf8;
    private static final int MUTED = 0xffbbb4d0;
    private static final int PANEL = 0xff292642;
    private static final int LILAC = 0xffc8b8ff;
    private static final int[] COLORS = {0xffffce80, 0xff9de9ef, 0xffffa895};
    private static final String[] MATERIALS = {"Песок", "Дождь", "Искры"};
    private static final String DEMO_HINT = "Нарисуй преграду пальцем или перетащи светящееся кольцо.";
    private static final int CAMERA_PERMISSION = 1;
    private GravityView field;
    private CameraFeed feed;
    private SensorManager sensors;
    private Sensor tiltSensor;
    private Button cameraButton;
    private Button fieldAction;
    private Button eraser;
    private Button flow;
    private TextView hint;
    private final Button[] materials = new Button[3];
    private boolean resumed;
    private boolean cameraMode;
    private boolean calibrated;
    private boolean expectedPermission;
    private boolean tilt = true;
    private boolean flowOn = true;
    private boolean erase;
    private byte material = ParticleWorld.SAND;
    private float gx, gy;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarContrastEnforced(false);
        getWindow().setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);
        feed = new CameraFeed(this, this);
        sensors = getSystemService(SensorManager.class);
        tiltSensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
        if (tiltSensor == null) tiltSensor = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        makeScreen();
    }

    private void makeScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page);
        page.setOnApplyWindowInsetsListener((view, insets) -> {
            var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(dp(20) + safe.left, dp(11) + safe.top, dp(20) + safe.right, dp(11) + safe.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(scroll);

        LinearLayout header = row();
        TextView mark = text("◉  ПЕСОЧНИЦА", 10, LILAC, Typeface.MONOSPACE);
        mark.setLetterSpacing(.10f);
        header.addView(mark, new LinearLayout.LayoutParams(0, -2, 1));
        cameraButton = button("Камера");
        style(cameraButton, LILAC);
        cameraButton.setOnClickListener(view -> toggleCamera());
        header.addView(cameraButton, new LinearLayout.LayoutParams(-2, dp(48)));
        page.addView(header);

        TextView title = text("Гравитариум", 46, INK, Typeface.create("serif", Typeface.NORMAL));
        title.setAccessibilityHeading(true);
        title.setMaxLines(1);
        title.setLetterSpacing(-.047f);
        title.setAutoSizeTextTypeUniformWithConfiguration(27, 46, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        page.addView(title, new LinearLayout.LayoutParams(-1, dp(60)));

        hint = text(DEMO_HINT, 14, MUTED, Typeface.DEFAULT);
        hint.setLines(2);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.bottomMargin = dp(10);
        page.addView(hint, hintParams);

        FrameLayout stage = new FrameLayout(this);
        field = new GravityView(this);
        stage.addView(field, new FrameLayout.LayoutParams(-1, -1));
        fieldAction = button("Наклон");
        fieldAction.setOnClickListener(view -> {
            if (cameraMode) calibrate();
            else {
                tilt = !tilt;
                updateFieldAction();
                registerTilt();
            }
        });
        FrameLayout.LayoutParams overlay = new FrameLayout.LayoutParams(-2, dp(48), Gravity.TOP | Gravity.START);
        overlay.leftMargin = dp(10);
        overlay.topMargin = dp(10);
        stage.addView(fieldAction, overlay);
        page.addView(stage, new LinearLayout.LayoutParams(-1, dp(235), 1));

        LinearLayout medium = row();
        for (int i = 0; i < MATERIALS.length; i++) {
            final byte choice = (byte) (i + 1);
            materials[i] = button(MATERIALS[i]);
            materials[i].setOnClickListener(view -> {
                material = choice;
                field.use(choice);
                updateMaterials();
            });
            addControl(medium, materials[i], i < MATERIALS.length - 1);
        }
        LinearLayout.LayoutParams mediumParams = new LinearLayout.LayoutParams(-1, -2);
        mediumParams.topMargin = dp(12);
        page.addView(medium, mediumParams);

        LinearLayout actions = row();
        eraser = button("Ластик");
        eraser.setOnClickListener(view -> toggleEraser());
        flow = button("Пауза потока");
        flow.setOnClickListener(view -> {
            flowOn = !flowOn;
            field.setFlow(flowOn);
            flow.setText(flowOn ? "Пауза потока" : "Пустить поток");
            style(flow, flowOn ? 0 : LILAC);
        });
        Button clear = button("Очистить");
        clear.setOnClickListener(view -> field.clear());
        addControl(actions, eraser, true);
        addControl(actions, flow, true);
        addControl(actions, clear, false);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, -2);
        actionParams.topMargin = dp(7);
        page.addView(actions, actionParams);

        updateMaterials();
        updateFieldAction();
    }

    private void updateMaterials() {
        for (int i = 0; i < materials.length; i++) {
            boolean selected = material == i + 1;
            materials[i].setSelected(selected);
            materials[i].setStateDescription(selected ? "Выбрано" : null);
            style(materials[i], selected ? COLORS[i] : 0);
        }
    }

    private void toggleEraser() {
        erase = !erase;
        field.setErasing(erase);
        eraser.setSelected(erase);
        eraser.setStateDescription(erase ? "Включён" : "Выключен");
        style(eraser, erase ? LILAC : 0);
    }

    private void updateFieldAction() {
        fieldAction.setText(cameraMode ? (calibrated ? "Переснять фон" : "Снять фон") : "Наклон");
        fieldAction.setSelected(cameraMode ? !calibrated : tilt);
        fieldAction.setStateDescription(cameraMode ? null : (tilt ? "Включён" : "Выключен"));
        fieldAction.setEnabled(cameraMode || tiltSensor != null);
        style(fieldAction, cameraMode ? (calibrated ? 0 : LILAC) : (tilt && tiltSensor != null ? LILAC : 0));
    }

    private void calibrate() {
        if (!field.captureReference()) return;
        calibrated = true;
        hint.setText("Поднеси руку в кадр. Неподвижный телефон точнее видит силуэт.");
        updateFieldAction();
    }

    private void toggleCamera() {
        if (cameraMode) {
            enterCamera(false);
        } else if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            enterCamera(true);
        } else if (getPreferences(MODE_PRIVATE).getBoolean("denied", false) &&
            !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } else {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION);
        }
    }

    private void enterCamera(boolean enabled) {
        feed.stop();
        cameraMode = enabled;
        calibrated = false;
        field.setSource(enabled);
        cameraButton.setText(enabled ? "Демо" : "Камера");
        updateFieldAction();
        registerTilt();
        if (enabled) startCamera();
        else {
            hint.setText(DEMO_HINT);
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void startCamera() {
        if (!resumed || !cameraMode) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            enterCamera(false);
            return;
        }
        calibrated = false;
        updateFieldAction();
        fieldAction.setEnabled(false);
        hint.setText("Открываю камеру…");
        int rotation = switch (getDisplay().getRotation()) {
            case Surface.ROTATION_90 -> 90;
            case Surface.ROTATION_180 -> 180;
            case Surface.ROTATION_270 -> 270;
            default -> 0;
        };
        feed.start(rotation);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override public void frame(int[] pixels, int width, int height, long time) {
        if (!resumed || !cameraMode) return;
        field.frame(pixels, width, height);
        if (!fieldAction.isEnabled()) {
            fieldAction.setEnabled(true);
            hint.setText("Наведи камеру на пустой фон и нажми «Снять фон».");
        }
    }

    @Override public void unavailable() {
        if (!resumed || !cameraMode) return;
        enterCamera(false);
        hint.setText("Камера недоступна. Преграды можно рисовать пальцем.");
    }

    @Override public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        super.onRequestPermissionsResult(request, names, results);
        if (request != CAMERA_PERMISSION || results.length == 0) return;
        expectedPermission = results[0] == PackageManager.PERMISSION_GRANTED;
        if (!expectedPermission) getPreferences(MODE_PRIVATE).edit().putBoolean("denied", true).apply();
        if (resumed && expectedPermission) {
            expectedPermission = false;
            enterCamera(true);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        field.setRunning(true);
        if (expectedPermission) {
            expectedPermission = false;
            enterCamera(true);
        } else {
            registerTilt();
            startCamera();
        }
    }

    @Override protected void onPause() {
        resumed = false;
        sensors.unregisterListener(this);
        field.setRunning(false);
        feed.stop();
        field.stopCamera();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.onPause();
    }

    @Override protected void onDestroy() {
        feed.dispose();
        super.onDestroy();
    }

    private void registerTilt() {
        sensors.unregisterListener(this);
        gx = gy = 0;
        field.gravity(0, 1);
        if (resumed && tilt && !cameraMode && tiltSensor != null) {
            sensors.registerListener(this, tiltSensor, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    @Override public void onSensorChanged(SensorEvent event) {
        float x = -event.values[0] / SensorManager.GRAVITY_EARTH;
        float y = event.values[1] / SensorManager.GRAVITY_EARTH;
        switch (getDisplay().getRotation()) {
            case Surface.ROTATION_90: { float previous = x; x = -y; y = previous; break; }
            case Surface.ROTATION_180: x = -x; y = -y; break;
            case Surface.ROTATION_270: { float previous = x; x = y; y = -previous; break; }
            default: break;
        }
        gx += (x - gx) * .18f;
        gy += (y - gy) * .18f;
        field.gravity(gx, gy);
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private void addControl(LinearLayout row, Button button, boolean gap) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(0, dp(48), 1);
        if (gap) layout.rightMargin = dp(7);
        row.addView(button, layout);
    }

    private TextView text(String value, int size, int color, Typeface face) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTypeface(face);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        return view;
    }

    private Button button(String value) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(value);
        button.setTextSize(13);
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setPadding(dp(12), 0, dp(12), 0);
        button.setStateListAnimator(null);
        style(button, 0);
        return button;
    }

    private void style(Button button, int selected) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(selected == 0 ? PANEL : selected);
        background.setCornerRadius(dp(13));
        if (selected == 0) background.setStroke(dp(1), 0xff423958);
        button.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
            new int[]{0xff938ba1, selected == 0 ? INK : BG}));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x25ffffff), background, null));
    }
}
