package local.macroj.data.macro;

import local.macroj.data.MacroKey;
import local.macroj.utils.Overlay;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Type;
import java.util.Timer;
import java.util.TimerTask;

@Component
@Scope("prototype")
@RequiredArgsConstructor
@Slf4j
public class ScreenProjection implements Macro {
    private final Overlay overlay;
    private final Robot robot;
    private final Overlay.OverlayLabel drawId = Overlay.getRandomLabel();
    private Rectangle source;
    private Rectangle target;
    private float opacity = 1f;
    private int refreshRate;
    private Timer timer;

    @Override
    public Type getParamsType() {
        return Params.class;
    }

    @Override
    public synchronized void setParams(Object param, MacroKey self) {
        if (!(param instanceof Params)) {
            throw new IllegalArgumentException("ScreenProjection requires source, target and refreshRate");
        }
        Params params = (Params) param;
        Rectangle newSource = requireRectangle(params.getSource(), "source");
        Rectangle newTarget = requireRectangle(params.getTarget(), "target");
        if (params.getRefreshRate() <= 0) {
            throw new IllegalArgumentException("ScreenProjection refreshRate must be positive (milliseconds)");
        }
        float transparency = params.getTransparency();
        if (!Float.isFinite(transparency) || transparency < 0f || transparency > 1f) {
            throw new IllegalArgumentException("ScreenProjection transparency must be between 0 and 1");
        }

        shutdown();
        source = newSource;
        target = newTarget;
        opacity = 1f - transparency;
        refreshRate = params.getRefreshRate();
    }

    private static Rectangle requireRectangle(Area area, String name) {
        if (area == null || area.getWidth() <= 0 || area.getHeight() <= 0) {
            throw new IllegalArgumentException("ScreenProjection " + name + " requires positive width and height");
        }
        return new Rectangle(area.getX(), area.getY(), area.getWidth(), area.getHeight());
    }

    @Override
    public synchronized void run() {
        if (timer != null) {
            shutdown();
            return;
        }
        if (source == null) {
            throw new IllegalStateException("ScreenProjection parameters have not been configured");
        }

        Timer activeTimer = new Timer("ScreenProjection", true);
        timer = activeTimer;
        activeTimer.schedule(new TimerTask() {
            @Override
            public void run() {
                refresh(activeTimer);
            }
        }, 0, refreshRate);
    }

    private synchronized void refresh(Timer activeTimer) {
        // A cancelled timer may already be waiting for this lock when the macro restarts.
        if (timer != activeTimer) {
            return;
        }
        try {
            BufferedImage image = robot.createScreenCapture(source);
            Rectangle destination = new Rectangle(target);
            float frameOpacity = opacity;
            overlay.draw(drawId, graphics -> {
                Graphics2D scaledGraphics = (Graphics2D) graphics.create();
                try {
                    scaledGraphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, frameOpacity));
                    scaledGraphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                            RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    scaledGraphics.drawImage(image, destination.x, destination.y,
                            destination.width, destination.height, null);
                } finally {
                    scaledGraphics.dispose();
                }
            });
        } catch (RuntimeException e) {
            log.error("ScreenProjection failed: source {}, target {}", source, target, e);
            shutdown();
        }
    }

    @Override
    public synchronized void shutdown() {
        if (timer != null) {
            timer.cancel();
            timer = null;
            overlay.clear(drawId);
        }
    }

    @Data
    public static class Params {
        private Area source;
        private Area target;
        private int refreshRate;
        private float transparency;
    }

    @Data
    public static class Area {
        private int x;
        private int y;
        private int width;
        private int height;
    }
}
