package za.co.edgeswitch.sidebar;

import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;

/** Keyboard submission opens exactly the same first row the user sees. */
final class SearchSubmit {
    static final int IGNORE=0, CONSUME=1, SUBMIT=2;
    private SearchSubmit() {}
    static int keyboard(int imeId,boolean physical,int key,int action,boolean cancelled) {
        if (physical) {
            if(key!=KeyEvent.KEYCODE_ENTER && key!=KeyEvent.KEYCODE_NUMPAD_ENTER) return IGNORE;
            return action==KeyEvent.ACTION_UP && !cancelled ? SUBMIT : CONSUME;
        }
        return imeId==EditorInfo.IME_ACTION_GO || imeId==EditorInfo.IME_ACTION_SEARCH
                || imeId==EditorInfo.IME_NULL ? SUBMIT : IGNORE;
    }
    static int resultIndex(String normalized,int count) {
        return normalized.isEmpty() || count<=0 ? -1 : 0;
    }
}
