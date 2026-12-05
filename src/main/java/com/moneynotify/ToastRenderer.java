package com.moneynotify;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Tiers (valor recebido):
 * 1 = 1k   faíscas verdes
 * 2 = 10k  chuva de moedas
 * 3 = 100k fogos de artifício
 * 4 = 1m   BURACO NEGRO
 * 5 = 10m  raios elétricos
 * 6 = 100m supernova (ondas de choque + explosão)
 * 7 = 1b   buraco negro gigante + ondas + chuva de ouro + borda arco-íris
 */
public final class ToastRenderer {
    private static final int W = 156, H = 34;
    private static final float TAU = (float) (Math.PI * 2);
    private static final List<Toast> TOASTS = new ArrayList<>();
    private static final Random RNG = new Random();

    private static final float[] FW_DELAY = {0.15f, 0.55f, 0.95f};
    private static final int[] FW_COL = {rgb(255, 90, 90), rgb(90, 200, 255), rgb(255, 230, 90)};

    private static final class Toast {
        final boolean receive;
        final double amount;
        final String player;
        final int tier;
        final long start = System.nanoTime();
        final long seed;
        final float duration;
        float curY = -1;

        final float[] px, py, vx, vy;                      // partículas (moedas / supernova)
        final float[] sx = new float[10], sy = new float[10], sp = new float[10];   // faíscas
        final float[] fx = new float[3], fy = new float[3];                         // fogos
        final float[] ba = new float[36], br = new float[36], bp = new float[36];   // buraco negro
        final float[] rx = new float[70], ry = new float[70], rv = new float[70];   // chuva de ouro

        Toast(boolean receive, double amount, String player, int tier) {
            this.receive = receive;
            this.amount = amount;
            this.player = player == null ? "" : player;
            this.tier = tier;
            Config c = Config.get();
            this.duration = tier == 0 ? c.normalDuration : c.bigDuration + (tier >= 5 ? 1.5f : 0f);
            this.seed = RNG.nextLong();

            int n = tier == 2 ? 24 : (tier == 6 ? 60 : 0);
            px = new float[n]; py = new float[n]; vx = new float[n]; vy = new float[n];
            for (int i = 0; i < n; i++) {
                px[i] = RNG.nextFloat() * W;
                py[i] = RNG.nextFloat() * H;
                if (tier == 6) {
                    vx[i] = (RNG.nextFloat() - 0.5f) * 220f;
                    vy[i] = (RNG.nextFloat() - 0.5f) * 150f;
                } else {
                    vx[i] = (RNG.nextFloat() - 0.5f) * 90f;
                    vy[i] = -(25f + RNG.nextFloat() * 80f);
                }
            }
            for (int i = 0; i < 10; i++) {
                sx[i] = -10 + RNG.nextFloat() * (W + 20);
                sy[i] = -10 + RNG.nextFloat() * (H + 20);
                sp[i] = RNG.nextFloat() * TAU;
            }
            for (int i = 0; i < 3; i++) {
                fx[i] = -60 + RNG.nextFloat() * (W - 30);
                fy[i] = H * 0.5f + RNG.nextFloat() * 45f;
            }
            for (int i = 0; i < ba.length; i++) {
                ba[i] = RNG.nextFloat() * TAU;
                br[i] = 55f + RNG.nextFloat() * 50f;
                bp[i] = RNG.nextFloat();
            }
            for (int i = 0; i < rx.length; i++) {
                rx[i] = RNG.nextFloat();
                ry[i] = -RNG.nextFloat() * 90f;
                rv[i] = 130f + RNG.nextFloat() * 140f;
            }
        }
    }

    // ------------------------------------------------------------------ API
    public static void add(boolean receive, double amount, String player) {
        Config c = Config.get();
        int tier = (receive || c.animateOnSend) ? Config.tierOf(amount) : 0;
        TOASTS.add(new Toast(receive, amount, player, tier));
        while (TOASTS.size() > Math.max(1, c.maxToasts)) TOASTS.remove(0);
        if (c.playSounds) playSound(receive, tier);
    }

