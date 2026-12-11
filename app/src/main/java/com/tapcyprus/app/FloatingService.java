package com.tapcyprus.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;

public class FloatingService extends Service {

    private static final String CHANNEL_ID = "tap_cyprus_channel";
    private static final int NOTIFICATION_ID = 1001;

    private WindowManager windowManager;
    private View floatingView;
    private WindowManager.LayoutParams params;

    private ImageView cyprusImage;
    private ImageView spriteView;
    private FrameLayout wheelContainer;
    private FrameLayout cyprusContainer;
    private View onlineDot;

    private boolean menuOpen = false;
    private boolean animPlaying = false;
    private SpriteAnimator spriteAnimator;
    private Handler handler;

    // Drag tracking
    private int initialX, initialY;
    private float initialTouchX, initialTouchY;
    private boolean moved = false;

    // Screen size
    private int screenWidth, screenHeight;

    // Categories with their clip sets
    private static final String[][] CATEGORY_CLIPS = {
        {"bend-over-sprite.webp", "bend-over-side-sprite.webp"},  // Bend
        {"blow-kiss-sprite.webp"},                                  // Kiss
        {"walking-sprite.webp", "walking-2-sprite.webp"},          // Walk
        {"sit-shoe-on-sprite.webp", "sit-shoe-2-sprite.webp"},    // Sit
        {"pointing-sprite.webp"},                                   // Point
        {},  // Sweet Talk (no clips yet)
        {},  // Spicy (locked)
        {},  // Pillow Talk (locked)
        {},  // Chat (locked)
        {},  // Sleep (dismiss)
    };

    private static final String[] CATEGORY_NAMES = {
        "Bend", "Kiss", "Walk", "Sit", "Point",
        "Sweet Talk", "Spicy", "Pillow Talk", "Chat", "Sleep"
    };

    private static final String[] CATEGORY_ICONS = {
        "🍑", "💋", "🚶", "👠", "👉",
        "💙", "🌶️", "🔥", "💬", "🛏️"
    };

    private static final boolean[] CATEGORY_LOCKED = {
        false, false, false, false, false,
        false, true, true, true, false
    };

    // Frame counts for each sprite sheet
    private static final int[] FRAME_COUNTS = {31, 31, 26, 26, 26, 31, 27, 26};
    private static final int[] COL_COUNTS =   { 6,  6,  6,  6,  6,  6,  6,  6};
    private static final int[] ROW_COUNTS =   { 6,  6,  5,  5,  5,  6,  5,  5};

    // All sprite sheets use 225x400 frame size
    private static final int FRAME_W = 225;
    private static final int FRAME_H = 400;
    private static final int FPS = 10;

    private int[] categoryIndex = new int[CATEGORY_CLIPS.length];

