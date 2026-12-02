package com.termux.app.terminal;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TextStyle;
import com.termux.view.TerminalRenderer;

/** Tiny live-preview pip of a TerminalSession. */
public class MiniTerminalPipView extends View {

    private TerminalSession mSession;
    private final TerminalRenderer mRenderer;
    private final Paint mBgPaint = new Paint();
    private final Paint mBorderPaint = new Paint();
    private final Path mShapePath = new Path();
    private final Path mBorderPath = new Path();
    private boolean mIsActive = false;

    public MiniTerminalPipView(Context context) {
        super(context);
        mRenderer = new TerminalRenderer(12, Typeface.MONOSPACE);
        mBgPaint.setStyle(Paint.Style.FILL);
        mBgPaint.setAntiAlias(true);
        mBorderPaint.setStyle(Paint.Style.STROKE);
        mBorderPaint.setStrokeWidth(dp(1f));
        mBorderPaint.setAntiAlias(true);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildPaths(w, h);
        invalidate();
    }

    private void rebuildPaths(int w, int h) {
        if (w <= 0 || h <= 0) return;
        float radius = Math.min(dp(16f), h / 2f);
        mShapePath.reset();
        mShapePath.addRoundRect(new RectF(0, 0, w, h), radius, radius, Path.Direction.CW);
        float half = mBorderPaint.getStrokeWidth() / 2f;
        float insetRadius = Math.max(0f, radius - half);
        mBorderPath.reset();
        mBorderPath.addRoundRect(new RectF(half, half, w - half, h - half), insetRadius, insetRadius, Path.Direction.CW);
    }

    public void setSession(TerminalSession session) { mSession = session; invalidate(); }
    public TerminalSession getSession() { return mSession; }
    public void setActive(boolean active) {
        if (mIsActive == active) return;
        mIsActive = active;
        mBorderPaint.setStrokeWidth(dp(active ? 2f : 1f));
        rebuildPaths(getWidth(), getHeight());
        invalidate();
    }
    public void notifyUpdate() {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) invalidate();
        else postInvalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.save();
        canvas.clipPath(mShapePath);
        TerminalEmulator emulator = (mSession != null) ? mSession.getEmulator() : null;
        if (emulator == null) {
            mBgPaint.setColor(getOnSurfaceColor());
            canvas.drawRect(0, 0, getWidth(), getHeight(), mBgPaint);
        } else {
            int bgColor = emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND];
            mBgPaint.setColor(bgColor);
            canvas.drawRect(0, 0, getWidth(), getHeight(), mBgPaint);
            float rendererW = mRenderer.getFontWidth() * emulator.mColumns;
            // TerminalRenderer draws rows over mFontLineSpacing*mRows plus the top ascent/baseline offset.
            float rendererH = mRenderer.getFontLineSpacing() * emulator.mRows + mRenderer.mFontLineSpacingAndAscent;
            if (rendererW > 0 && rendererH > 0) {
                float pad = dp(4f);
                float availableW = Math.max(1f, getWidth() - pad * 2f);
                float availableH = Math.max(1f, getHeight() - pad * 2f);
                canvas.save();
                canvas.translate(pad, pad);
                canvas.scale(availableW / rendererW, availableH / rendererH);
                mRenderer.render(emulator, canvas, 0, -1, -1, -1, -1);
                canvas.restore();
            }
        }
        canvas.restore();
        mBorderPaint.setColor(mIsActive ? getPrimaryColor() : getOnSurfaceColor());
        canvas.drawPath(mBorderPath, mBorderPaint);
    }

    private int getOnSurfaceColor() {
        try {
            return com.termux.shared.theme.ThemeUtils.getSystemAttrColor(getContext(), com.google.android.material.R.attr.colorOnSurface, 0xFF222222);
        } catch (Throwable t) { return 0xFF222222; }
    }

    private int getPrimaryColor() {
        try {
            return com.termux.shared.theme.ThemeUtils.getSystemAttrColor(getContext(), com.google.android.material.R.attr.colorPrimary, 0xFF6750A4);
        } catch (Throwable t) { return 0xFF6750A4; }
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
}
