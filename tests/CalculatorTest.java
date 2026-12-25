package za.co.edgeswitch.sidebar;

final class CalculatorTest {
    public static void main(String[] args) throws Exception {
        check("14",Calculator.evaluate("2+3×4"));
        check("20",Calculator.evaluate("(2+3)×4"));
        check("14",Calculator.evaluate("2(3+4)"));
        check("−6",Calculator.evaluate("2×−3"));
        check("2",Calculator.evaluate("−1−−3"));
        check("0.3",Calculator.evaluate("0.1+0.2"));
        check("0.01",Calculator.evaluate(".1×.1"));
        check("0.333333333333333333333333",Calculator.evaluate("1÷3"));
        check("0",Calculator.evaluate("−0"));
        check("220",Calculator.evaluate("200+10%"));
        check("180",Calculator.evaluate("200−10%"));
        check("20",Calculator.evaluate("200×10%"));
        check("20",Calculator.evaluate("2÷10%"));
        check("0.1",Calculator.evaluate("(5+5)%"));
        failure("1÷(3−3)","Cannot divide by zero");
        failure("3×","Check the expression");
        failure("(1+2","Check the expression");
        failure("2.3.4","Check the expression");
        failure("1e9","Check the expression");
        failure("import os","Check the expression");
        failure("9".repeat(257),"Check the expression");
        check("1÷2",Calculator.evaluate("1÷3+1÷6",true,false));
        check("7÷12",Calculator.evaluate("1÷3+1÷4",true,false));
        check("−1÷2",Calculator.evaluate("−2÷4",true,false));
        check("1÷4",Calculator.evaluate("2^−2",true,false));
        check("512",Calculator.evaluate("2^3^2",false,false));
        check("−4",Calculator.evaluate("−2^2",false,false));
        check("1",Calculator.evaluate("sin(90)",false,false));
        check("0",Calculator.evaluate("cos(0)−1",false,false));
        check("2",Calculator.evaluate("log(100)",false,false));
        check("1",Calculator.evaluate("ln(e)",false,false));
        check("2÷3",Calculator.evaluate("sqrt(4÷9)",true,false));
        check("120",Calculator.evaluate("5!",false,false));
        failure("sqrt(−1)","Undefined or out of range");
        failure("tan(90)","Undefined or out of range");
        Calculator c=new Calculator();
        keys(c,"1","÷","3","=");
        c.toggleFractions();
        check("1÷3",c.expression);
        keys(c,"^","2","=");
        check("1÷9",c.expression);
        c.toggleFractions();
        check("0.111111111111111111111111",c.expression);
        c.clear();
        keys(c,".","1",".","+","0",".","2","=");
        check("0.3",c.expression);
        check("0.1+0.2 =",c.lastExpression);
        keys(c,"×","1","0","=");
        check("3",c.expression);
        keys(c,"9","±");
        check("−9",c.expression);
        keys(c,"±","⌫","8","÷","0","=");
        check("Cannot divide by zero",c.error);
        keys(c,"⌫","2","=");
        check("4",c.expression);
        keys(c,"AC","3","−","2","±","=");
        check("5",c.expression);
        keys(c,"AC","2","×","−","3","=");
        check("−6",c.expression);
        keys(c,"AC","2","×","−","+","3","=");
        check("5",c.expression);
        keys(c,"AC","2","(","3",")","±","=");
        check("−6",c.expression);
        keys(c,"AC","(");
        for(int i=0;i<Calculator.LIMIT+2;i++)c.key("1");
        check(""+Calculator.LIMIT,""+c.expression.length());
        keys(c,"AC");
        check("",c.expression);
        check("",c.error);
        if(c.evaluated)throw new AssertionError("Clear did not reset result");
        long now=1_800_000_000_000L,cut=CalculatorHistoryPolicy.cutoff(now);
        if(!CalculatorHistoryPolicy.retained(cut,now)||CalculatorHistoryPolicy.retained(cut-1,now))throw new AssertionError("One-year retention boundary");
        check("12+3",CalculatorHistoryPolicy.editable("12+3 ="));
        check("1÷3",CalculatorHistoryPolicy.editable("1÷3"));
        CalculatorHistoryPolicy.Gesture g=CalculatorHistoryPolicy.gesture(0,100,38,true,false,false,0);
        if(g!=CalculatorHistoryPolicy.Gesture.HISTORY_OPEN)throw new AssertionError("History pull-down");
        if(CalculatorHistoryPolicy.gesture(0,-100,38,true,false,true,0)!=CalculatorHistoryPolicy.Gesture.HISTORY_CLOSE)throw new AssertionError("History close");
        if(CalculatorHistoryPolicy.gesture(0,100,38,false,true,true,0)!=CalculatorHistoryPolicy.Gesture.NONE)throw new AssertionError("History list scroll intercepted");
        if(CalculatorHistoryPolicy.gesture(100,0,38,false,false,false,0)!=CalculatorHistoryPolicy.Gesture.SECOND)throw new AssertionError("Right swipe");
        if(CalculatorHistoryPolicy.gesture(-100,0,38,false,false,false,1)!=CalculatorHistoryPolicy.Gesture.FIRST)throw new AssertionError("Left swipe");
        if(CalculatorHistoryPolicy.gesture(60,55,38,true,false,false,0)!=CalculatorHistoryPolicy.Gesture.NONE)throw new AssertionError("Diagonal gesture");
        if(CalculatorHistoryPolicy.gesture(5,2,38,true,false,false,0)!=CalculatorHistoryPolicy.Gesture.NONE)throw new AssertionError("Ordinary tap");
        System.out.println("PASS: one-year retention boundary, editable expression, directional history and workspace gesture policy.");
        System.out.println("PASS: offline calculator decimal precision, precedence, percentage, arithmetic errors and keypad editing.");
    }
    private static void keys(Calculator c,String...keys){for(String key:keys)c.key(key);}
    private static void check(String expected,String actual){
        if(!expected.equals(actual))throw new AssertionError("Expected "+expected+", got "+actual);
    }
    private static void failure(String input,String reason) throws Exception {
        try{Calculator.evaluate(input);}
        catch(Calculator.Problem e){check(reason,e.getMessage());return;}
        throw new AssertionError("Expected "+reason+" for "+input);
    }
}
