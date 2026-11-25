package com.gxgloveyoimiya.gboardoptimizer;

import android.graphics.Bitmap;
import android.graphics.Color;

/** 从图片提取适合做强调色的主色：按色相分桶，按"饱和度×亮度×面积"打分，取得分最高的色相。 */
final class ColorPick {
    private ColorPick() {
    }

    static Integer dominant(Bitmap src) {
        Bitmap b = Bitmap.createScaledBitmap(src, 64, 64, true);
        int[] px = new int[64 * 64];
        b.getPixels(px, 0, 64, 0, 0, 64, 64);
        final int bins = 36;
        double[] score = new double[bins];
        double[] sumS = new double[bins], sumV = new double[bins], sumX = new double[bins], sumY = new double[bins];
        float[] hsv = new float[3];
        double greySum = 0;
        long r = 0, g = 0, bl = 0;
        for (int c : px) {
            if (Color.alpha(c) < 128) continue;
            Color.colorToHSV(c, hsv);
            r += Color.red(c);
            g += Color.green(c);
            bl += Color.blue(c);
            if (hsv[1] < 0.2f || hsv[2] < 0.2f) {
                greySum++;
                continue;
            }
            int i = Math.min(bins - 1, (int) (hsv[0] / 360f * bins));
            double w = hsv[1] * hsv[2];
            score[i] += w;
            sumS[i] += hsv[1] * w;
            sumV[i] += hsv[2] * w;
            double rad = Math.toRadians(hsv[0]);
            sumX[i] += Math.cos(rad) * w;
            sumY[i] += Math.sin(rad) * w;
        }
        // 相邻桶合并打分，避免一个颜色被切成两半
        int best = -1;
        double bestScore = 0;
        for (int i = 0; i < bins; i++) {
            double s = score[i] + 0.5 * (score[(i + 1) % bins] + score[(i + bins - 1) % bins]);
            if (s > bestScore) {
                bestScore = s;
                best = i;
            }
        }
        if (best < 0 || score[best] <= 0) {
            // 几乎全是灰色的图：用平均色，提亮一点
            int n = px.length;
            Color.colorToHSV(Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n)), hsv);
            hsv[2] = Math.max(hsv[2], 0.6f);
            return Color.HSVToColor(hsv);
        }
        float h = (float) Math.toDegrees(Math.atan2(sumY[best], sumX[best]));
        if (h < 0) h += 360f;
        float s = (float) (sumS[best] / score[best]);
        float v = (float) (sumV[best] / score[best]);
        // 强调色要醒目：饱和度、亮度都拉到合适范围
        hsv[0] = h;
        hsv[1] = clamp(s, 0.45f, 0.85f);
        hsv[2] = clamp(v, 0.70f, 0.95f);
        return Color.HSVToColor(hsv);
    }

    private static float clamp(float x, float lo, float hi) {
        return Math.max(lo, Math.min(hi, x));
    }
}
