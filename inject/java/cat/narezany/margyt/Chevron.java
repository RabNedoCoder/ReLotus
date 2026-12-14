package cat.narezany.margyt;

/** Resource-free vector chevron, matching assets/ui/chevron.svg. */
final class Chevron extends android.view.View {
    private final android.graphics.Paint ink = new android.graphics.Paint(3);
    private final float target;
    private Runnable pending;
    Chevron(android.content.Context context, int colour, boolean expanded, boolean animate) {
        super(context);
        ink.setColor(colour); ink.setStrokeWidth(1.8f);
        ink.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        ink.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        target = expanded ? 180f : 0f;
        setRotation(animate && Motion.enabled(context) ? 180f-target : target);
        if (animate && Motion.enabled(context)) {
            pending = () -> {
                pending = null;
                if (isAttachedToWindow()) animate().rotation(target).setDuration(180L)
                        .setInterpolator(new android.view.animation.PathInterpolator(0.2f,0f,0f,1f)).start();
                else setRotation(target);
            };
            post(pending);
        }
    }
    @Override protected void onMeasure(int width, int height) {
        int size = Math.round(24*getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(size,width),resolveSize(size,height));
    }
    @Override protected void onDraw(android.graphics.Canvas canvas) {
        super.onDraw(canvas);
        int availW = getWidth() - getPaddingLeft() - getPaddingRight();
        int availH = getHeight() - getPaddingTop() - getPaddingBottom();
        if (availW <= 0 || availH <= 0) return;
        float unit = Math.min(availW, availH) / 24f;
        int saved=canvas.save();
        canvas.translate(getPaddingLeft() + (availW - 24f * unit) / 2f, getPaddingTop() + (availH - 24f * unit) / 2f);
        canvas.scale(unit,unit);
        canvas.drawLine(6,9,12,15,ink); canvas.drawLine(12,15,18,9,ink);
        canvas.restoreToCount(saved);
    }
    @Override protected void onDetachedFromWindow() {
        if (pending != null) { removeCallbacks(pending); pending = null; }
        animate().cancel();
        setRotation(target);
        super.onDetachedFromWindow();
    }
}
