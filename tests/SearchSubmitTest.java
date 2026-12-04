package za.co.edgeswitch.sidebar;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
public final class SearchSubmitTest {
    public static void main(String[] args){
        test(SearchSubmit.keyboard(EditorInfo.IME_ACTION_GO,false,0,0,false),SearchSubmit.SUBMIT);
        test(SearchSubmit.keyboard(EditorInfo.IME_ACTION_SEARCH,false,0,0,false),SearchSubmit.SUBMIT);
        test(SearchSubmit.keyboard(EditorInfo.IME_ACTION_NEXT,false,0,0,false),SearchSubmit.IGNORE);
        test(SearchSubmit.keyboard(0,true,KeyEvent.KEYCODE_ENTER,KeyEvent.ACTION_DOWN,false),SearchSubmit.CONSUME);
        test(SearchSubmit.keyboard(0,true,KeyEvent.KEYCODE_ENTER,KeyEvent.ACTION_UP,false),SearchSubmit.SUBMIT);
        test(SearchSubmit.keyboard(0,true,KeyEvent.KEYCODE_NUMPAD_ENTER,KeyEvent.ACTION_UP,false),SearchSubmit.SUBMIT);
        test(SearchSubmit.keyboard(0,true,KeyEvent.KEYCODE_ENTER,KeyEvent.ACTION_UP,true),SearchSubmit.CONSUME);
        test(SearchSubmit.keyboard(0,true,KeyEvent.KEYCODE_BACK,KeyEvent.ACTION_UP,false),SearchSubmit.IGNORE);
        test(SearchSubmit.resultIndex("",25),-1);
        test(SearchSubmit.resultIndex("wifi",0),-1);
        test(SearchSubmit.resultIndex("wifi",12),0);
        System.out.println("Search submission: IME and hardware Enter, exactly one event, blank and no-match cases passed.");
    }
    private static void test(int got,int expected){if(got!=expected)throw new AssertionError(got+" != "+expected);}
}
