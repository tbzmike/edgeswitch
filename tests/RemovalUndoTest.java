package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class RemovalUndoTest {
    private static List<String> list(String... values){return new ArrayList<>(Arrays.asList(values));}
    private static void check(boolean expected){if(!expected)throw new AssertionError();}
    public static void main(String[] args) {
        List<String> rows=list("first","middle","last");
        RemovalUndo<String> undo=RemovalUndo.remove(rows,"middle",String::equals);
        check(undo!=null && rows.equals(list("first","last")));
        rows.add(0,"new");
        check(undo.restore(rows,100,String::equals) && rows.equals(list("new","first","middle","last")));
        check(undo.restore(rows,100,String::equals) && rows.equals(list("new","first","middle","last")));
        check(RemovalUndo.remove(rows,"absent",String::equals)==null);

        rows=list("first","last");
        undo=RemovalUndo.remove(rows,"first",String::equals);
        check(!undo.restore(rows,1,String::equals) && rows.equals(list("last")));
        check(undo.restore(rows,2,String::equals) && rows.equals(list("first","last")));

        rows=list("first","middle","last");
        undo=RemovalUndo.remove(rows,"middle",String::equals);
        rows.remove("last");
        check(undo.restore(rows,100,String::equals) && rows.equals(list("first","middle")));
        rows=list("first","Actual name","last");
        undo=RemovalUndo.remove(rows,"actual name",String::equalsIgnoreCase);
        check(undo.restore(rows,100,String::equalsIgnoreCase) && rows.equals(list("first","Actual name","last")));
        System.out.println("PASS: Undo restores exact item and order, respects capacity, and preserves additions.");
    }
}
