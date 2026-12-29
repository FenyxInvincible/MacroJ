package local.macroj.data.macro;

import com.google.gson.reflect.TypeToken;
import local.macroj.data.MacroKey;
import local.macroj.sender.Sender;
import local.macroj.utils.Overlay;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.awt.*;
import java.lang.reflect.Type;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

@Component
@Scope("prototype")
public class MultiPixelChecker extends PixelChecker {

    public MultiPixelChecker(Sender sender, Overlay overlay) {
        super(sender, overlay);
    }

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
        super.setParams(data, self);
    }

    @Override
    protected BooleanSupplier createCondition(PixelCheckerData params) {
        MultiPixelCheckerData data = (MultiPixelCheckerData) params;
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

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class MultiPixelCheckerData extends PixelCheckerData {
        private List<Pixel> pixels;
        private boolean any = false;
    }

    @Data
    public static class Pixel {
        private Integer x;
        private Integer y;
        private boolean equality = true;
        private Color desiredColor;
    }
}
