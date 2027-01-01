package za.co.edgeswitch.sidebar;

import java.util.Locale;

/** Explicit, local phone-search filters. Package names and unscoped text are not reinterpreted. */
final class SmartSearchScope {
    enum Mode { NONE, FROZEN, RUNNING, SETTINGS }
    final Mode mode;
    final String term;

    private SmartSearchScope(Mode mode,String term){
        this.mode=mode;
        this.term=term;
    }

    static SmartSearchScope parse(String raw,String normalized){
        String text=raw.trim();
        int end=0;
        while(end<text.length()&&Character.isLetter(text.charAt(end)))end++;
        if(end>0&&end<text.length()&&(Character.isWhitespace(text.charAt(end))||text.charAt(end)==':')){
            String prefix=text.substring(0,end).toLowerCase(Locale.ROOT);
            Mode mode="frozen".equals(prefix)?Mode.FROZEN:"running".equals(prefix)?Mode.RUNNING
                    :"settings".equals(prefix)?Mode.SETTINGS:Mode.NONE;
            if(mode!=Mode.NONE){
                String rest=text.substring(end).trim();
                boolean colon=rest.startsWith(":");
                String term=SearchRank.key(colon?rest.substring(1):rest);
                if(colon||!term.isEmpty())return new SmartSearchScope(mode,term);
            }
        }
        return new SmartSearchScope(Mode.NONE,normalized);
    }

    boolean scoped(){return mode!=Mode.NONE;}
    boolean running(){return mode==Mode.RUNNING;}
    boolean accepts(boolean app,boolean frozen,boolean running,boolean settings){
        switch(mode){
            case FROZEN: return app&&frozen;
            case RUNNING: return app&&!frozen&&running;
            case SETTINGS: return settings;
            default: return true;
        }
    }
    @Override public boolean equals(Object value){
        if(!(value instanceof SmartSearchScope))return false;
        SmartSearchScope other=(SmartSearchScope)value;
        return mode==other.mode&&term.equals(other.term);
    }
    @Override public int hashCode(){return 31*mode.hashCode()+term.hashCode();}
}
