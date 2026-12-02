package com.example;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class DrawingCanvasView extends View {

    private Path currentPath;
    private Paint currentPaint;
    private Bitmap canvasBitmap;
    private Canvas drawCanvas;

    private int currentColor = Color.RED;
    private float strokeWidth = 12f;
    private boolean isEraser = false;

    private List<DrawPath> paths = new ArrayList<>();

    public static class DrawPath {
        public Path path;
        public Paint paint;

        public DrawPath(Path path, Paint paint) {
            this.path = path;
            this.paint = paint;
        }
    }

    public DrawingCanvasView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        currentPath = new Path();
        currentPaint = createPaint(currentColor, strokeWidth, false);
    }

    private Paint createPaint(int color, float width, boolean eraser) {
        Paint p = new Paint();
        p.setAntiAlias(true);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(width);

        if (eraser) {
            p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        } else {
            p.setColor(color);
        }
        return p;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            canvasBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            drawCanvas = new Canvas(canvasBitmap);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (canvasBitmap != null) {
            canvas.drawBitmap(canvasBitmap, 0, 0, null);
        }
        canvas.drawPath(currentPath, currentPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float touchX = event.getX();
        float touchY = event.getY();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                currentPath.reset();
                currentPath.moveTo(touchX, touchY);
                break;
            case MotionEvent.ACTION_MOVE:
                currentPath.lineTo(touchX, touchY);
                break;
            case MotionEvent.ACTION_UP:
                if (drawCanvas != null) {
                    drawCanvas.drawPath(currentPath, currentPaint);
                }
                paths.add(new DrawPath(new Path(currentPath), new Paint(currentPaint)));
                currentPath.reset();
                break;
            default:
                return false;
        }

        invalidate();
        return true;
    }

    public void setColor(int color) {
        this.currentColor = color;
        this.isEraser = false;
        this.currentPaint = createPaint(currentColor, strokeWidth, false);
    }

    public void setStrokeWidth(float width) {
        this.strokeWidth = width;
        this.currentPaint = createPaint(currentColor, strokeWidth, isEraser);
    }

    public void setEraserMode(boolean eraser) {
        this.isEraser = eraser;
        this.currentPaint = createPaint(currentColor, strokeWidth * 2, eraser);
    }

    public void clearCanvas() {
        paths.clear();
        if (drawCanvas != null) {
            drawCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        }
        invalidate();
    }

    public Bitmap getBitmapOverlay() {
        return canvasBitmap;
    }

    public void setBitmapOverlay(Bitmap bitmap) {
        if (bitmap != null && drawCanvas != null) {
            clearCanvas();
            drawCanvas.drawBitmap(bitmap, 0, 0, null);
            invalidate();
        }
    }
}
