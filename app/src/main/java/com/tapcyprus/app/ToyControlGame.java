package com.tapcyprus.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;

public class ToyControlGame {

    private static final int TOKENS_PER_MINUTE = 69;
    private static final long CHARGE_INTERVAL_MS = 3000;
    private static final int TOKENS_PER_TICK = (int) Math.ceil(TOKENS_PER_MINUTE * (CHARGE_INTERVAL_MS / 60000.0));

    private static final long[] PHASE_DURATIONS = {
        90_000, 90_000, 90_000, 120_000
    };

    private static final String[] PHASE_SPRITES = {
        "slow-sprite.webp", "medium-sprite.webp", "orgasm-sprite.webp", "finale-sprite.webp"
    };

    private static final int[] PHASE_FRAME_COUNTS = {175, 80, 300, 110};
    private static final int COLS = 10;
    private static final int FRAME_W = 225;
    private static final int FRAME_H = 400;

    private static final String[] PHASE_LABELS = {"Warming up...", "Getting into it...", "So close...", "\uD83D\uDCA6"};

    private static final int MIN_FPS = 3;
    private static final int MAX_FPS = 20;

    private final Context context;
    private final WindowManager windowManager;
    private final Handler handler;
    private final SpriteAnimator spriteAnimator;
    private final ImageView spriteView;
    private final Runnable onGameEnd;

    private boolean gameActive = false;
    private int currentPhase = 0;
    private long phaseStartTime = 0;
    private int tokenBalance = 0;
    private int tokensSpent = 0;
    private int sliderValue = 50;

    private View gamePanel;
    private WindowManager.LayoutParams panelParams;
    private TextView tokenDisplay;
    private TextView phaseLabel;
    private TextView progressText;
    private View progressFill;
    private SeekBar speedSlider;

    private Runnable chargeRunnable;
    private Runnable progressRunnable;

    private int screenWidth, screenHeight;

    public ToyControlGame(Context context, WindowManager windowManager, Handler handler,
                          SpriteAnimator spriteAnimator, ImageView spriteView,
                          int screenWidth, int screenHeight, Runnable onGameEnd) {
        this.context = context;
        this.windowManager = windowManager;
        this.handler = handler;
        this.spriteAnimator = spriteAnimator;
        this.spriteView = spriteView;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.onGameEnd = onGameEnd;
    }

    public boolean isActive() { return gameActive; }

    public boolean start() {
        tokenBalance = getTokenBalance();
        if (tokenBalance < TOKENS_PER_TICK) return false;
        gameActive = true;
        currentPhase = 0;
        tokensSpent = 0;
        sliderValue = 50;
        buildGamePanel();
        startPhase(0);
        startCharging();
        startProgressUpdater();
        return true;
    }

    public void stop() {
        gameActive = false;
        handler.removeCallbacks(chargeRunnable);
        handler.removeCallbacks(progressRunnable);
        spriteAnimator.stop();
        spriteView.setVisibility(View.GONE);
        if (gamePanel != null) {
            try { windowManager.removeView(gamePanel); } catch (Exception ignored) {}
            gamePanel = null;
        }
        saveTokenBalance(tokenBalance);
        if (onGameEnd != null) onGameEnd.run();
    }

    private void startPhase(int phase) {
        if (phase >= PHASE_SPRITES.length) { stop(); return; }
        currentPhase = phase;
        phaseStartTime = System.currentTimeMillis();
        if (phaseLabel != null) phaseLabel.setText(PHASE_LABELS[phase]);
        try {
            InputStream is = context.getAssets().open(PHASE_SPRITES[phase]);
            Bitmap sheet = BitmapFactory.decodeStream(is);
            is.close();
            int displayH = (int) (screenHeight * 0.8);
            int displayW = (int) (displayH * ((float) FRAME_W / FRAME_H));
            int fps = sliderToFps(sliderValue);
            spriteView.setVisibility(View.VISIBLE);
            int rows = (PHASE_FRAME_COUNTS[phase] + COLS - 1) / COLS;
            spriteAnimator.playLooping(sheet, PHASE_FRAME_COUNTS[phase], COLS, rows,
                FRAME_W, FRAME_H, displayW, displayH, fps);
        } catch (IOException e) { e.printStackTrace(); }
    }

    private void startCharging() {
        chargeRunnable = new Runnable() {
            @Override
            public void run() {
                if (!gameActive) return;
                if (tokenBalance >= TOKENS_PER_TICK) {
                    tokenBalance -= TOKENS_PER_TICK;
                    tokensSpent += TOKENS_PER_TICK;
                    saveTokenBalance(tokenBalance);
                    updateTokenDisplay();
                } else { stop(); return; }
                handler.postDelayed(this, CHARGE_INTERVAL_MS);
            }
        };
        handler.postDelayed(chargeRunnable, CHARGE_INTERVAL_MS);
    }

    private void startProgressUpdater() {
        progressRunnable = new Runnable() {
            @Override
            public void run() {
                if (!gameActive) return;
                long elapsed = System.currentTimeMillis() - phaseStartTime;
                long totalDuration = 0;
                for (long d : PHASE_DURATIONS) totalDuration += d;
                long totalElapsed = 0;
                for (int i = 0; i < currentPhase; i++) totalElapsed += PHASE_DURATIONS[i];
                totalElapsed += elapsed;
                float overallProgress = Math.min(1f, (float) totalElapsed / totalDuration);
                updateProgressBar(overallProgress);
                if (elapsed >= PHASE_DURATIONS[currentPhase]) {
                    int nextPhase = currentPhase + 1;
                    if (nextPhase < PHASE_SPRITES.length) { startPhase(nextPhase); }
                    else { handler.postDelayed(() -> stop(), 2000); return; }
                }
                handler.postDelayed(this, 200);
            }
        };
        handler.post(progressRunnable);
    }

