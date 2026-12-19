package local.macroj.data.macro;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

@Component
public class DoubleActionMemory {
    public ConcurrentHashMap<Integer, Long> pressed = new ConcurrentHashMap<>();
}
