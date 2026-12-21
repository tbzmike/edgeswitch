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
        Calculator c=new Calculator();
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
