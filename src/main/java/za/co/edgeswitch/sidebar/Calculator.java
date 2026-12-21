package za.co.edgeswitch.sidebar;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** Bounded decimal arithmetic and keypad state; does not evaluate code. */
final class Calculator {
    static final int LIMIT=256;
    private static final MathContext PRECISION=new MathContext(24,RoundingMode.HALF_UP);
    private static final String DIVIDE_ZERO="Cannot divide by zero";
    private static final String INVALID="Check the expression";
    private static final String TOO_LARGE="Result is too large";

    String expression="";
    String lastExpression="";
    String error="";
    boolean evaluated;

    void clear(){expression="";lastExpression="";error="";evaluated=false;}

    void key(String key){
        if("AC".equals(key)){clear();return;}
        if("=".equals(key)){equalsKey();return;}
        if("⌫".equals(key)){
            error="";lastExpression="";evaluated=false;
            if(!expression.isEmpty())expression=expression.substring(0,expression.length()-1);
            return;
        }
        if("±".equals(key)){negateOperand();return;}
        if(key.length()!=1)return;
        char keyChar=key.charAt(0);
        if(!digit(keyChar)&&keyChar!='.'&&keyChar!='('&&keyChar!=')'&&keyChar!='%'&&!operator(keyChar))return;
        error="";
        if(evaluated&&(digit(keyChar)||keyChar=='.'||keyChar=='('))expression="";
        if(evaluated){lastExpression="";evaluated=false;}
        if(keyChar=='.'){
            int i=expression.length()-1;
            while(i>=0&&(digit(expression.charAt(i))||expression.charAt(i)=='.')){
                if(expression.charAt(i--)=='.')return;
            }
            if(expression.isEmpty()||operator(last())||last()=='('){append("0.");return;}
        }
        if(expression.isEmpty()&&operator(keyChar)&&keyChar!='−')expression="0";
        if(!expression.isEmpty()&&operator(keyChar)&&operator(last())){
            // A minus immediately after × or ÷ starts a negative operand.
            if(keyChar!='−'||(last()!='×'&&last()!='÷')){
                int end=expression.length()-1;
                if(last()=='−'&&end>0&&operator(expression.charAt(end-1)))end--;
                expression=expression.substring(0,end);
            }
        }
        append(key);
    }

    private void append(String value){
        if(expression.length()+value.length()<=LIMIT)expression+=value;
    }

    private char last(){return expression.charAt(expression.length()-1);}

    private void negateOperand(){
        error="";lastExpression="";evaluated=false;
        int start=expression.length();
        boolean percent=start>0&&expression.charAt(start-1)=='%';
        if(percent)start--;
        if(start>0&&expression.charAt(start-1)==')'){
            int depth=1;
            start--;
            while(start>0&&depth>0){
                char ch=expression.charAt(--start);
                if(ch==')')depth++;
                if(ch=='(')depth--;
            }
            if(depth!=0)return;
        }else while(start>0&&(digit(expression.charAt(start-1))||expression.charAt(start-1)=='.'))start--;
        if(start>0&&expression.charAt(start-1)=='−'&&(start==1||operator(expression.charAt(start-2))
                ||expression.charAt(start-2)=='(')){
            expression=expression.substring(0,start-1)+expression.substring(start);
        }else{
            String prefix="−";
            if(start>0&&(digit(expression.charAt(start-1))||expression.charAt(start-1)==')'
                    ||expression.charAt(start-1)=='%'))prefix="×−";
            if(expression.length()+prefix.length()<=LIMIT)
                expression=expression.substring(0,start)+prefix+expression.substring(start);
        }
    }

    private void equalsKey(){
        if(expression.isEmpty()||evaluated)return;
        try{
            String result=evaluate(expression);
            lastExpression=expression+" =";
            expression=result;
            evaluated=true;
            error="";
        }catch(Problem bad){error=bad.getMessage();}
    }

    static String evaluate(String expression) throws Problem {
        if(expression==null||expression.isEmpty()||expression.length()>LIMIT)throw new Problem(INVALID);
        Parser parser=new Parser(expression);
        BigDecimal value=parser.sum().value;
        if(parser.index!=expression.length())throw new Problem(INVALID);
        if(value.signum()==0)return "0";
        value=value.stripTrailingZeros();
        long width=Math.max((long)value.precision()-value.scale(),(long)value.scale());
        if(width>LIMIT-4)throw new Problem(TOO_LARGE);
        return value.toPlainString().replace('-','−');
    }

    private static boolean digit(char ch){return ch>='0'&&ch<='9';}
    private static boolean operator(char ch){return ch=='+'||ch=='−'||ch=='×'||ch=='÷';}
    private static final class Term {
        final BigDecimal value;
        final boolean percent;
        Term(BigDecimal value,boolean percent){this.value=value;this.percent=percent;}
    }
    private static final class Parser {
        final String source;
        int index;
        Parser(String source){this.source=source;}
        char peek(){return index<source.length()?source.charAt(index):'\0';}
        boolean eat(char ch){
            if(peek()!=ch)return false;
            index++;return true;
        }
        Term sum() throws Problem {
            Term left=product();
            while(peek()=='+'||peek()=='−'){
                char op=source.charAt(index++);
                Term right=product();
                BigDecimal delta=right.percent?left.value.multiply(right.value,PRECISION):right.value;
                left=new Term(op=='+'?left.value.add(delta,PRECISION):left.value.subtract(delta,PRECISION),false);
            }
            return left;
        }
        Term product() throws Problem {
            Term left=unary();
            while(peek()=='×'||peek()=='÷'||peek()=='('||(index>0
                    && (source.charAt(index-1)==')'||source.charAt(index-1)=='%')
                    && (digit(peek())||peek()=='.'))){
                char op=peek();
                if(op=='×'||op=='÷')index++;
                Term right=unary();
                if(op=='÷'&&right.value.signum()==0)throw new Problem(DIVIDE_ZERO);
                left=new Term(op=='÷'?left.value.divide(right.value,PRECISION)
                        :left.value.multiply(right.value,PRECISION),false);
            }
            return left;
        }
        Term unary() throws Problem {
            if(eat('+'))return unary();
            if(eat('−')){
                Term inner=unary();
                return new Term(inner.value.negate(),inner.percent);
            }
            Term term;
            if(eat('(')){
                term=sum();
                if(!eat(')'))throw new Problem(INVALID);
            }else{
                int start=index;
                while(digit(peek()))index++;
                if(eat('.'))while(digit(peek()))index++;
                if(start==index)throw new Problem(INVALID);
                try{term=new Term(new BigDecimal(source.substring(start,index),PRECISION),false);}
                catch(NumberFormatException bad){throw new Problem(INVALID);}
            }
            if(eat('%'))return new Term(term.value.movePointLeft(2),true);
            return term;
        }
    }
    static final class Problem extends Exception {
        private static final long serialVersionUID=1L;
        Problem(String msg){super(msg);}
    }
}
