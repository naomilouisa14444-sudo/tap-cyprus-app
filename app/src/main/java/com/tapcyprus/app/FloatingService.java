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
import android.net.Uri;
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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;

import java.io.IOException;
import java.io.InputStream;
import java.util.Random;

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
    private boolean chatOpen = false;
    private SpriteAnimator spriteAnimator;
    private Handler handler;

    private View chatView;
    private WindowManager.LayoutParams chatParams;
    private LinearLayout chatMessages;
    private ScrollView chatScroll;
    private Random random = new Random();

    private ToyControlGame toyControlGame;
    private TokenPurchasePanel tokenPurchasePanel;

    private int initialX, initialY;
    private float initialTouchX, initialTouchY;
    private boolean moved = false;

    private int screenWidth, screenHeight;

    private static final String[][] CATEGORY_CLIPS = {
        {"bend-over-sprite.webp", "bend-over-side-sprite.webp"},
        {"blow-kiss-sprite.webp"},
        {"walking-sprite.webp", "walking-2-sprite.webp"},
        {"sit-shoe-on-sprite.webp", "sit-shoe-2-sprite.webp"},
        {"pointing-sprite.webp"},
        {}, {}, {}, {}, {},
    };

    private static final String[] CATEGORY_NAMES = {
        "Bend", "Kiss", "Walk", "Sit", "Point",
        "Chat", "NYE Drop", "Surprise", "Boom", "Sleep"
    };

    private static final String[] CATEGORY_ICONS = {
        "\u2728", "\uD83D\uDC8B", "\uD83D\uDEB6", "\uD83D\uDC60", "\uD83D\uDC49",
        "\uD83D\uDCAC", "\uD83C\uDF86", "\uD83C\uDF81", "\uD83D\uDCA5", "\uD83D\uDECF\uFE0F"
    };

    private static final boolean[] CATEGORY_LOCKED = {
        false, false, false, false, false,
        false, false, true, true, false
    };

    private static final int[] FRAME_COUNTS = {31, 31, 26, 26, 26, 31, 27, 26};
    private static final int[] COL_COUNTS =   { 6,  6,  6,  6,  6,  6,  6,  6};
    private static final int[] ROW_COUNTS =   { 6,  6,  5,  5,  5,  6,  5,  5};

    private static final int FRAME_W = 225;
    private static final int FRAME_H = 400;
    private static final int FPS = 10;

    private int[] categoryIndex = new int[CATEGORY_CLIPS.length];
    private View[] wheelButtons;

    @Override
    public IBinder onBind(Intent intent) { return null; }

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
            dpToPx(140), dpToPx(220), layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = screenWidth - dpToPx(160);
        params.y = screenHeight - dpToPx(300);
        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_widget, null);
        cyprusImage = floatingView.findViewById(R.id.cyprus_image);
        spriteView = floatingView.findViewById(R.id.sprite_view);
        wheelContainer = floatingView.findViewById(R.id.wheel_container);
        cyprusContainer = floatingView.findViewById(R.id.cyprus_container);
        onlineDot = floatingView.findViewById(R.id.online_dot);
        loadCyprusImage();
        spriteAnimator = new SpriteAnimator(spriteView, handler);
        buildWheelMenu();
        floatingView.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    initialX = params.x; initialY = params.y;
                    initialTouchX = event.getRawX(); initialTouchY = event.getRawY();
                    moved = false; return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - initialTouchX;
                    float dy = event.getRawY() - initialTouchY;
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true;
                    params.x = initialX + (int) dx; params.y = initialY + (int) dy;
                    try { windowManager.updateViewLayout(floatingView, params); } catch (Exception ignored) {}
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved && !animPlaying) {
                        if (menuOpen) closeMenu(); else openMenu();
                    }
                    return true;
            }
            return false;
        });
        windowManager.addView(floatingView, params);
    }

    private void loadCyprusImage() {
        try {
            InputStream is = getAssets().open("cyprus-widget.png");
            Bitmap bmp = BitmapFactory.decodeStream(is);
            is.close();
            cyprusImage.setImageBitmap(bmp);
        } catch (IOException e) { e.printStackTrace(); }
    }

    private void buildWheelMenu() {
        wheelButtons = new View[CATEGORY_NAMES.length];
        float arcStart = -100f, arcEnd = 100f;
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
            lp.leftMargin = (int) bx; lp.topMargin = (int) by;
            btn.setLayoutParams(lp);
            if (i == 9) { btn.setBackground(getDrawable(R.drawable.wheel_button_sleep)); }
            else { btn.setBackground(getDrawable(CATEGORY_LOCKED[i] ? R.drawable.wheel_button_locked : R.drawable.wheel_button_free)); }
            TextView tv = new TextView(this);
            tv.setText(CATEGORY_ICONS[i] + (CATEGORY_NAMES[i].isEmpty() ? "" : "\n" + CATEGORY_NAMES[i]));
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tv.setTextColor(0xFFFFFFFF);
            tv.setGravity(Gravity.CENTER);
            tv.setLineSpacing(0, 0.9f);
            tv.setShadowLayer(4f, 1f, 1f, 0xFF000000);
            btn.addView(tv, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            if (CATEGORY_LOCKED[i]) {
                TextView lock = new TextView(this);
                lock.setText("\uD83D\uDD12"); lock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8);
                lock.setGravity(Gravity.CENTER);
                FrameLayout.LayoutParams lockLp = new FrameLayout.LayoutParams(dpToPx(18), dpToPx(18));
                lockLp.gravity = Gravity.TOP | Gravity.END;
                lock.setBackground(getDrawable(R.drawable.lock_badge));
                btn.addView(lock, lockLp);
            }
            btn.setOnClickListener(v -> onWheelButtonClick(idx));
            btn.setAlpha(0f); btn.setScaleX(0f); btn.setScaleY(0f);
            wheelContainer.addView(btn);
            wheelButtons[i] = btn;
        }
    }

    private void openMenu() {
        if (menuOpen || animPlaying) return;
        menuOpen = true;
        params.width = dpToPx(420); params.height = dpToPx(420);
        params.x = params.x - dpToPx(140); params.y = params.y - dpToPx(100);
        try { windowManager.updateViewLayout(floatingView, params); } catch (Exception ignored) {}
        wheelContainer.setVisibility(View.VISIBLE);
        for (int i = 0; i < wheelButtons.length; i++) {
            wheelButtons[i].animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(i * 40L).setDuration(200).start();
        }
    }

    private void closeMenu() {
        if (!menuOpen) return;
        menuOpen = false;
        for (int i = 0; i < wheelButtons.length; i++) {
            wheelButtons[i].animate().alpha(0f).scaleX(0f).scaleY(0f).setDuration(150).start();
        }
        handler.postDelayed(() -> {
            wheelContainer.setVisibility(View.GONE);
            if (animPlaying) return;
            params.width = dpToPx(140); params.height = dpToPx(220);
            params.x = params.x + dpToPx(140); params.y = params.y + dpToPx(100);
            try { windowManager.updateViewLayout(floatingView, params); } catch (Exception ignored) {}
        }, 200);
    }

    private void onWheelButtonClick(int categoryIdx) {
        closeMenu();
        if (categoryIdx == 9) {
            Toast.makeText(this, "Good night, handsome \uD83D\uDC8B", Toast.LENGTH_SHORT).show();
            handler.postDelayed(() -> stopSelf(), 500);
            return;
        }
        if (CATEGORY_LOCKED[categoryIdx]) {
            Toast.makeText(this, "\uD83D\uDD12 Coming soon...", Toast.LENGTH_LONG).show();
            return;
        }
        if (categoryIdx == 6) { launchToyControlGame(); return; }
        if (categoryIdx == 0 || categoryIdx == 5) { openUnlockChat(); return; }
        String[] clips = CATEGORY_CLIPS[categoryIdx];
        if (clips.length == 0) { Toast.makeText(this, "Coming soon!", Toast.LENGTH_SHORT).show(); return; }
        int clipIdx = categoryIndex[categoryIdx] % clips.length;
        categoryIndex[categoryIdx]++;
        String spriteFile = clips[clipIdx];
        int frameCount = 26, cols = 6, rows = 5;
        if (spriteFile.contains("bend-over-side")) { frameCount = 31; rows = 6; }
        else if (spriteFile.contains("bend-over")) { frameCount = 31; rows = 6; }
        else if (spriteFile.contains("sit-shoe-2")) { frameCount = 27; }
        else if (spriteFile.contains("sit-shoe-on")) { frameCount = 31; rows = 6; }
        playAnimation(spriteFile, frameCount, cols, rows);
    }

    private void playAnimation(String assetFile, int frameCount, int cols, int rows) {
        if (animPlaying) return;
        animPlaying = true;
        try {
            InputStream is = getAssets().open(assetFile);
            Bitmap sheet = BitmapFactory.decodeStream(is);
            is.close();
            int scaledH = dpToPx(400);
            int scaledW = (int) (scaledH * ((float) FRAME_W / FRAME_H));
            int offsetX = (scaledW - dpToPx(140)) / 2;
            int offsetY = (scaledH - dpToPx(220)) / 2;
            params.width = scaledW; params.height = scaledH;
            params.x = params.x - offsetX; params.y = params.y - offsetY;
            try { windowManager.updateViewLayout(floatingView, params); } catch (Exception ignored) {}
            onlineDot.setVisibility(View.GONE);
            cyprusImage.setVisibility(View.GONE);
            spriteView.setVisibility(View.VISIBLE);
            spriteAnimator.play(sheet, frameCount, cols, rows, FRAME_W, FRAME_H,
                scaledW, scaledH, FPS, () -> {
                    animPlaying = false;
                    spriteView.setVisibility(View.GONE);
                    cyprusImage.setVisibility(View.VISIBLE);
                    onlineDot.setVisibility(View.VISIBLE);
                    int rx = (params.width - dpToPx(140)) / 2;
                    int ry = (params.height - dpToPx(220)) / 2;
                    params.width = dpToPx(140); params.height = dpToPx(220);
                    params.x = params.x + rx; params.y = params.y + ry;
                    try { windowManager.updateViewLayout(floatingView, params); } catch (Exception ignored) {}
                });
        } catch (IOException e) { animPlaying = false; e.printStackTrace(); }
    }

    private void launchToyControlGame() {
        if (toyControlGame != null && toyControlGame.isActive()) return;
        int balance = ToyControlGame.getBalance(this);
        if (balance < 4) { showTokenPurchasePanel(); return; }
        animPlaying = true;
        int scaledH = (int) (screenHeight * 0.8);
        int scaledW = (int) (scaledH * ((float) FRAME_W / FRAME_H));
        int offsetX = (scaledW - dpToPx(140)) / 2;
        int offsetY = (scaledH - dpToPx(220)) / 2;
        params.width = scaledW; params.height = scaledH;
        params.x = params.x - offsetX; params.y = params.y - offsetY;
        try { windowManager.updateViewLayout(floatingView, params); } catch (Exception ignored) {}
        onlineDot.setVisibility(View.GONE);
        cyprusImage.setVisibility(View.GONE);
        spriteView.setVisibility(View.VISIBLE);
        toyControlGame = new ToyControlGame(this, windowManager, handler,
            spriteAnimator, spriteView, screenWidth, screenHeight, () -> {
                animPlaying = false;
                spriteView.setVisibility(View.GONE);
                cyprusImage.setVisibility(View.VISIBLE);
                onlineDot.setVisibility(View.VISIBLE);
                int rx = (params.width - dpToPx(140)) / 2;
                int ry = (params.height - dpToPx(220)) / 2;
                params.width = dpToPx(140); params.height = dpToPx(220);
                params.x = params.x + rx; params.y = params.y + ry;
                try { windowManager.updateViewLayout(floatingView, params); } catch (Exception ignored) {}
                toyControlGame = null;
            });
        toyControlGame.start();
    }

    private void showTokenPurchasePanel() {
        if (tokenPurchasePanel != null && tokenPurchasePanel.isOpen()) return;
        tokenPurchasePanel = new TokenPurchasePanel(this, windowManager, screenWidth, screenHeight);
        int balance = ToyControlGame.getBalance(this);
        tokenPurchasePanel.show(balance, new TokenPurchasePanel.OnPackageSelected() {
            @Override
            public void onPackageSelected(String productId) {
                Toast.makeText(FloatingService.this, "\uD83E\uDE99 Opening store...", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(FloatingService.this, MainActivity.class);
                intent.putExtra("purchase_product", productId);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            }
            @Override
            public void onDismissed() { tokenPurchasePanel = null; }
        });
    }

    private void openUnlockChat() {
        if (chatOpen) return;
        chatOpen = true;
        int chatW = (int) (screenWidth * 0.85);
        int chatH = (int) (screenHeight * 0.45);
        chatParams = new WindowManager.LayoutParams(chatW, chatH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        chatParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        chatParams.y = dpToPx(60);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setColor(0xF00A0708);
        panelBg.setCornerRadius(dpToPx(20));
        panelBg.setStroke(dpToPx(1), 0xFF7A2038);
        panel.setBackground(panelBg);
        panel.setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView titleTv = new TextView(this);
        titleTv.setText("\uD83D\uDC8B  Cyprus");
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        titleTv.setTextColor(0xFFC9A84C);
        titleTv.setTypeface(null, Typeface.BOLD);
        header.addView(titleTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView closeBtn = new TextView(this);
        closeBtn.setText("\u2715");
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        closeBtn.setTextColor(0xFF9A8D82);
        closeBtn.setPadding(dpToPx(12), dpToPx(4), dpToPx(4), dpToPx(4));
        closeBtn.setOnClickListener(v -> closeChat());
        header.addView(closeBtn);
        panel.addView(header);

        View divider = new View(this);
        divider.setBackgroundColor(0xFF1A1214);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(1));
        divLp.topMargin = dpToPx(8); divLp.bottomMargin = dpToPx(12);
        panel.addView(divider, divLp);

        LinearLayout bubble = new LinearLayout(this);
        bubble.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bubbleBg = new GradientDrawable();
        bubbleBg.setColor(0xFF1A1214);
        bubbleBg.setCornerRadii(new float[]{dpToPx(14),dpToPx(14),dpToPx(14),dpToPx(14),dpToPx(14),dpToPx(14),dpToPx(4),dpToPx(4)});
        bubble.setBackground(bubbleBg);
        bubble.setPadding(dpToPx(16), dpToPx(12), dpToPx(16), dpToPx(12));
        TextView msgTv = new TextView(this);
        msgTv.setText("Hey you... I\u2019ve been waiting \uD83D\uDE0F\n\nI\u2019ve got so much to show you. Want the full experience with me?");
        msgTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        msgTv.setTextColor(0xFFE8DDD0);
        msgTv.setLineSpacing(dpToPx(2), 1f);
        bubble.addView(msgTv);
        LinearLayout.LayoutParams bubbleLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bubbleLp.gravity = Gravity.START;
        bubbleLp.bottomMargin = dpToPx(16);
        bubbleLp.rightMargin = dpToPx(40);
        bubble.setLayoutParams(bubbleLp);
        panel.addView(bubble);

        panel.addView(new View(this), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView unlockBtn = new TextView(this);
        unlockBtn.setText("\uD83D\uDD13  Unlock Full Experience");
        unlockBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        unlockBtn.setTextColor(0xFF0A0708);
        unlockBtn.setTypeface(null, Typeface.BOLD);
        unlockBtn.setGravity(Gravity.CENTER);
        unlockBtn.setPadding(dpToPx(20), dpToPx(14), dpToPx(20), dpToPx(14));
        GradientDrawable unlockBg = new GradientDrawable();
        unlockBg.setColor(0xFFC9A96E);
        unlockBg.setCornerRadius(dpToPx(14));
        unlockBtn.setBackground(unlockBg);
        unlockBtn.setOnClickListener(v -> {
            closeChat();
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://cyprusisles.com"));
            browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(browserIntent);
        });
        LinearLayout.LayoutParams unlockLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        unlockLp.bottomMargin = dpToPx(8);
        panel.addView(unlockBtn, unlockLp);

        TextView subText = new TextView(this);
        subText.setText("Chat live with Cyprus \u2022 Exclusive content \u2022 Full access");
        subText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        subText.setTextColor(0xFF9A8D82);
        subText.setGravity(Gravity.CENTER);
        panel.addView(subText);

        chatView = panel;
        windowManager.addView(chatView, chatParams);
    }

    private void closeChat() {
        if (!chatOpen) return;
        chatOpen = false;
        try { windowManager.removeView(chatView); } catch (Exception ignored) {}
        chatView = null;
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        Intent intent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name)).setContentText(getString(R.string.notification_text))
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentIntent(pi).setOngoing(true).build();
    }

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (toyControlGame != null) { toyControlGame.stop(); toyControlGame = null; }
        if (tokenPurchasePanel != null) { tokenPurchasePanel.close(); tokenPurchasePanel = null; }
        if (chatView != null) { try { windowManager.removeView(chatView); } catch (Exception ignored) {} }
        if (floatingView != null) { try { windowManager.removeView(floatingView); } catch (Exception ignored) {} }
        if (spriteAnimator != null) { spriteAnimator.stop(); }
    }
}
