package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * A small labelled button over the video ("Go live" #151, SponsorBlock "Skip" #188), drawn by hand: a TextView in this layout collapsed to a circle with the
 * label overflowing it, so the pill measures and draws its own label instead.
 */
public class PlayerPill extends View {
    private static final int HEIGHT_DP = 36;
    private static final int PAD_DP = 16;
    private static final int TOUCH_DP = 48;
    private static final int MAX_TEXT_DP = 190; // long SponsorBlock category names

    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint mText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private String mLabel = "";
    private final float mDensity;

    public PlayerPill(Context context, AttributeSet attrs) {
        super(context, attrs);
        mDensity = context.getResources().getDisplayMetrics().density;
        mFill.setColor(0xD9000000);
        mStroke.setStyle(Paint.Style.STROKE);
        mStroke.setStrokeWidth(mDensity);
        mStroke.setColor(0x80FFFFFF);
        mText.setColor(0xFFFFFFFF);
        mText.setTypeface(Typeface.DEFAULT_BOLD);
        mText.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14,
                context.getResources().getDisplayMetrics()));
        mText.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
    }

    /**
     * The density this view and the controls around it were inflated with. The activity's own metrics
     * can change later (the app rescales them), which put the pill over the fullscreen button.
     */
    float density() {
        return mDensity;
    }

    void setLabel(String label) {
        mLabel = TextUtils.ellipsize(label, mText, MAX_TEXT_DP * mDensity, TextUtils.TruncateAt.END).toString();
        setContentDescription(label);
        requestLayout();
        invalidate();
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        setAlpha(isPressed() ? 0.6f : 1f);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = Math.round(mText.measureText(mLabel) + 2 * PAD_DP * mDensity);
        setMeasuredDimension(width, Math.round(TOUCH_DP * mDensity));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float half = mStroke.getStrokeWidth() / 2f;
        float inset = (TOUCH_DP - HEIGHT_DP) / 2f * mDensity;
        mRect.set(half, inset + half, getWidth() - half, getHeight() - inset - half);
        float radius = mRect.height() / 2f;
        canvas.drawRoundRect(mRect, radius, radius, mFill);
        canvas.drawRoundRect(mRect, radius, radius, mStroke);
        Paint.FontMetrics fm = mText.getFontMetrics();
        float baseline = getHeight() / 2f - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(mLabel, getWidth() / 2f, baseline, mText);
    }
}
