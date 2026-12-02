package com.nexaplay.video;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.content.res.ResourcesCompat;

public class SubtitleOverlayView extends AppCompatTextView {

    public interface Listener {
        void onSubtitleSizePinched(int newSizeSp);
        void onSubtitlePositionChanged(float xNorm, float yNorm);
        void onSubtitleTapped();
    }

    private PrefsManager prefs;
    private Listener listener;
    private String currentRawText = "";
    private boolean hudVisible = false;
    private int hudBottomClearancePx = 0;

    private final Handler touchHandler = new Handler(Looper.getMainLooper());
    private ScaleGestureDetector scaleDetector;
    private boolean isDragging = false;
    private boolean isPinching = false;
    private float downRawX = 0f, downRawY = 0f;
    private float startTransX = 0f, startTransY = 0f;
    private float lastScaledSizeSp = 20f;
    private final int touchSlop;

    private final Runnable longPressRun = () -> {
        if (!isPinching && getVisibility() == VISIBLE) {
            isDragging = true;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            animate().scaleX(1.03f).scaleY(1.03f).setDuration(90).start();
        }
    };

    public SubtitleOverlayView(Context context) {
        this(context, null);
    }

    public SubtitleOverlayView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SubtitleOverlayView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        init(context);
    }

    private void init(Context ctx) {
        setGravity(Gravity.CENTER);
        setTextAlignment(TEXT_ALIGNMENT_CENTER);
        setIncludeFontPadding(false);
        setLetterSpacing(0f);
        setLineSpacing(dp(2f), 1.08f);
        setPadding(dp(12f), dp(5f), dp(12f), dp(5f));
        try {
            Typeface roboto = ResourcesCompat.getFont(ctx, R.font.roboto);
            if (roboto != null) {
                setTypeface(roboto, Typeface.BOLD);
            } else {
                setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            }
        } catch (Exception e) {
            setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        }
        setTextColor(Color.WHITE);
        setShadowLayer(dp(4.2f), 0f, dp(1.4f), 0xEE000000);

        scaleDetector = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector detector) {
                touchHandler.removeCallbacks(longPressRun);
                isPinching = true;
                isDragging = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                lastScaledSizeSp = prefs != null ? prefs.getSubSize() : 20f;
                return true;
            }

            @Override public boolean onScale(ScaleGestureDetector detector) {
                float factor = detector.getScaleFactor();
                lastScaledSizeSp = Math.max(12f, Math.min(48f, lastScaledSizeSp * factor));
                int rounded = Math.round(lastScaledSizeSp);
                setTextSize(TypedValue.COMPLEX_UNIT_SP, rounded);
                if (prefs != null && prefs.getSubSize() != rounded) {
                    prefs.setSubSize(rounded);
                    if (listener != null) listener.onSubtitleSizePinched(rounded);
                }
                post(() -> applyPosition(false));
                return true;
            }

            @Override public void onScaleEnd(ScaleGestureDetector detector) {
                isPinching = false;
            }
        });
    }

    public void attachPrefs(PrefsManager prefsManager, @Nullable Listener l) {
        this.prefs = prefsManager;
        this.listener = l;
        applyAppearance();
    }

    public void applyAppearance() {
        if (prefs == null) return;
        int sp = prefs.getSubSize();
        lastScaledSizeSp = sp;
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);

        int rgb = prefs.getSubColor() & 0x00FFFFFF;
        setTextColor(0xFF000000 | rgb);

        try {
            Typeface roboto = ResourcesCompat.getFont(getContext(), R.font.roboto);
            Typeface base = roboto != null ? roboto : Typeface.SANS_SERIF;
            // Crisp Roboto Bold default per Nexa Player design; keep user bold pref also supported
            setTypeface(base, Typeface.BOLD);
        } catch (Exception ignored) {}

        if (prefs.isSubShadowEnabled()) {
            setShadowLayer(dp(4.2f), 0f, dp(1.4f), 0xEE000000);
        } else {
            setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
        }

        int bgOp = prefs.getSubBgOpacity();
        if (bgOp > 0) {
            GradientDrawable bg = new GradientDrawable();
            int alpha = Math.max(0, Math.min(255, bgOp));
            bg.setColor(Color.argb(alpha, 10, 12, 16));
            bg.setCornerRadius(dp(6f));
            setBackground(bg);
        } else {
            setBackground(null);
        }
        post(() -> applyPosition(false));
    }

    public void setSubtitleText(@Nullable String text) {
        String next = text == null ? "" : text.trim();
        if (TextUtils.equals(next, currentRawText)) {
            return;
        }
        currentRawText = next;
        if (next.isEmpty()) {
            setText("");
            setVisibility(GONE);
        } else {
            setText(next);
            setVisibility(VISIBLE);
            post(() -> applyPosition(false));
        }
    }

    public void updateHudClearance(int clearanceFromBottomPx, boolean hudVisible, boolean animate) {
        boolean changed = (this.hudVisible != hudVisible) || (this.hudBottomClearancePx != clearanceFromBottomPx);
        this.hudVisible = hudVisible;
        this.hudBottomClearancePx = Math.max(0, clearanceFromBottomPx);
        if (changed || getVisibility() == VISIBLE) {
            post(() -> applyPosition(animate));
        }
    }

    public void resetPosition() {
        if (prefs != null) prefs.resetSubPosNorm();
        applyPosition(true);
    }

    public void applyPosition(boolean animate) {
        if (!(getParent() instanceof View)) return;
        View parent = (View) getParent();
        int pw = parent.getWidth();
        int ph = parent.getHeight();
        int w = getWidth();
        int h = getHeight();
        if (pw <= 0 || ph <= 0 || w <= 0 || h <= 0) return;

        float xNorm = prefs != null ? prefs.getSubPosXNorm() : 0.5f;
        float yNorm = prefs != null ? prefs.getSubPosYNorm() : -1f;

        float targetCenterX = pw * Math.max(0.08f, Math.min(0.92f, xNorm));
        float minX = dp(12f);
        float maxX = Math.max(minX, pw - w - dp(12f));
        float targetX = Math.max(minX, Math.min(maxX, targetCenterX - (w / 2f)));

        float baseBottomMargin = dp(prefs != null ? Math.max(20, prefs.getSubBottomMargin()) : 36);
        float defaultBottomY = ph - baseBottomMargin - h;
        float targetY = yNorm >= 0f
                ? (yNorm * ph) - (h / 2f)
                : defaultBottomY;

        if (hudVisible && hudBottomClearancePx > 0) {
            // Auto-lift clearly above seekbar & wrapped HUD height
            float clearedBottomY = ph - hudBottomClearancePx - dp(16f) - h;
            if (targetY > clearedBottomY) {
                targetY = clearedBottomY;
            }
        }

        float minY = dp(18f);
        float maxY = Math.max(minY, ph - h - dp(16f));
        targetY = Math.max(minY, Math.min(maxY, targetY));

        float transX = targetX - getLeft();
        float transY = targetY - getTop();
        animate().cancel();
        if (animate) {
            animate().translationX(transX).translationY(transY).setDuration(190).start();
        } else {
            setTranslationX(transX);
            setTranslationY(transY);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            applyPosition(false);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (getVisibility() != VISIBLE) return false;
        scaleDetector.onTouchEvent(event);
        if (isPinching) {
            return true;
        }

        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                startTransX = getTranslationX();
                startTransY = getTranslationY();
                isDragging = false;
                touchHandler.removeCallbacks(longPressRun);
                touchHandler.postDelayed(longPressRun, 340L);
                // Claim stream while multi-finger pinch or long-press might occur only if multi-pointer or held
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                touchHandler.removeCallbacks(longPressRun);
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (!isDragging) {
                    if (Math.hypot(dx, dy) > touchSlop) {
                        touchHandler.removeCallbacks(longPressRun);
                        return false;
                    }
                    return true;
                }
                if (getParent() instanceof View) {
                    View p = (View) getParent();
                    float nx = startTransX + dx;
                    float ny = startTransY + dy;
                    float minTx = dp(12f) - getLeft();
                    float maxTx = Math.max(minTx, p.getWidth() - getWidth() - dp(12f) - getLeft());
                    float minTy = dp(16f) - getTop();
                    float maxTy = Math.max(minTy, p.getHeight() - getHeight() - dp(16f) - getTop());
                    setTranslationX(Math.max(minTx, Math.min(maxTx, nx)));
                    setTranslationY(Math.max(minTy, Math.min(maxTy, ny)));
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touchHandler.removeCallbacks(longPressRun);
                if (isDragging) {
                    isDragging = false;
                    animate().scaleX(1f).scaleY(1f).setDuration(90).start();
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    saveNormalizedPosition();
                    return true;
                }
                if (action == MotionEvent.ACTION_UP && !isPinching) {
                    float dxUp = event.getRawX() - downRawX;
                    float dyUp = event.getRawY() - downRawY;
                    if (Math.hypot(dxUp, dyUp) <= touchSlop && listener != null) {
                        listener.onSubtitleTapped();
                    }
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void saveNormalizedPosition() {
        if (prefs == null || !(getParent() instanceof View)) return;
        View p = (View) getParent();
        int pw = p.getWidth();
        int ph = p.getHeight();
        if (pw <= 0 || ph <= 0) return;
        float centerX = getLeft() + getTranslationX() + (getWidth() / 2f);
        float centerY = getTop() + getTranslationY() + (getHeight() / 2f);
        float xNorm = Math.max(0.08f, Math.min(0.92f, centerX / pw));
        float yNorm = Math.max(0.06f, Math.min(0.94f, centerY / ph));
        prefs.setSubPosNorm(xNorm, yNorm);
        if (listener != null) listener.onSubtitlePositionChanged(xNorm, yNorm);
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
