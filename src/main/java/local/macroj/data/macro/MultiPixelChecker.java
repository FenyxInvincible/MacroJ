package local.macroj.data.macro;

import com.google.gson.reflect.TypeToken;
import local.macroj.data.MacroBaseActionData;
import local.macroj.data.MacroIconData;
import local.macroj.data.MacroKey;
import local.macroj.sender.Sender;
import local.macroj.utils.Overlay;
import local.macroj.utils.ScreenPicker;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

@Component
@Scope("prototype")
@RequiredArgsConstructor
@Slf4j
public class MultiPixelChecker implements Macro {

    private final Sender sender;
    private final Overlay overlay;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = Executors.defaultThreadFactory().newThread(r);
        thread.setDaemon(true);
        return thread;
    });
    private MultiPixelCheckerData data;
    private MacroKey initiator;
    private Future<?> daemon;

    @Override
    public Type getParamsType() {
        return TypeToken.get(MultiPixelCheckerData.class).getType();
    }

    @Override
    public void setParams(Object param, MacroKey self) {
        MultiPixelCheckerData data = (MultiPixelCheckerData) param;
        if (data == null || data.getPixels() == null || data.getPixels().isEmpty()) {
            throw new IllegalArgumentException("MultiPixelChecker requires at least one pixel");
        }
        for (Pixel pixel : data.getPixels()) {
            if (pixel == null || pixel.getX() == null || pixel.getY() == null) {
                throw new IllegalArgumentException("Each pixel requires x and y coordinates");
            }
        }
        this.data = data;
        this.initiator = self;
    }

    @Override
    public void run() {
        if (daemon == null) {
            daemon = executor.submit(new PixelHunterDaemon(data));
            log.info("Daemon is created");
        } else {
            log.info("Stopping the daemon...");
            daemon.cancel(true);
            daemon = null;
            log.info("Success");
        }
    }

    @Override
    public void shutdown() {
        executor.shutdownNow();
        log.info("Macro MultiPixelChecker has been terminated by shutdown");
    }

    protected Color pickColor(int x, int y) {
        return ScreenPicker.pickRGBColor(x, y);
    }

    protected BooleanSupplier createCondition(MultiPixelCheckerData data) {
        List<BooleanSupplier> checks = data.getPixels().stream().map(pixel -> {
            Color desiredColor = pixel.getDesiredColor() != null ?
                    pixel.getDesiredColor() : pickColor(pixel.getX(), pixel.getY());
            return (BooleanSupplier) () -> pixel.isEquality() ==
                    pickColor(pixel.getX(), pixel.getY()).equals(desiredColor);
        }).collect(Collectors.toList());
        return () -> data.isAny() ?
                checks.stream().anyMatch(BooleanSupplier::getAsBoolean) :
                checks.stream().allMatch(BooleanSupplier::getAsBoolean);
    }

    @RequiredArgsConstructor
    private class PixelHunterDaemon implements Runnable {
        private final MultiPixelCheckerData data;

        @Override
        public void run() {
            BooleanSupplier condition = createCondition(data);
            Overlay.OverlayLabel drawId = createIcon();
            try {
                log.info("Daemon has started checking pixels");
                while (!Thread.interrupted()) {
                    if (condition.getAsBoolean()) {
                        sender.handleMacroBaseActions(data.getKeys(), initiator);
                        log.info("Keys were sent: {}", data.getKeys());
                    } else {
                        Thread.sleep(data.getRefreshTimeMs());
                    }
                }
            } catch (InterruptedException e) {
                log.debug("Thread was interrupted by InterruptedException");
                Thread.currentThread().interrupt();
            } finally {
                if (drawId != null) {
                    overlay.clear(drawId);
                    log.info("Clearing icon ({})", drawId);
                }
            }
        }

        private Overlay.OverlayLabel createIcon() {
            MacroIconData icon = data.getIcon();
            try (InputStream image = Files.newInputStream(Paths.get(icon.getImagePath()))) {
                BufferedImage source = ImageIO.read(image);
                if (source == null) {
                    throw new IOException("Unsupported image format: " + icon.getImagePath());
                }
                BufferedImage scaledImage = Overlay.scale(source, icon.getWidth(), icon.getHeight());
                Overlay.OverlayLabel drawId = Overlay.getRandomLabel();
                log.info("Drawing icon {}({})", icon.getImagePath(), drawId);
                overlay.draw(drawId, graphics ->
                        graphics.drawImage(scaledImage, icon.getX(), icon.getY(), null));
                return drawId;
            } catch (IOException e) {
                log.error("Unable to load icon {}", icon.getImagePath(), e);
                return null;
            }
        }
    }

    @Data
    public static class MultiPixelCheckerData {
        private List<Pixel> pixels;
        private boolean any = false;
        private int refreshTimeMs = 200;
        private List<MacroBaseActionData> keys;
        private MacroIconData icon = new MacroIconData();
    }

    @Data
    public static class Pixel {
        private Integer x;
        private Integer y;
        private boolean equality = true;
        private Color desiredColor;
    }
}
