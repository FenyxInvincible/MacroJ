package local.macroj.data;

import local.macroj.data.macro.eldenring.data.KeyActions;

public interface KeyObservable {
    void keyActionNotification(Key key, KeyActions actions);
}
