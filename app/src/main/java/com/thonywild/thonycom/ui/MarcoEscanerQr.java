package com.thonywild.thonycom.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

/** Guía visual de la cámara. La lectura se realiza sobre el fotograma completo. */
public class MarcoEscanerQr extends View {

    private final Paint pintura = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mascara = new Path();
    private final Path esquinas = new Path();
    private final RectF marco = new RectF();
    private final float densidad;
    private final int acento;

    public MarcoEscanerQr(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        densidad = getResources().getDisplayMetrics().density;
        acento = context.getColor(com.thonywild.thonycom.R.color.acento);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float lado = Math.min(getWidth() * 0.66f, getHeight() * 0.78f);
        float izquierda = (getWidth() - lado) / 2f;
        float arriba = (getHeight() - lado) / 2f;
        marco.set(izquierda, arriba, izquierda + lado, arriba + lado);

        mascara.reset();
        mascara.setFillType(Path.FillType.EVEN_ODD);
        mascara.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
        mascara.addRoundRect(marco, 12 * densidad, 12 * densidad, Path.Direction.CW);
        pintura.setStyle(Paint.Style.FILL);
        pintura.setColor(0x780A1013);
        canvas.drawPath(mascara, pintura);

        float l = marco.left;
        float r = marco.right;
        float t = marco.top;
        float b = marco.bottom;
        float tramo = 22 * densidad;
        float radio = 10 * densidad;
        esquinas.reset();
        esquinas.moveTo(l, t + tramo);
        esquinas.lineTo(l, t + radio);
        esquinas.quadTo(l, t, l + radio, t);
        esquinas.lineTo(l + tramo, t);
        esquinas.moveTo(r - tramo, t);
        esquinas.lineTo(r - radio, t);
        esquinas.quadTo(r, t, r, t + radio);
        esquinas.lineTo(r, t + tramo);
        esquinas.moveTo(l, b - tramo);
        esquinas.lineTo(l, b - radio);
        esquinas.quadTo(l, b, l + radio, b);
        esquinas.lineTo(l + tramo, b);
        esquinas.moveTo(r - tramo, b);
        esquinas.lineTo(r - radio, b);
        esquinas.quadTo(r, b, r, b - radio);
        esquinas.lineTo(r, b - tramo);
        pintura.setStyle(Paint.Style.STROKE);
        pintura.setStrokeWidth(3 * densidad);
        pintura.setStrokeCap(Paint.Cap.ROUND);
        pintura.setStrokeJoin(Paint.Join.ROUND);
        pintura.setColor(acento);
        canvas.drawPath(esquinas, pintura);
    }
}
