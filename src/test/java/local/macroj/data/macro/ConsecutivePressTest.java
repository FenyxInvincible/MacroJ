package local.macroj.data.macro;

import local.macroj.data.MacroBaseActionData;
import local.macroj.data.MacroKey;
import local.macroj.sender.Sender;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class ConsecutivePressTest {
    @Test
    void sendsOneActionPerRunAndWrapsAround() {
        Sender sender = mock(Sender.class);
        MacroKey self = mock(MacroKey.class);
        MacroBaseActionData first = mock(MacroBaseActionData.class);
        MacroBaseActionData second = mock(MacroBaseActionData.class);
        ConsecutivePress macro = new ConsecutivePress(sender);
        macro.setParams(List.of(first, second), self);

        macro.run();
        macro.run();
        macro.run();

        InOrder order = inOrder(sender);
        order.verify(sender).handleMacroBaseAction(first, self);
        order.verify(sender).handleMacroBaseAction(second, self);
        order.verify(sender).handleMacroBaseAction(first, self);
        verifyNoMoreInteractions(sender);
        assertEquals(new SendSequence(sender).getParamsType(), macro.getParamsType());
    }

    @Test
    void instancesAreIndependentAndSettingParamsRestartsTheCycle() {
        Sender sender = mock(Sender.class);
        MacroKey self = mock(MacroKey.class);
        MacroBaseActionData first = mock(MacroBaseActionData.class);
        MacroBaseActionData second = mock(MacroBaseActionData.class);
        ConsecutivePress macro = new ConsecutivePress(sender);
        ConsecutivePress other = new ConsecutivePress(sender);
        macro.setParams(List.of(first, second), self);
        other.setParams(List.of(first, second), self);

        macro.run();
        other.run();
        macro.setParams(List.of(first), self);
        macro.run();
        macro.run();

        verify(sender, times(4)).handleMacroBaseAction(first, self);
        verifyNoMoreInteractions(sender);
    }

    @Test
    void rejectsMissingOrEmptyActions() {
        ConsecutivePress macro = new ConsecutivePress(mock(Sender.class));
        assertThrows(IllegalArgumentException.class, () -> macro.setParams(null, null));
        assertThrows(IllegalArgumentException.class, () -> macro.setParams(Collections.emptyList(), null));
    }
}
