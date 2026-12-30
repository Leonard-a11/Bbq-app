package app.schermtijd;

import android.annotation.TargetApi;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Zwevende balk van matglas: vervaagt wat eronder ligt (vanaf Android 12) en heeft een lichte rand. */
class GlasBalk extends LinearLayout {
    /** Kader om de inhoud onder de balk; legt vast wat er getekend wordt zodat de balk het kan vervagen. */
    static class Grond extends FrameLayout {
        private final RenderNode beeld = Build.VERSION.SDK_INT >= 31 ? new RenderNode("grond") : null;

        Grond(Context c) { super(c); }

        @Override
        protected void dispatchDraw(Canvas c) {
            if (Build.VERSION.SDK_INT < 31 || !c.isHardwareAccelerated()) {
                super.dispatchDraw(c);
                return;
            }
            beeld.setPosition(0, 0, getWidth(), getHeight());
            RecordingCanvas r = beeld.beginRecording();
            super.dispatchDraw(r);
            beeld.endRecording();
            c.drawRenderNode(beeld);
        }
    }

    private final Grond achter;
    private final Paint verf = new Paint(Paint.ANTI_ALIAS_FLAG), rand = new Paint(Paint.ANTI_ALIAS_FLAG),
            lijn = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path vorm = new Path();
    private Object vervaagd;

    /** achter = de inhoud waar de balk overheen ligt; een buur van deze balk in hetzelfde kader. */
    GlasBalk(Context c, Grond achter) {
        super(c);
        this.achter = achter;
        setWillNotDraw(false);
        setElevation(Ui.dp(c, 6));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getHeight() / 2f); }
        });
        rand.setStyle(Paint.Style.STROKE);
        rand.setStrokeWidth(Ui.dp(c, 1));
        lijn.setStyle(Paint.Style.STROKE);
        lijn.setStrokeWidth(Ui.dp(c, 1));
        // Alleen opnieuw tekenen als er iets schuift; anders blijft de balk stil en kost hij niets.
        achter.getViewTreeObserver().addOnScrollChangedListener(this::invalidate);
    }

    @Override
    protected void onSizeChanged(int b, int h, int ob, int oh) {
        vorm.reset();
        vorm.addRoundRect(0, 0, b, h, h / 2f, h / 2f, Path.Direction.CW);
        int licht = getContext().getColor(R.color.glas_rand);
        rand.setShader(new LinearGradient(0, 0, 0, h, licht, licht & 0x30FFFFFF, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        boolean glas = Build.VERSION.SDK_INT >= 31 && c.isHardwareAccelerated();
        if (glas) {
            c.save();
            c.clipPath(vorm);
            tekenVervaagd(c);
            c.restore();
        }
        verf.setColor(getContext().getColor(glas ? R.color.glas : R.color.glas_dicht));
        c.drawPath(vorm, verf);
        float d = rand.getStrokeWidth() / 2, r = getHeight() / 2f;
        // Buitenste haarlijn zodat het glas ook op een witte kaart loskomt, daarbinnen de lichtrand.
        lijn.setColor(getContext().getColor(R.color.glas_lijn));
        c.drawRoundRect(d, d, getWidth() - d, getHeight() - d, r, r, lijn);
        c.drawRoundRect(3 * d, 3 * d, getWidth() - 3 * d, getHeight() - 3 * d, r, r, rand);
    }

    @TargetApi(31)
    private void tekenVervaagd(Canvas c) {
        if (vervaagd == null) {
            RenderNode n = new RenderNode("glas");
            float straal = Ui.dp(getContext(), 18);
            n.setRenderEffect(RenderEffect.createBlurEffect(straal, straal, Shader.TileMode.CLAMP));
            vervaagd = n;
        }
        RenderNode n = (RenderNode) vervaagd;
        n.setPosition(0, 0, getWidth(), getHeight());
        RecordingCanvas r = n.beginRecording();
        r.drawColor(getContext().getColor(R.color.grond));
        r.translate(achter.getLeft() - getLeft(), achter.getTop() - getTop());
        if (achter.beeld.hasDisplayList()) r.drawRenderNode(achter.beeld);
        n.endRecording();
        c.drawRenderNode(n);
    }
}
