package local.macroj.data.macro;

import com.google.gson.reflect.TypeToken;
import local.macroj.data.Key;
import local.macroj.data.MacroKey;
import local.macroj.sender.Sender;
import local.macroj.service.MacroListener;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.lang.reflect.Type;

@Component
@Slf4j
@RequiredArgsConstructor
@Scope("prototype")
public class DoubleAction implements Macro {

    private final Sender sender;
    private final DoubleActionMemory memory;

    private DoubleActionData data;
    private MacroKey initiator;

    private MacroListener.EventState eventType = MacroListener.EventState.UNKNOWN;

    @Override
    public Type getParamsType() {
        return TypeToken.get(DoubleActionData.class).getType();
    }

    @Override
    public void setParams(Object param, MacroKey self) {
        data = (DoubleActionData) param;
        initiator = self;
    }

    @Override
    public void setEventType(MacroListener.EventState eventType) {
        this.eventType = eventType;
    }

    @Override
    public void run() {

        boolean initialState = initiator.getKey().isPressed();

        if(eventType == MacroListener.EventState.DOWN) {
            if(initiator.getKey().isPressed()){
                long start = System.currentTimeMillis();
                memory.pressed.put(initiator.getKey().getKeyCode(), start);
                log.info("start set: " + start);
            }
        }
        if(eventType == MacroListener.EventState.UP) {
            long start = memory.pressed.getOrDefault(initiator.getKey().getKeyCode(), 0L);
            log.info("start obtained: " + start);
            if(System.currentTimeMillis() - start < data.longPressMs) {
                sender.sendKey(data.shortKey,data.pressReleaseDelayMs, !data.shortKey.equals(initiator.getKey()) && data.propagateCall);
            } else {
                sender.sendKey(data.longKey,data.pressReleaseDelayMs, !data.longKey.equals(initiator.getKey()) && data.propagateCall);
            }
        }
    }

    @Data
    public static class DoubleActionData {
        Key shortKey;
        Key longKey;
        int pressReleaseDelayMs = 16;
        int longPressMs = 500;
        /**
         * By default all sends from sender are not propagated, so this sending will not trigger next macro
         * When true, if there is macro that is bound to sent key, it will be executed
         */
        boolean propagateCall = false;
    }
}
