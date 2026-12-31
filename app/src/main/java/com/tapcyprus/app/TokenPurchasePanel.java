package com.tapcyprus.app;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

public class TokenPurchasePanel {

    private final Context context;
    private final WindowManager windowManager;
    private final int screenWidth, screenHeight;
    private View panelView;
    private boolean isOpen = false;

    public interface OnPackageSelected {
        void onPackageSelected(String productId);
        void onDismissed();
    }

    public TokenPurchasePanel(Context context, WindowManager windowManager, int screenWidth, int screenHeight) {
        this.context = context;
        this.windowManager = windowManager;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
    }

    public boolean isOpen() { return isOpen; }

    public void show(int currentBalance, OnPackageSelected callback) {
        if (isOpen) return;
        isOpen = true;

        int panelW = (int) (screenWidth * 0.85);
        int panelH = (int) (screenHeight * 0.55);

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
            panelW, panelH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.CENTER;

        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF00A0708);
        bg.setCornerRadius(dpToPx(20));
        bg.setStroke(dpToPx(1), 0xFFC9A84C);
        panel.setBackground(bg);
        panel.setPadding(dpToPx(20), dpToPx(16), dpToPx(20), dpToPx(16));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(context);
        title.setText("\uD83E\uDE99 Get Tokens");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTextColor(0xFFC9A84C);
        title.setTypeface(null, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = new TextView(context);
        closeBtn.setText("\u2715");
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        closeBtn.setTextColor(0xFF9A8D82);
        closeBtn.setPadding(dpToPx(12), dpToPx(4), dpToPx(4), dpToPx(4));
        closeBtn.setOnClickListener(v -> {
            close();
            callback.onDismissed();
        });
        header.addView(closeBtn);
        panel.addView(header);

        TextView balanceText = new TextView(context);
        balanceText.setText("Your balance: " + currentBalance + " tokens");
        balanceText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        balanceText.setTextColor(0xFFE8DDD0);
        LinearLayout.LayoutParams balLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        balLp.topMargin = dpToPx(8);
        balLp.bottomMargin = dpToPx(16);
        panel.addView(balanceText, balLp);

        String[][] packages = {
            {TokenStore.PRODUCT_100, "100 Tokens", "\u00A35"},
            {TokenStore.PRODUCT_500, "500 Tokens", "\u00A325"},
            {TokenStore.PRODUCT_1000, "1,000 Tokens", "\u00A350"},
            {TokenStore.PRODUCT_2000, "2,000 Tokens", "\u00A3100"},
        };

        for (String[] pkg : packages) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setColor(0xFF1A1214);
            rowBg.setCornerRadius(dpToPx(12));
            row.setBackground(rowBg);
            row.setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14));

            TextView tokenText = new TextView(context);
            tokenText.setText("\uD83E\uDE99 " + pkg[1]);
            tokenText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tokenText.setTextColor(0xFFE8DDD0);
            tokenText.setTypeface(null, Typeface.BOLD);
            row.addView(tokenText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView priceBtn = new TextView(context);
            priceBtn.setText(pkg[2]);
            priceBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            priceBtn.setTextColor(0xFF0A0708);
            priceBtn.setTypeface(null, Typeface.BOLD);
            priceBtn.setGravity(Gravity.CENTER);
            priceBtn.setPadding(dpToPx(16), dpToPx(8), dpToPx(16), dpToPx(8));
            GradientDrawable priceBg = new GradientDrawable();
            priceBg.setColor(0xFFC9A84C);
            priceBg.setCornerRadius(dpToPx(8));
            priceBtn.setBackground(priceBg);

            final String productId = pkg[0];
            priceBtn.setOnClickListener(v -> {
                close();
                callback.onPackageSelected(productId);
            });
            row.addView(priceBtn);

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dpToPx(8);
            panel.addView(row, rowLp);
        }

        TextView info = new TextView(context);
        info.setText("Tokens power exclusive interactive experiences with Cyprus");
        info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        info.setTextColor(0xFF9A8D82);
        info.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        infoLp.topMargin = dpToPx(8);
        panel.addView(info, infoLp);

        panelView = panel;
        windowManager.addView(panelView, params);
    }

    public void close() {
        if (!isOpen) return;
        isOpen = false;
        try { windowManager.removeView(panelView); } catch (Exception ignored) {}
        panelView = null;
    }

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, context.getResources().getDisplayMetrics());
    }
}
