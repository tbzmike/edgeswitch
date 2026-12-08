package za.co.edgeswitch.sidebar;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class NotificationKeysTest {
    public static void main(String[] args) throws Exception {
        if(args.length==1){
            try(java.io.Reader input=Files.newBufferedReader(Paths.get(args[0]))){
                if(!FreezeNotificationKeys.packages(input,0).contains("za.co.edgeswitch.dragfixture"))
                    throw new AssertionError("Real Android notification key not found");
            }
            System.out.println("PASS: Android 16 active notification command and package-level parsing.");
            return;
        }
        Set<String> got=read("0|org.example.chat|2|test|10300\n0|org.example.chat|4|a|b|10300|g\r\n"
                +"10|org.work.chat|2|x|1010400\n-1|android|1|null|1000\n0|org.feed|6|null|10600");
        if(!got.equals(new HashSet<>(Arrays.asList("org.example.chat","android","org.feed"))))
            throw new AssertionError(got);
        if(!read("").isEmpty())throw new AssertionError();
        for(String bad:new String[]{"permission denied","0|org.feed","x|org.feed|2|test|10000",
            "0|org/feed|2|test|10000","0|org.feed|wrong|test|10000","0|org.feed|2|tag"}){
            try{read(bad);throw new AssertionError("Malformed snapshot accepted");}catch(IOException expected){}
        }
        System.out.println("PASS: notification keys are deduplicated, user scoped, and fail closed on malformed snapshots.");
    }
    static Set<String> read(String text)throws IOException{
        return FreezeNotificationKeys.packages(new StringReader(text),0);
    }
}