    private void buildGamePanel() {
        int panelW = (int) (screenWidth * 0.20);
        int panelH = (int) (screenHeight * 0.55);
        panelParams = new WindowManager.LayoutParams(panelW, panelH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        panelParams.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
        panelParams.x = dpToPx(8);

        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setColor(0xE6000000);
        panelBg.setCornerRadius(dpToPx(16));
        panelBg.setStroke(dpToPx(1), 0xFF7A2038);
        panel.setBackground(panelBg);
        panel.setPadding(dpToPx(8), dpToPx(12), dpToPx(8), dpToPx(12));

        tokenDisplay = new TextView(context);
        tokenDisplay.setText("\uD83E\uDE99 " + getTokenBalance());
        tokenDisplay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tokenDisplay.setTextColor(0xFFC9A84C);
        tokenDisplay.setTypeface(null, Typeface.BOLD);
        tokenDisplay.setGravity(Gravity.CENTER);
        panel.addView(tokenDisplay);

        phaseLabel = new TextView(context);
        phaseLabel.setText(PHASE_LABELS[0]);
        phaseLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        phaseLabel.setTextColor(0xFFE8DDD0);
        phaseLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams phaseLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        phaseLp.topMargin = dpToPx(8);
        panel.addView(phaseLabel, phaseLp);

        FrameLayout progressContainer = new FrameLayout(context);
        GradientDrawable progressBg = new GradientDrawable();
        progressBg.setColor(0xFF1A1214);
        progressBg.setCornerRadius(dpToPx(4));
        progressContainer.setBackground(progressBg);
        LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(8));
        progLp.topMargin = dpToPx(8);
        progLp.bottomMargin = dpToPx(4);

        progressFill = new View(context);
        GradientDrawable fillBg = new GradientDrawable();
        fillBg.setColor(0xFFE63946);
        fillBg.setCornerRadius(dpToPx(4));
        progressFill.setBackground(fillBg);
        progressContainer.addView(progressFill, new FrameLayout.LayoutParams(0, FrameLayout.LayoutParams.MATCH_PARENT));
        panel.addView(progressContainer, progLp);

        progressText = new TextView(context);
        progressText.setText("0%");
        progressText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        progressText.setTextColor(0xFF9A8D82);
        progressText.setGravity(Gravity.CENTER);
        panel.addView(progressText);

        panel.addView(new View(context), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(8)));

        TextView speedLabel = new TextView(context);
        speedLabel.setText("\u26A1 SPEED");
        speedLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        speedLabel.setTextColor(0xFF9A8D82);
        speedLabel.setGravity(Gravity.CENTER);
        panel.addView(speedLabel);

        speedSlider = new SeekBar(context);
        speedSlider.setMax(100);
        speedSlider.setProgress(50);
        speedSlider.setRotation(270);
        LinearLayout.LayoutParams sliderLp = new LinearLayout.LayoutParams(dpToPx(160), dpToPx(40));
        sliderLp.topMargin = dpToPx(60);
        sliderLp.bottomMargin = dpToPx(60);
        sliderLp.gravity = Gravity.CENTER;
        speedSlider.setLayoutParams(sliderLp);
        speedSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && gameActive) { sliderValue = progress; spriteAnimator.setSpeed(sliderToFps(progress)); }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        panel.addView(speedSlider);

        TextView costLabel = new TextView(context);
        costLabel.setText("69 \uD83E\uDE99/min");
        costLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        costLabel.setTextColor(0xFFE63946);
        costLabel.setGravity(Gravity.CENTER);
        panel.addView(costLabel);

        TextView closeBtn = new TextView(context);
        closeBtn.setText("\u2715 EXIT");
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        closeBtn.setTextColor(0xFF9A8D82);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setPadding(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8));
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        closeLp.topMargin = dpToPx(8);
        closeBtn.setOnClickListener(v -> stop());
        panel.addView(closeBtn, closeLp);

        gamePanel = panel;
        windowManager.addView(gamePanel, panelParams);
    }

    private void updateTokenDisplay() {
        if (tokenDisplay != null) tokenDisplay.setText("\uD83E\uDE99 " + tokenBalance);
    }

    private void updateProgressBar(float progress) {
        if (progressFill != null && progressFill.getParent() != null) {
            View parent = (View) progressFill.getParent();
            int parentWidth = parent.getWidth();
            if (parentWidth > 0) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) progressFill.getLayoutParams();
                lp.width = (int) (parentWidth * progress);
                progressFill.setLayoutParams(lp);
            }
        }
        if (progressText != null) progressText.setText((int)(progress * 100) + "%");
    }

    private int sliderToFps(int sliderPos) {
        return MIN_FPS + (int) ((sliderPos / 100f) * (MAX_FPS - MIN_FPS));
    }

    private int getTokenBalance() {
        SharedPreferences prefs = context.getSharedPreferences("tap_cyprus_tokens", Context.MODE_PRIVATE);
        return prefs.getInt("token_balance", 500);
    }

    private void saveTokenBalance(int balance) {
        SharedPreferences prefs = context.getSharedPreferences("tap_cyprus_tokens", Context.MODE_PRIVATE);
        prefs.edit().putInt("token_balance", balance).apply();
    }

    public static void addTokens(Context context, int amount) {
        SharedPreferences prefs = context.getSharedPreferences("tap_cyprus_tokens", Context.MODE_PRIVATE);
        int current = prefs.getInt("token_balance", 500);
        prefs.edit().putInt("token_balance", current + amount).apply();
    }

    public static int getBalance(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("tap_cyprus_tokens", Context.MODE_PRIVATE);
        return prefs.getInt("token_balance", 500);
    }

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, context.getResources().getDisplayMetrics());
    }
}
