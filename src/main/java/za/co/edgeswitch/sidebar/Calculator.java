package za.co.edgeswitch.sidebar;

import java.math.BigDecimal;
import java.math.BigInteger;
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
    boolean fractions, radians, lastRadians;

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
        if(key.equals("sin")||key.equals("cos")||key.equals("tan")||key.equals("ln")||key.equals("log")||key.equals("sqrt")||key.equals("abs")){
            if(evaluated){String old=expression;clear();append(key+"("+old+")");}
            else append(key+"(");
            error="";return;
        }
        if(key.length()!=1)return;
        char keyChar=key.charAt(0);
        if(!digit(keyChar)&&keyChar!='.'&&keyChar!='('&&keyChar!=')'&&keyChar!='%'&&keyChar!='!'&&keyChar!='π'&&keyChar!='e'&&!operator(keyChar))return;
        error="";
        if(evaluated&&(digit(keyChar)||keyChar=='.'||keyChar=='('||keyChar=='π'||keyChar=='e'))expression="";
        if(evaluated){if((operator(keyChar)||keyChar=='!'||keyChar=='%')&&(expression.indexOf('÷')>=0||(keyChar=='^'&&expression.startsWith("−"))))expression="("+expression+")";lastExpression="";evaluated=false;}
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
            String result=evaluate(expression,fractions,radians);
            lastExpression=expression+" =";
            lastRadians=radians;
            expression=result;
            evaluated=true;
            error="";
        }catch(Problem bad){error=bad.getMessage();}
    }

    static String evaluate(String expression) throws Problem {
        return evaluate(expression,false,false);
    }
    static String evaluate(String expression,boolean fractions,boolean radians) throws Problem {
        if(expression==null||expression.isEmpty()||expression.length()>LIMIT)throw new Problem(INVALID);
        Parser parser=new Parser(expression,radians);
        Rational value=parser.sum().value;
        if(parser.index!=expression.length())throw new Problem(INVALID);
        if(value.n.signum()==0)return "0";
        if(fractions&&!value.approx&& !value.d.equals(BigInteger.ONE)){
            String fraction=value.n+"÷"+value.d;
            if(fraction.length()<=LIMIT)return fraction.replace('-','−');
        }
        BigDecimal decimal=value.decimal().stripTrailingZeros();
        long width=Math.max((long)decimal.precision()-decimal.scale(),(long)decimal.scale());
        if(width>LIMIT-4)throw new Problem(TOO_LARGE);
        return decimal.toPlainString().replace('-','−');
    }
    void toggleFractions(){
        fractions=!fractions;
        if(evaluated&&!lastExpression.isEmpty()){
            try{expression=evaluate(lastExpression.substring(0,lastExpression.length()-2),fractions,lastRadians);}
            catch(Problem ignored){}
        }
    }
    private static boolean digit(char ch){return ch>='0'&&ch<='9';}
    private static boolean operator(char ch){return "+−×÷^".indexOf(ch)>=0;}
    private static final class Rational {
        final BigInteger n,d;
        final boolean approx;
        Rational(BigInteger n,BigInteger d,boolean approx) throws Problem {
            if(d.signum()==0)throw new Problem(DIVIDE_ZERO);
            if(n.bitLength()>8192||d.bitLength()>8192)throw new Problem(TOO_LARGE);
            BigInteger gcd=n.gcd(d);
            if(d.signum()<0)gcd=gcd.negate();
            this.n=n.divide(gcd);this.d=d.divide(gcd);this.approx=approx;
        }
        static Rational exact(BigDecimal v,boolean approx) throws Problem {
            int scale=v.scale();if(Math.abs(scale)>1000)throw new Problem(TOO_LARGE);
            return new Rational(scale<0?v.unscaledValue().multiply(BigInteger.TEN.pow(-scale)):v.unscaledValue(),
                    BigInteger.TEN.pow(Math.max(0,scale)),approx);
        }
        static Rational of(double v) throws Problem {
            if(!Double.isFinite(v))throw new Problem("Undefined or out of range");
            return exact(BigDecimal.valueOf(v).round(new MathContext(15,RoundingMode.HALF_UP)),true);
        }
        BigDecimal decimal(){return new BigDecimal(n).divide(new BigDecimal(d),PRECISION);}
        Rational neg() throws Problem{return new Rational(n.negate(),d,approx);}
        Rational add(Rational b) throws Problem{return new Rational(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d),approx||b.approx);}
        Rational mul(Rational b) throws Problem{return new Rational(n.multiply(b.n),d.multiply(b.d),approx||b.approx);}
        Rational div(Rational b) throws Problem{return new Rational(n.multiply(b.d),d.multiply(b.n),approx||b.approx);}
        boolean integer(){return d.equals(BigInteger.ONE);}
        Rational pow(Rational b) throws Problem{
            if(b.integer()&&b.n.abs().compareTo(BigInteger.valueOf(500))<=0){
                int i=b.n.intValue();
                if((long)n.bitLength()*Math.abs(i)>8192||(long)d.bitLength()*Math.abs(i)>8192)throw new Problem(TOO_LARGE);
                if(n.signum()==0&&i<=0)throw new Problem("Undefined or out of range");
                return i>=0?new Rational(n.pow(i),d.pow(i),approx||b.approx):new Rational(d.pow(-i),n.pow(-i),approx||b.approx);
            }
            return of(Math.pow(decimal().doubleValue(),b.decimal().doubleValue()));
        }
    }
    private static BigInteger isqrt(BigInteger n){
        if(n.signum()==0)return n;
        BigInteger x=BigInteger.ONE.shiftLeft((n.bitLength()+1)/2);
        while(true){BigInteger y=x.add(n.divide(x)).shiftRight(1);if(y.compareTo(x)>=0)return x;x=y;}
    }
    private static final class Term {
        final Rational value;final boolean percent;
        Term(Rational value,boolean percent){this.value=value;this.percent=percent;}
    }
    private static final class Parser {
        final String source;final boolean radians;int index;
        Parser(String source,boolean radians){this.source=source;this.radians=radians;}
        char peek(){return index<source.length()?source.charAt(index):'\0';}
        boolean eat(char ch){if(peek()!=ch)return false;index++;return true;}
        Term sum() throws Problem {
            Term left=product();
            while(peek()=='+'||peek()=='−'){
                char op=source.charAt(index++);Term right=product();
                Rational delta=right.percent?left.value.mul(right.value):right.value;
                left=new Term(left.value.add(op=='+'?delta:delta.neg()),false);
            }
            return left;
        }
        Term product() throws Problem {
            Term left=unary();
            while(peek()=='×'||peek()=='÷'||peek()=='('||peek()=='π'
                    || (Character.isLetter(peek())&&peek()!='e')||(index>0&&(source.charAt(index-1)==')'||source.charAt(index-1)=='%'||source.charAt(index-1)=='!')&&(digit(peek())||peek()=='.'))){
                char op=peek();if(op=='×'||op=='÷')index++;
                Term right=unary();
                left=new Term(op=='÷'?left.value.div(right.value):left.value.mul(right.value),false);
            }
            return left;
        }
        Term unary() throws Problem{
            if(eat('+'))return unary();
            if(eat('−')){Term t=unary();return new Term(t.value.neg(),t.percent);}
            Term t=atom();
            if(eat('^'))t=new Term(t.value.pow(unary().value),false);
            return t;
        }
        Term atom() throws Problem{
            Rational value;
            if(eat('(')){
                value=sum().value;if(!eat(')'))throw new Problem(INVALID);
            }else if(eat('π'))value=Rational.of(Math.PI);
            else if(eat('e'))value=Rational.of(Math.E);
            else if(Character.isLetter(peek())){
                int start=index;while(Character.isLetter(peek()))index++;
                String name=source.substring(start,index);
                if(!eat('('))throw new Problem(INVALID);
                Rational arg=sum().value;if(!eat(')'))throw new Problem(INVALID);
                double x=arg.decimal().doubleValue(),angle=radians?x:Math.toRadians(x);
                switch(name){
                    case "sin":value=Rational.of(Math.sin(angle));break;
                    case "cos":value=Rational.of(Math.cos(angle));break;
                    case "tan":if(Math.abs(Math.cos(angle))<1e-14)throw new Problem("Undefined or out of range");value=Rational.of(Math.tan(angle));break;
                    case "ln":value=Rational.of(Math.log(x));break;
                    case "log":value=Rational.of(Math.log10(x));break;
                    case "sqrt":
                        if(arg.n.signum()<0)throw new Problem("Undefined or out of range");
                        BigInteger a=isqrt(arg.n),b=isqrt(arg.d);
                        value=a.multiply(a).equals(arg.n)&&b.multiply(b).equals(arg.d)?new Rational(a,b,arg.approx):Rational.of(Math.sqrt(x));break;
                    case "abs":value=arg.n.signum()<0?arg.neg():arg;break;
                    default:throw new Problem(INVALID);
                }
            }else{
                int start=index;while(digit(peek()))index++;
                if(eat('.'))while(digit(peek()))index++;
                if(start==index)throw new Problem(INVALID);
                try{value=Rational.exact(new BigDecimal(source.substring(start,index)),false);}
                catch(NumberFormatException bad){throw new Problem(INVALID);}
            }
            if(eat('!')){
                if(!value.integer()||value.n.signum()<0||value.n.compareTo(BigInteger.valueOf(170))>0)throw new Problem("Factorial requires 0–170");
                BigInteger f=BigInteger.ONE;for(int i=2;i<=value.n.intValue();i++)f=f.multiply(BigInteger.valueOf(i));
                value=new Rational(f,BigInteger.ONE,value.approx);
            }
            if(eat('%'))return new Term(value.div(Rational.exact(BigDecimal.valueOf(100),false)),true);
            return new Term(value,false);
        }
    }
    static final class Problem extends Exception {
        private static final long serialVersionUID=1L;
        Problem(String msg){super(msg);}
    }
}
