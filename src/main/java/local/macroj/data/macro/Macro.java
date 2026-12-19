package local.macroj.data.macro;


import local.macroj.data.MacroKey;
import local.macroj.service.MacroListener;

import java.lang.reflect.Type;

public interface Macro extends Runnable {
    default void setEventType(MacroListener.EventState eventType) {

    }

    void setParams(Object param, MacroKey self);

    default Type getParamsType(){
        return null;
    };

    default void shutdown() {

    };
}
