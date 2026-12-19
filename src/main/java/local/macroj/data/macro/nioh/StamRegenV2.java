package local.macroj.data.macro.nioh;

import com.google.gson.reflect.TypeToken;
import local.macroj.data.Key;
import local.macroj.data.KeyObservable;
import local.macroj.data.MacroKey;
import local.macroj.data.macro.Macro;
import local.macroj.data.macro.eldenring.data.KeyActions;
import local.macroj.sender.Sender;
import local.macroj.service.MacroListener;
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
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
@RequiredArgsConstructor
@Scope("prototype")
@Slf4j
public class StamRegenV2 implements Macro {

    public static final Color RED_LINE = new Color(240, 170, 150);
    public static final Color RED_LINE1 = new Color(233, 128, 112);
    public static final Color BLUE_LINE = new Color(234, 254, 255);

    private final Sender sender;
    private final Overlay overlay;
    private final MacroListener mainListener;

    private static final AtomicBoolean isInterrupted = new AtomicBoolean(false);
    private static final AtomicBoolean isStarted = new AtomicBoolean(false);
    private StagRegenData macroData;


    @Override
    public void run() {
        if (!isStarted.get()) {
            Executors.newSingleThreadExecutor().execute(new RegenDaemon());
            isStarted.set(true);
            isInterrupted.set(false);
            toggleOverlay();
            if(macroData.isSpiritChangeActive) {
                macroData.spiritPixelColor = ScreenPicker.pickRGBColor(macroData.spiritPixelX, macroData.spiritPixelY);
            }
        } else {
            isStarted.set(false);
            isInterrupted.set(true);
            toggleOverlay();
        }
    }

    private void toggleOverlay(){
        overlay.draw(Overlay.getRandomLabel(), graphics -> {
            try {
                if(isStarted.get()) {
                    InputStream image = Files.newInputStream(Paths.get(macroData.buffActiveImagePath));
                    BufferedImage scaledImage = Overlay.scale(ImageIO.read(image), 50, 50);
                    graphics.setColor(new Color(1f,0f,0f,.5f));
                    graphics.drawImage(scaledImage, 0, 80, null);
                } else {
                    overlay.clean();
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
    }

    @Override
    public void setParams(Object param, MacroKey self) {
        StagRegenData params = (StagRegenData) param;
        macroData = params;
    }

    class RegenDaemon implements Runnable, KeyObservable {

        private long lastChangeKeyPressed = 0;
        private final long ignoreChangeSpiritInterval = 200;
        //expecting we change spirit to desired, no need to check further
        private final long maxChangeSpiritInterval = 2000;

        @Override
        public void run() {
            log.info("Trying to subscribe to key events");
            mainListener.subscribeToEvents(this);

            while (!isInterrupted.get()) {
                try {

                    BufferedImage img = ScreenPicker.screenshot();

                    int length = 0;
                    boolean found = false;
                    //log.debug("NEW LOOP +++++++++++++++++++++++++++++++++++++ ");
                    for (int i = macroData.staminaBarStartX; i < macroData.staminaBarEndX; i++) {
                        Color pixel = new Color(img.getRGB(i, macroData.staminaBarY));
                        //r=108,g=120,b=214
                        if (ScreenPicker.colorCloseTo(pixel, BLUE_LINE, 15)) {
                            found = true;
                            continue;
                        }

                        if (found && (ScreenPicker.colorCloseTo(pixel, RED_LINE, 20) || ScreenPicker.colorCloseTo(pixel, RED_LINE1, 20))) {
                            length++;
                        }
                    }

                    if (length != 0) {
                        log.debug("{}", length);
                        Thread.sleep((long)(length * macroData.ratio));
                        sender.sendKey(macroData.staminaRegenKey, 30);
                    }

                    //SPIRIT
                    boolean isNotPressedRecently = System.currentTimeMillis() - lastChangeKeyPressed > ignoreChangeSpiritInterval;
                    boolean isMaxIntervalExceeded = System.currentTimeMillis() - lastChangeKeyPressed > maxChangeSpiritInterval;
                    log.debug("Spirit change active {} is not pressed recently {} and max interval exceeded {}: {}/{}", macroData.isSpiritChangeActive, isNotPressedRecently, isMaxIntervalExceeded, System.currentTimeMillis(), lastChangeKeyPressed);
                    if(macroData.isSpiritChangeActive && isNotPressedRecently && !isMaxIntervalExceeded) {
                        Color pixel = ScreenPicker.pickRGBColor(macroData.spiritPixelX, macroData.spiritPixelY);
                        log.debug("Comparing expected {} with actual {}", macroData.spiritPixelColor, pixel);
                        if (!ScreenPicker.colorCloseTo(pixel, macroData.spiritPixelColor, 20)) {
                            sender.sendKey(macroData.changeSpiritKey, 500);
                        }
                    }

                    Thread.sleep(100);

                } catch (IOException | InterruptedException e) {
                    mainListener.unsubscribeToEvents(this);
                    e.printStackTrace();
                }
            }
            mainListener.unsubscribeToEvents(this);
            isInterrupted.set(false);
        }

        @Override
        public void keyActionNotification(Key key, KeyActions actions) {
            if(key == macroData.changeSpiritKey) {
                lastChangeKeyPressed = System.currentTimeMillis();
            }
        }
    }

    @Override
    public Type getParamsType() {
        return TypeToken.get(StagRegenData.class).getType();
    }

    @Data
    public static class StagRegenData {
        private final String buffActiveImagePath;

        //stam regen settings
        private final Key staminaRegenKey;
        private final int staminaBarStartX;
        private final int staminaBarEndX;
        private final int staminaBarY;
        private final double ratio;

        //spirit change settings
        private final boolean isSpiritChangeActive;
        private final Key changeSpiritKey;
        private final int spiritPixelX;
        private final int spiritPixelY;
        private Color spiritPixelColor;
    }
}
