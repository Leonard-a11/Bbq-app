package app.schermtijd;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** Getekende barbecue: gloeiende kolen en rook zolang er een gerecht op ligt. */
class GrillView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF vak = new RectF();
    private String gerecht = "";
    private boolean aan;

    GrillView(Context c) { super(c); }

    void zet(String gerecht, boolean aan) {
        this.gerecht = gerecht;
        this.aan = aan;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density, x = getWidth() / 2f, rooster = 92 * d, r = 74 * d;
        boolean beweeg = aan && ValueAnimator.areAnimatorsEnabled();
        float t = beweeg ? SystemClock.uptimeMillis() % 60_000 / 1000f : 1;

        // poten
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(5 * d);
        p.setColor(0xFF6B6B72);
        c.drawLine(x - 38 * d, rooster + 45 * d, x - 54 * d, rooster + 84 * d, p);
        c.drawLine(x + 38 * d, rooster + 45 * d, x + 54 * d, rooster + 84 * d, p);
        // ketel
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF34343A);
        vak.set(x - r, rooster - 56 * d, x + r, rooster + 58 * d);
        c.drawArc(vak, 0, 180, true, p);
        // gloed boven de kolen
        if (aan) {
            float kracht = .75f + .25f * (float) Math.sin(t * 2.2);
            p.setShader(new RadialGradient(x, rooster, r, ((int) (150 * kracht) << 24) | 0xFF7A1A, 0x00FF7A1A, Shader.TileMode.CLAMP));
            c.drawCircle(x, rooster, r, p);
            p.setShader(null);
        }
        // kolen
        for (int i = 0; i < 7; i++) {
            float gloei = aan ? .5f + .5f * (float) Math.sin(t * 1.7 + i * 1.9) : 0;
            p.setColor(aan ? meng(0xFFC93A0A, 0xFFFFB03A, gloei) : 0xFF56565E);
            c.drawCircle(x + (i - 3) * 17 * d, rooster + (i % 2 == 0 ? 13 : 17) * d, 9 * d, p);
        }
        // rooster
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4 * d);
        p.setColor(0xFF8E8E96);
        c.drawLine(x - r - 6 * d, rooster, x + r + 6 * d, rooster, p);
        p.setStyle(Paint.Style.FILL);
        // rook
        if (aan) for (int i = 0; i < 4; i++) {
            float h = (t * .35f + i * .25f) % 1;
            p.setColor(getContext().getColor(R.color.zacht));
            p.setAlpha((int) (60 * (1 - h)));
            c.drawCircle(x + (float) Math.sin(h * 5 + i) * 14 * d + (i - 1.5f) * 20 * d, rooster - (34 + 52 * h) * d, (5 + 9 * h) * d, p);
        }
        p.setAlpha(255);
        p.setColor(0xFF000000);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(46 * d);
        c.drawText(gerecht, x, rooster - 6 * d, p);

        // Rustig tempo is genoeg, en alleen als het in beeld is.
        if (beweeg && isShown()) postInvalidateDelayed(60);
    }

    private static int meng(int a, int b, float f) {
        int uit = 0xFF000000;
        for (int s = 0; s <= 16; s += 8) uit |= Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * f) << s;
        return uit;
    }
}
