package za.co.edgeswitch.sidebar;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Local App Lock password only. Never a phone credential or Android administrator policy. */
final class AppLockPasswordPolicy {
    static final int MIN=6, MAX=128, ITERATIONS=310_000, SALT_BYTES=16, HASH_BYTES=32;
    private AppLockPasswordPolicy(){}
    static boolean valid(char[] password){
        return password!=null&&password.length>=MIN&&password.length<=MAX;
    }
    static byte[] salt(){byte[] bytes=new byte[SALT_BYTES];new SecureRandom().nextBytes(bytes);return bytes;}
    static byte[] derive(char[] password,byte[] salt) throws Exception {
        if(!valid(password)||salt==null||salt.length!=SALT_BYTES)throw new IllegalArgumentException("Invalid password record");
        PBEKeySpec spec=new PBEKeySpec(password,salt,ITERATIONS,HASH_BYTES*8);
        try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
        finally{spec.clearPassword();}
    }
    static boolean verify(char[] password,byte[] salt,byte[] expected) throws Exception {
        if(!valid(password)||expected==null||expected.length!=HASH_BYTES)return false;
        byte[] actual=derive(password,salt);
        try{return MessageDigest.isEqual(expected,actual);}finally{Arrays.fill(actual,(byte)0);}
    }
    static long delayMillis(int failures){
        if(failures<1)return 0;
        if(failures>=5)return 60_000;
        return 2_000L<< (failures-1);
    }
}