    private static void play(SoundEvent s, float pitch) {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(s, pitch));
    }

    private static void playSound(boolean receive, int tier) {
        switch (tier) {
            case 0 -> play(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, receive ? 1.2f : 0.8f);
            case 1 -> play(SoundEvents.ENTITY_PLAYER_LEVELUP, 1.3f);
            case 2 -> play(SoundEvents.ENTITY_PLAYER_LEVELUP, 1.0f);
            case 3 -> { play(SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.0f); play(SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE, 1.0f); }
            case 4 -> play(SoundEvents.BLOCK_BEACON_ACTIVATE, 0.5f);
            case 5 -> play(SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 1.1f);
            case 6 -> { play(SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.6f); play(SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 0.8f); }
            default -> { play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f); play(SoundEvents.BLOCK_BEACON_ACTIVATE, 0.6f); play(SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f); }
        }
    }

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        if (TOASTS.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden) return;

        long now = System.nanoTime();
        TOASTS.removeIf(t -> (now - t.start) / 1e9f > t.duration);

        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        for (int i = 0; i < TOASTS.size(); i++) {
            draw(ctx, mc.textRenderer, TOASTS.get(i), i, sw, sh, now);
        }
    }

    // ------------------------------------------------------------------ toast
    private static int accent(Toast t, float age) {
        return switch (t.tier) {
            case 0 -> t.receive ? rgb(85, 235, 110) : rgb(240, 90, 90);
            case 1 -> rgb(120, 255, 170);
            case 2 -> rgb(255, 200, 40);
            case 3 -> rgb(255, 110, 200);
            case 4 -> rgb(180, 100, 255);
            case 5 -> rgb(120, 210, 255);
            case 6 -> rgb(255, 130, 45);
            default -> hsv(age * 0.6f, 0.75f, 1f);
        };
    }

    private static void draw(DrawContext ctx, TextRenderer tr, Toast t, int idx, int sw, int sh, long now) {
        float age = (now - t.start) / 1e9f;

        float targetY = 6 + idx * (H + 4);
        if (t.curY < 0) t.curY = targetY; else t.curY += (targetY - t.curY) * 0.2f;

        float ease = easeOutBack(clamp(age / 0.35f, 0, 1));
        float fade = age > t.duration - 0.4f ? clamp((t.duration - age) / 0.4f, 0, 1) : 1f;
        int a = (int) (255 * fade);
        if (a < 5) return;

        // efeitos de tela inteira (flash / chuva) ficam atrás do toast
        screenFx(ctx, t, age, fade, sw, sh);

        float x = (sw - W - 6) + (1f - ease) * (W + 12);
        float y = t.curY;
        if (t.tier >= 5 && age < 0.6f) x += sin(age * 90f) * 3f * (1f - age / 0.6f);

        float pop = t.tier > 0 ? 1f + (0.05f + 0.02f * t.tier) * sin((float) Math.PI * clamp(age / 0.6f, 0, 1)) : 1f;

        int acc = accent(t, age);

        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x + W / 2f, y + H / 2f);
        m.scale(pop, pop);
        m.translate(-W / 2f, -H / 2f);

        // fundo
        ctx.fill(0, 0, W, H, argb((int) (225 * fade), 18, 18, 22));

        // borda
        int border;
        if (t.tier > 0) {
            float pulse = 0.5f + 0.5f * sin(age * 6f);
            border = withAlpha(mix(acc, rgb(255, 255, 255), pulse * 0.55f), a);
        } else {
            border = withAlpha(acc, (int) (a * 0.8f));
        }
        ctx.fill(0, 0, W, 1, border);
        ctx.fill(0, H - 1, W, H, border);
        ctx.fill(0, 0, 1, H, border);
        ctx.fill(W - 1, 0, W, H, border);
        ctx.fill(1, 1, 4, H - 1, withAlpha(acc, a));

        // brilho passando
        if (t.tier >= 3) {
            float cycle = (age % 1.3f) / 1.3f;
            int bx = (int) (cycle * (W + 24)) - 12;
            int x1 = Math.max(bx, 5), x2 = Math.min(bx + 10, W - 1);
            if (x2 > x1) ctx.fill(x1, 1, x2, H - 1, argb((int) (45 * fade), 255, 255, 255));
        }
        // flash inicial
        if (t.tier >= 5 && age < 0.4f) {
            ctx.fill(0, 0, W, H, argb((int) (150 * (1f - age / 0.4f) * fade), 255, 245, 190));
        }

        // efeito especial da faixa (atrás do texto)
        effects(ctx, t, age, fade);

        // textos
        String label = t.receive ? "Recebido" : "Enviado";
        if (!t.player.isEmpty()) label += (t.receive ? " de " : " para ") + t.player;
        label = tr.trimToWidth(label, W - 16);
        ctx.drawTextWithShadow(tr, label, 10, 6, argb(a, 190, 190, 190));

        String amountText = (t.receive ? "+ " : "- ") + Config.get().currencySymbol + MoneyParser.format(t.amount);
        ctx.drawTextWithShadow(tr, amountText, 10, 19, withAlpha(acc, a));

        m.popMatrix();
    }

    // ------------------------------------------------------------------ efeitos
    private static void screenFx(DrawContext ctx, Toast t, float age, float fade, int sw, int sh) {
        if (t.tier >= 5 && age < 0.45f) {
            int col = t.tier == 5 ? rgb(170, 215, 255) : (t.tier == 6 ? rgb(255, 150, 60) : rgb(255, 225, 120));
            int al = (int) ((t.tier == 7 ? 95 : 70) * (1f - age / 0.45f) * fade);
            ctx.fill(0, 0, sw, sh, withAlpha(col, al));
        }
        if (t.tier == 7 && age < 3.6f) {
            int al = (int) (220 * fade * (1f - age / 3.6f));
            for (int i = 0; i < t.rx.length; i++) {
                int rx = (int) (t.rx[i] * sw);
                int ry = (int) (t.ry[i] + t.rv[i] * age);
                if (ry > sh) continue;
                int col = (i % 2 == 0) ? rgb(255, 205, 50) : rgb(255, 240, 160);
                ctx.fill(rx, ry, rx + 2, ry + 7, withAlpha(col, al));
            }
        }
    }

    private static void effects(DrawContext ctx, Toast t, float age, float fade) {
        switch (t.tier) {
            case 1 -> sparkles(ctx, t, age, fade);
            case 2 -> particles(ctx, t, age, fade);
            case 3 -> fireworks(ctx, t, age, fade);
            case 4 -> blackHole(ctx, t, age, fade, 1f);
            case 5 -> lightning(ctx, t, age, fade);
            case 6 -> { shockwaves(ctx, age, fade, rgb(255, 150, 50), 3); particles(ctx, t, age, fade); }
            case 7 -> { blackHole(ctx, t, age, fade, 1.3f); shockwaves(ctx, age, fade, rgb(255, 225, 120), 4); }
            default -> { }
        }
    }

    // tier 1: faíscas piscando
    private static void sparkles(DrawContext ctx, Toast t, float age, float fade) {
        for (int i = 0; i < t.sx.length; i++) {
            float b = 0.5f + 0.5f * sin(age * 7f + t.sp[i]);
            int al = (int) (255 * b * fade * clamp((age - 0.15f) * 4f, 0, 1));
            int col = (i % 2 == 0) ? rgb(140, 255, 190) : rgb(255, 255, 255);
            int x = (int) t.sx[i], y = (int) t.sy[i];
            ctx.fill(x - 2, y, x + 3, y + 1, withAlpha(col, al));
            ctx.fill(x, y - 2, x + 1, y + 3, withAlpha(col, al));
        }
    }

    // tier 2 e 6: partículas lançadas
    private static void particles(DrawContext ctx, Toast t, float age, float fade) {
        float life = t.tier == 6 ? 1.8f : 1.4f;
        if (age >= life) return;
        float l = 1f - age / life;
        int size = t.tier == 6 ? 3 : 2;
        for (int i = 0; i < t.px.length; i++) {
            int x = (int) (t.px[i] + t.vx[i] * age);
            int y = (int) (t.py[i] + t.vy[i] * age + 40f * age * age);
            int col;
            if (t.tier == 6) col = (i % 3 == 0) ? rgb(255, 240, 150) : (i % 3 == 1 ? rgb(255, 150, 40) : rgb(255, 80, 30));
            else col = (i % 3 == 0) ? rgb(255, 245, 160) : (i % 3 == 1 ? rgb(255, 200, 40) : rgb(255, 160, 20));
            dot(ctx, x, y, size, withAlpha(col, (int) (255 * l * fade)));
        }
    }

    // tier 3: 3 fogos de artifício
    private static void fireworks(DrawContext ctx, Toast t, float age, float fade) {
        for (int b = 0; b < 3; b++) {
            float bt = age - FW_DELAY[b];
            if (bt < 0 || bt > 1.3f) continue;
            float l = 1f - bt / 1.3f;
            if (bt < 0.1f) {
                int fx = (int) t.fx[b], fy = (int) t.fy[b];
                ctx.fill(fx - 3, fy - 3, fx + 4, fy + 4, argb((int) (255 * fade), 255, 255, 255));
            }
            for (int k = 0; k < 22; k++) {
                float ang = k * TAU / 22f + b * 0.4f;
                float spd = 48f + (k % 3) * 20f;
                int x = (int) (t.fx[b] + cos(ang) * spd * bt);
                int y = (int) (t.fy[b] + sin(ang) * spd * bt + 35f * bt * bt);
                dot(ctx, x, y, 2, withAlpha(FW_COL[b], (int) (255 * l * fade)));
            }
        }
    }

    // tier 4 e 7: BURACO NEGRO com disco de acreção e matéria sendo sugada
    private static void blackHole(DrawContext ctx, Toast t, float age, float fade, float scale) {
        float cx = W / 2f, cy = H / 2f;
        float grow = clamp(age / 0.6f, 0, 1);
        float R = 11f * scale * grow;

        for (int i = 0; i < t.ba.length; i++) {
            float p = (age * 0.55f + t.bp[i]) % 1f;
            float r = t.br[i] * scale * (1f - p) * (1f - p);
            float ang = t.ba[i] + p * 6f;
            int x = (int) (cx + cos(ang) * r * 1.5f);
            int y = (int) (cy + sin(ang) * r * 0.8f);
            int al = (int) (230 * fade * Math.min(1f, p * 3f) * grow);
            dot(ctx, x, y, 2, argb(al, 225, 195, 255));
        }
        accretion(ctx, age, fade, scale, grow, cx, cy, false);   // metade de trás do disco
        fillCircle(ctx, (int) cx, (int) cy, (int) (R + 2), argb((int) (90 * fade), 150, 80, 255));
        fillCircle(ctx, (int) cx, (int) cy, (int) R, argb((int) (250 * fade), 0, 0, 0));
        accretion(ctx, age, fade, scale, grow, cx, cy, true);    // metade da frente
    }

    private static void accretion(DrawContext ctx, float age, float fade, float scale, float grow,
                                  float cx, float cy, boolean front) {
        for (int j = 0; j < 3; j++) {
            float a0 = (26f + j * 13f) * scale * grow;
            int n = 34;
            for (int k = 0; k < n; k++) {
                float ang = k * TAU / n + age * (2.4f - 0.6f * j);
                float s = sin(ang);
                if ((s >= 0) != front) continue;
                int x = (int) (cx + cos(ang) * a0);
                int y = (int) (cy + s * a0 * 0.28f);
                float bright = 0.45f + 0.55f * (0.5f + 0.5f * cos(ang - age * 1.5f));
                int col = mix(rgb(255, 175, 70), rgb(190, 110, 255), j / 2f);
                dot(ctx, x, y, 2, withAlpha(col, (int) (230 * fade * bright * grow)));
            }
        }
    }

    // tier 5: raios elétricos
    private static void lightning(DrawContext ctx, Toast t, float age, float fade) {
        if (age > 3.2f) return;
        int step = (int) (age / 0.12f);
        if (step % 4 == 3) return;                       // pisca
        Random r = new Random(t.seed + step * 7919L);
        for (int b = 0; b < 3; b++) {
            float x0 = -110 + r.nextFloat() * 30f;
            float y0 = r.nextFloat() * (H + 50);
            float x1 = 12 + r.nextFloat() * (W - 24);
            float y1 = H / 2f;
            bolt(ctx, x0, y0, x1, y1, r, (int) (255 * fade));
        }
    }

    private static void bolt(DrawContext ctx, float x0, float y0, float x1, float y1, Random r, int alpha) {
        int segs = 8;
        float ox = x0, oy = y0;
        for (int i = 1; i <= segs; i++) {
            float f = i / (float) segs;
            float nx = x0 + (x1 - x0) * f + (i == segs ? 0 : (r.nextFloat() - 0.5f) * 20f);
            float ny = y0 + (y1 - y0) * f + (i == segs ? 0 : (r.nextFloat() - 0.5f) * 20f);
            line(ctx, ox, oy, nx, ny, alpha);
            ox = nx; oy = ny;
        }
    }

    private static void line(DrawContext ctx, float x0, float y0, float x1, float y1, int alpha) {
        float dx = x1 - x0, dy = y1 - y0;
        int steps = (int) Math.max(Math.abs(dx), Math.abs(dy));
        if (steps < 1) steps = 1;
        for (int i = 0; i <= steps; i++) {
            float f = i / (float) steps;
            int x = (int) (x0 + dx * f), y = (int) (y0 + dy * f);
            ctx.fill(x - 1, y - 1, x + 2, y + 2, withAlpha(rgb(110, 200, 255), alpha / 3));
            ctx.fill(x, y, x + 1, y + 1, withAlpha(0xFFFFFF, alpha));
        }
    }

    // tier 6 e 7: ondas de choque circulares
    private static void shockwaves(DrawContext ctx, float age, float fade, int color, int count) {
        float cx = W / 2f, cy = H / 2f;
        for (int w = 0; w < count; w++) {
            float bt = age - 0.12f - w * 0.4f;
            if (bt < 0 || bt > 1.4f) continue;
            float rad = bt * 120f;
            int al = (int) (230 * (1f - bt / 1.4f) * fade);
            int n = 64;
            for (int k = 0; k < n; k++) {
                float ang = k * TAU / n;
                dot(ctx, (int) (cx + cos(ang) * rad), (int) (cy + sin(ang) * rad), 2, withAlpha(color, al));
            }
        }
    }

    // ------------------------------------------------------------------ helpers
    private static void dot(DrawContext ctx, int x, int y, int s, int color) {
        ctx.fill(x, y, x + s, y + s, color);
    }

    private static void fillCircle(DrawContext ctx, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(r * r - dy * dy);
            ctx.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private static float sin(float v) { return (float) Math.sin(v); }
    private static float cos(float v) { return (float) Math.cos(v); }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    private static float easeOutBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    private static int rgb(int r, int g, int b) { return (r << 16) | (g << 8) | b; }
    private static int argb(int a, int r, int g, int b) { return (clampI(a) << 24) | (r << 16) | (g << 8) | b; }
    private static int withAlpha(int rgb, int a) { return (clampI(a) << 24) | (rgb & 0xFFFFFF); }
    private static int clampI(int v) { return Math.max(0, Math.min(255, v)); }

    private static int mix(int c1, int c2, float t) {
        int r = (int) (((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
        int g = (int) (((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
        int b = (int) ((c1 & 255) * (1 - t) + (c2 & 255) * t);
        return rgb(r, g, b);
    }

    private static int hsv(float h, float s, float v) {
        h = h - (float) Math.floor(h);
        float f = h * 6f;
        int i = (int) f;
        float ff = f - i;
        float p = v * (1 - s), q = v * (1 - s * ff), u = v * (1 - s * (1 - ff));
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = u; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = u; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = u; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return rgb((int) (r * 255), (int) (g * 255), (int) (b * 255));
    }

    private ToastRenderer() {}
}
