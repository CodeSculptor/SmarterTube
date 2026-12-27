package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * The "Go live" pill (#151), drawn by hand: a TextView in this layout collapsed to a circle with the
 * label overflowing it, so the pill measures and draws its own label instead.
 */
public class GoLivePill extends View {
    private static final int HEIGHT_DP = 36;
    private static final int PAD_DP = 16;
    private static final int TOUCH_DP = 48;

    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final String mLabel;
    private final float mDensity;

    public GoLivePill(Context context, AttributeSet attrs) {
        super(context, attrs);
        mDensity = context.getResources().getDisplayMetrics().density;
        mLabel = context.getString(R.string.mobile_player_go_live);
        mFill.setColor(0xD9000000);
        mStroke.setStyle(Paint.Style.STROKE);
        mStroke.setStrokeWidth(mDensity);
        mStroke.setColor(0x80FFFFFF);
        mText.setColor(0xFFFFFFFF);
        mText.setTypeface(Typeface.DEFAULT_BOLD);
        mText.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14,
                context.getResources().getDisplayMetrics()));
        mText.setTextAlign(Paint.Align.CENTER);
        setContentDescription(mLabel);
        setClickable(true);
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
