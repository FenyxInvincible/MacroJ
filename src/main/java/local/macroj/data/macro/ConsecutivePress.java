package local.macroj.data.macro;

import com.google.gson.reflect.TypeToken;
import local.macroj.data.MacroBaseActionData;
import local.macroj.data.MacroKey;
import local.macroj.sender.Sender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.lang.reflect.Type;
import java.util.List;

@Component
@RequiredArgsConstructor
@Scope("prototype")
@Slf4j
public class ConsecutivePress implements Macro {
    private final Sender sender;
    private List<MacroBaseActionData> sendKeys;
    private MacroKey self;
    private int nextIndex;

    @Override
    public synchronized void run() {
        try {
            sender.handleMacroBaseAction(sendKeys.get(nextIndex), self);
            nextIndex = (nextIndex + 1) % sendKeys.size();
        } catch (Exception e) {
            log.error("Unhandled exception while sending consecutive action: params {}", sendKeys, e);
        }
    }

    @Override
    public synchronized void setParams(Object param, MacroKey self) {
        List<MacroBaseActionData> keys = (List<MacroBaseActionData>) param;
        if (keys == null || keys.isEmpty()) {
            throw new IllegalArgumentException("ConsecutivePress requires at least one action");
        }
        this.sendKeys = List.copyOf(keys);
        this.self = self;
        this.nextIndex = 0;
    }

    @Override
    public Type getParamsType() {
        return TypeToken.getParameterized(List.class, MacroBaseActionData.class).getType();
    }
}