    private View[] wheelButtons;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());

        createNotificationChannel();
        startForeground(NOTIFICATION_ID, buildNotification());

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        screenWidth = dm.widthPixels;
        screenHeight = dm.heightPixels;

        int layoutType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;

        params = new WindowManager.LayoutParams(
            dpToPx(140),
            dpToPx(220),
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = screenWidth - dpToPx(160);
        params.y = screenHeight - dpToPx(300);

        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_widget, null);

        cyprusImage = floatingView.findViewById(R.id.cyprus_image);
        spriteView = floatingView.findViewById(R.id.sprite_view);
        wheelContainer = floatingView.findViewById(R.id.wheel_container);
        cyprusContainer = floatingView.findViewById(R.id.cyprus_container);
        onlineDot = floatingView.findViewById(R.id.online_dot);

        // Load standing image from assets
        loadCyprusImage();

        // Set up sprite animator
        spriteAnimator = new SpriteAnimator(spriteView, handler);

        // Build the wheel menu buttons
        buildWheelMenu();

        // Touch listener for drag + tap
        floatingView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = params.x;
                        initialY = params.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        moved = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - initialTouchX;
                        float dy = event.getRawY() - initialTouchY;
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                            moved = true;
                        }
                        params.x = initialX + (int) dx;
                        params.y = initialY + (int) dy;
                        try {
                            windowManager.updateViewLayout(floatingView, params);
                        } catch (Exception ignored) {}
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!moved && !animPlaying) {
                            if (menuOpen) {
                                closeMenu();
                            } else {
                                openMenu();
                            }
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(floatingView, params);
    }

    private void loadCyprusImage() {
        try {
            InputStream is = getAssets().open("cyprus-widget.png");
            Bitmap bmp = BitmapFactory.decodeStream(is);
            is.close();
            cyprusImage.setImageBitmap(bmp);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void buildWheelMenu() {
        wheelButtons = new View[CATEGORY_NAMES.length];
        float arcStart = -100f;
        float arcEnd = 100f;
        float radius = dpToPx(140);
        int btnSize = dpToPx(64);
        int count = CATEGORY_NAMES.length;

        for (int i = 0; i < count; i++) {
            final int idx = i;
            float angle = arcStart + (arcEnd - arcStart) * ((float) i / (count - 1));
            double rad = Math.toRadians(angle);
            float bx = (float) (-Math.cos(rad) * radius) + dpToPx(180);
            float by = (float) (Math.sin(rad) * radius) + dpToPx(180);

            FrameLayout btn = new FrameLayout(this);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(btnSize, btnSize);
            lp.leftMargin = (int) bx;
            lp.topMargin = (int) by;
            btn.setLayoutParams(lp);

            // Sleep button gets a special purple/blue background
            if (i == 9) {
                btn.setBackground(getDrawable(R.drawable.wheel_button_sleep));
            } else {
                btn.setBackground(getDrawable(
                    CATEGORY_LOCKED[i] ? R.drawable.wheel_button_locked : R.drawable.wheel_button_free
                ));
            }

            // Icon + label as a text view — bigger text for readability
            TextView tv = new TextView(this);
            tv.setText(CATEGORY_ICONS[i] + "\n" + CATEGORY_NAMES[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tv.setTextColor(0xFFFFFFFF);
            tv.setGravity(Gravity.CENTER);
            tv.setLineSpacing(0, 0.9f);
            // Dark shadow so text is readable on any background
            tv.setShadowLayer(4f, 1f, 1f, 0xFF000000);
            FrameLayout.LayoutParams tvLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            );
            btn.addView(tv, tvLp);

            // Lock badge for locked buttons
            if (CATEGORY_LOCKED[i]) {
                TextView lock = new TextView(this);
                lock.setText("🔒");
                lock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8);
                lock.setGravity(Gravity.CENTER);
                FrameLayout.LayoutParams lockLp = new FrameLayout.LayoutParams(
                    dpToPx(18), dpToPx(18)
                );
                lockLp.gravity = Gravity.TOP | Gravity.END;
                lock.setBackground(getDrawable(R.drawable.lock_badge));
                btn.addView(lock, lockLp);
            }

            btn.setOnClickListener(v -> onWheelButtonClick(idx));
            btn.setAlpha(0f);
            btn.setScaleX(0f);
            btn.setScaleY(0f);

            wheelContainer.addView(btn);
            wheelButtons[i] = btn;
        }
    }

    private void openMenu() {
        if (menuOpen || animPlaying) return;
        menuOpen = true;

        // Expand the floating view to accommodate the bigger menu
        params.width = dpToPx(420);
        params.height = dpToPx(420);
        params.x = params.x - dpToPx(140);
        params.y = params.y - dpToPx(100);
        try {
            windowManager.updateViewLayout(floatingView, params);
        } catch (Exception ignored) {}

        wheelContainer.setVisibility(View.VISIBLE);
        for (int i = 0; i < wheelButtons.length; i++) {
            View btn = wheelButtons[i];
            btn.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(i * 40L)
                .setDuration(200)
                .start();
        }
    }

    private void closeMenu() {
        if (!menuOpen) return;
        menuOpen = false;

        for (int i = 0; i < wheelButtons.length; i++) {
            View btn = wheelButtons[i];
            btn.animate()
                .alpha(0f)
                .scaleX(0f)
                .scaleY(0f)
                .setDuration(150)
                .start();
        }

        handler.postDelayed(() -> {
            wheelContainer.setVisibility(View.GONE);
            // Shrink back to idle size
            params.width = dpToPx(140);
            params.height = dpToPx(220);
            params.x = params.x + dpToPx(140);
            params.y = params.y + dpToPx(100);
            try {
                windowManager.updateViewLayout(floatingView, params);
            } catch (Exception ignored) {}
        }, 200);
    }

    private void onWheelButtonClick(int categoryIdx) {
        closeMenu();

        // Sleep button — pop her to bed
        if (categoryIdx == 9) {
            Toast.makeText(this, "Good night, handsome 💋", Toast.LENGTH_SHORT).show();
            handler.postDelayed(() -> stopSelf(), 500);
            return;
        }

        if (CATEGORY_LOCKED[categoryIdx]) {
            if (categoryIdx == 8) {
                // Chat button — could open a web view
                Toast.makeText(this, "Chat coming soon!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Unlock for $7/mo", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        String[] clips = CATEGORY_CLIPS[categoryIdx];
        if (clips.length == 0) {
            Toast.makeText(this, "Coming soon!", Toast.LENGTH_SHORT).show();
            return;
        }

        // Cycle through clips
        int clipIdx = categoryIndex[categoryIdx] % clips.length;
        categoryIndex[categoryIdx]++;
        String spriteFile = clips[clipIdx];

        // Find the frame config for this sprite
        int frameCount = 26;
        int cols = 6;
        int rows = 5;

        // Map sprite file to config
        if (spriteFile.contains("bend-over-side")) { frameCount = 31; cols = 6; rows = 6; }
        else if (spriteFile.contains("bend-over")) { frameCount = 31; cols = 6; rows = 6; }
        else if (spriteFile.contains("walking-2")) { frameCount = 26; cols = 6; rows = 5; }
        else if (spriteFile.contains("walking")) { frameCount = 26; cols = 6; rows = 5; }
        else if (spriteFile.contains("blow-kiss")) { frameCount = 26; cols = 6; rows = 5; }
        else if (spriteFile.contains("sit-shoe-2")) { frameCount = 27; cols = 6; rows = 5; }
        else if (spriteFile.contains("sit-shoe-on")) { frameCount = 31; cols = 6; rows = 6; }
        else if (spriteFile.contains("pointing")) { frameCount = 26; cols = 6; rows = 5; }

        playAnimation(spriteFile, frameCount, cols, rows);
    }

    private void playAnimation(String assetFile, int frameCount, int cols, int rows) {
        if (animPlaying) return;
        animPlaying = true;

        try {
            InputStream is = getAssets().open(assetFile);
            Bitmap sheet = BitmapFactory.decodeStream(is);
            is.close();

            // Scale up the floating view for the animation (1.8x bigger)
            int scaledW = dpToPx(252);  // 140 * 1.8
            int scaledH = dpToPx(396);  // 220 * 1.8
            int offsetX = (scaledW - dpToPx(140)) / 2;
            int offsetY = (scaledH - dpToPx(220)) / 2;

            params.width = scaledW;
            params.height = scaledH;
            params.x = params.x - offsetX;
            params.y = params.y - offsetY;
            try {
                windowManager.updateViewLayout(floatingView, params);
            } catch (Exception ignored) {}

            // Hide the green online dot during animation
            onlineDot.setVisibility(View.GONE);

            // Resize the cyprus container to match the scaled-up size
            FrameLayout.LayoutParams containerLp = (FrameLayout.LayoutParams) cyprusContainer.getLayoutParams();
            containerLp.width = scaledW;
            containerLp.height = scaledH;
            cyprusContainer.setLayoutParams(containerLp);

            // Resize the sprite view to fill the scaled-up container
            FrameLayout.LayoutParams spriteLp = (FrameLayout.LayoutParams) spriteView.getLayoutParams();
            spriteLp.width = scaledW;
            spriteLp.height = scaledH;
            spriteView.setLayoutParams(spriteLp);
            spriteView.setScaleType(ImageView.ScaleType.FIT_CENTER);

            cyprusImage.setVisibility(View.INVISIBLE);
            spriteView.setVisibility(View.VISIBLE);

            // Use the scaled-up size for animation display
            int displayH = scaledH;
            float scale = (float) displayH / FRAME_H;
            int displayW = (int) (FRAME_W * scale);

            spriteAnimator.play(sheet, frameCount, cols, rows, FRAME_W, FRAME_H,
                displayW, displayH, FPS, () -> {
                    animPlaying = false;
                    spriteView.setVisibility(View.GONE);
                    cyprusImage.setVisibility(View.VISIBLE);

                    // Restore the green online dot
                    onlineDot.setVisibility(View.VISIBLE);

                    // Restore container to wrap_content
                    FrameLayout.LayoutParams restoreContainerLp = (FrameLayout.LayoutParams) cyprusContainer.getLayoutParams();
                    restoreContainerLp.width = FrameLayout.LayoutParams.WRAP_CONTENT;
                    restoreContainerLp.height = FrameLayout.LayoutParams.WRAP_CONTENT;
                    cyprusContainer.setLayoutParams(restoreContainerLp);

                    // Restore sprite view to idle size
                    FrameLayout.LayoutParams restoreLp = (FrameLayout.LayoutParams) spriteView.getLayoutParams();
                    restoreLp.width = dpToPx(120);
                    restoreLp.height = dpToPx(200);
                    spriteView.setLayoutParams(restoreLp);
                    spriteView.setScaleType(ImageView.ScaleType.MATRIX);

                    // Scale back down to idle size
                    int restoreOffsetX = (params.width - dpToPx(140)) / 2;
                    int restoreOffsetY = (params.height - dpToPx(220)) / 2;
                    params.width = dpToPx(140);
                    params.height = dpToPx(220);
                    params.x = params.x + restoreOffsetX;
                    params.y = params.y + restoreOffsetY;
                    try {
                        windowManager.updateViewLayout(floatingView, params);
                    } catch (Exception ignored) {}
                });

        } catch (IOException e) {
            animPlaying = false;
            e.printStackTrace();
        }
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        );
        channel.setShowBadge(false);
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        Intent intent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pi)
            .setOngoing(true)
            .build();
    }

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()
        );
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (floatingView != null) {
            try {
                windowManager.removeView(floatingView);
            } catch (Exception ignored) {}
        }
        if (spriteAnimator != null) {
            spriteAnimator.stop();
        }
    }
}
