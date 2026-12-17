package cloud.picking.app.pickingcloud.helper;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/**
 * Layout a 2 elementi per l'intestazione prodotto:
 * - se entrambi entrano su una sola riga senza comprimersi, posiziona il primo a sinistra
 *   e il secondo allineato a destra (centrati verticalmente);
 * - altrimenti sposta automaticamente il secondo elemento sulla riga successiva
 *   mantenendolo intero senza spezzettarlo.
 */
public class HeaderFlowLayout extends ViewGroup {
    private final int hGapPx;
    private final int vGapPx;
    private boolean singleRow = true;

    public HeaderFlowLayout(Context context) {
        this(context, null);
    }

    public HeaderFlowLayout(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public HeaderFlowLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;
        this.hGapPx = Math.round(8f * density);
        this.vGapPx = Math.round(5f * density);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int totalWidth = MeasureSpec.getSize(widthMeasureSpec);
        int availWidth = Math.max(0, totalWidth - getPaddingLeft() - getPaddingRight());
        int widthAtMost = MeasureSpec.makeMeasureSpec(availWidth, MeasureSpec.AT_MOST);
        int heightUnspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);

        int count = getChildCount();
        View first = count > 0 ? getChildAt(0) : null;
        View second = count > 1 ? getChildAt(1) : null;

        int firstW = 0, firstH = 0;
        if (first != null && first.getVisibility() != GONE) {
            first.measure(widthAtMost, heightUnspecified);
            firstW = first.getMeasuredWidth();
            firstH = first.getMeasuredHeight();
        }

        int secondW = 0, secondH = 0;
        boolean hasSecond = second != null && second.getVisibility() != GONE;
        if (hasSecond) {
            second.measure(widthAtMost, heightUnspecified);
            secondW = second.getMeasuredWidth();
            secondH = second.getMeasuredHeight();
        }

        int contentHeight;
        if (!hasSecond) {
            this.singleRow = true;
            contentHeight = firstH;
        } else if (firstW + this.hGapPx + secondW <= availWidth) {
            this.singleRow = true;
            contentHeight = Math.max(firstH, secondH);
        } else {
            this.singleRow = false;
            contentHeight = firstH + this.vGapPx + secondH;
        }

        setMeasuredDimension(
                resolveSize(totalWidth, widthMeasureSpec),
                resolveSize(contentHeight + getPaddingTop() + getPaddingBottom(), heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int padL = getPaddingLeft();
        int padT = getPaddingTop();
        int padR = getPaddingRight();
        int width = r - l;

        int count = getChildCount();
        View first = count > 0 ? getChildAt(0) : null;
        View second = count > 1 ? getChildAt(1) : null;
        boolean hasFirst = first != null && first.getVisibility() != GONE;
        boolean hasSecond = second != null && second.getVisibility() != GONE;

        if (this.singleRow) {
            int rowH = Math.max(
                    hasFirst ? first.getMeasuredHeight() : 0,
                    hasSecond ? second.getMeasuredHeight() : 0);
            if (hasFirst) {
                int top1 = padT + (rowH - first.getMeasuredHeight()) / 2;
                first.layout(padL, top1, padL + first.getMeasuredWidth(), top1 + first.getMeasuredHeight());
            }
            if (hasSecond) {
                int top2 = padT + (rowH - second.getMeasuredHeight()) / 2;
                int right2 = width - padR;
                int left2 = Math.max(padL, right2 - second.getMeasuredWidth());
                second.layout(left2, top2, right2, top2 + second.getMeasuredHeight());
            }
        } else {
            int y = padT;
            if (hasFirst) {
                first.layout(padL, y, padL + first.getMeasuredWidth(), y + first.getMeasuredHeight());
                y += first.getMeasuredHeight() + this.vGapPx;
            }
            if (hasSecond) {
                second.layout(padL, y, padL + second.getMeasuredWidth(), y + second.getMeasuredHeight());
            }
        }
    }
}
