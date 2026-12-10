package com.tapcyprus.app;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.os.Handler;
import android.widget.ImageView;

public class SpriteAnimator {

    private final ImageView view;
    private final Handler handler;
    private boolean running = false;
    private Runnable tickRunnable;

    public SpriteAnimator(ImageView view, Handler handler) {
        this.view = view;
        this.handler = handler;
    }

    /**
     * Play a sprite sheet animation.
     *
     * @param sheet      Full sprite sheet bitmap
     * @param frameCount Total frames in the animation
     * @param cols       Columns in the sprite grid
     * @param rows       Rows in the sprite grid
     * @param frameW     Width of each frame in the sheet (pixels)
     * @param frameH     Height of each frame in the sheet (pixels)
     * @param displayW   Display width on screen (pixels)
     * @param displayH   Display height on screen (pixels)
     * @param fps        Frames per second
     * @param onComplete Callback when animation finishes
     */
    public void play(Bitmap sheet, int frameCount, int cols, int rows,
                     int frameW, int frameH, int displayW, int displayH,
                     int fps, Runnable onComplete) {
        stop();
        running = true;

        // Set the view size
        view.getLayoutParams().width = displayW;
        view.getLayoutParams().height = displayH;
        view.requestLayout();

        final long frameDelay = 1000L / fps;
        final int[] frame = {0};

        tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (!running || frame[0] >= frameCount) {
                    running = false;
                    if (onComplete != null) {
                        onComplete.run();
                    }
                    return;
                }

                int col = frame[0] % cols;
                int row = frame[0] / cols;
                int srcX = col * frameW;
                int srcY = row * frameH;

                // Bounds check
                int cropW = Math.min(frameW, sheet.getWidth() - srcX);
                int cropH = Math.min(frameH, sheet.getHeight() - srcY);
                if (cropW <= 0 || cropH <= 0) {
                    running = false;
                    if (onComplete != null) onComplete.run();
                    return;
                }

                Bitmap frameBmp = Bitmap.createBitmap(sheet, srcX, srcY, cropW, cropH);
                Bitmap scaled = Bitmap.createScaledBitmap(frameBmp, displayW, displayH, true);
                view.setImageBitmap(scaled);

                if (frameBmp != scaled) frameBmp.recycle();

                frame[0]++;
                handler.postDelayed(this, frameDelay);
            }
        };

        handler.post(tickRunnable);
    }

    public void stop() {
        running = false;
        if (tickRunnable != null) {
            handler.removeCallbacks(tickRunnable);
            tickRunnable = null;
        }
    }
}
