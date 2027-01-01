package za.co.edgeswitch.sidebar;
import java.util.Arrays;
public final class AppLockPasswordPolicyTest {
    public static void main(String[] args)throws Exception{
        char[] password="separate private passphrase".toCharArray();
        byte[] salt=AppLockPasswordPolicy.salt(),other=AppLockPasswordPolicy.salt();
        check(salt.length==16&&!Arrays.equals(salt,other),"random salt");
        byte[] hash=AppLockPasswordPolicy.derive(password,salt);
        check(hash.length==32,"hash length");
        check(AppLockPasswordPolicy.verify(password,salt,hash),"password accepted");
        check(!AppLockPasswordPolicy.verify("another password".toCharArray(),salt,hash),"wrong password rejected");
        check(!AppLockPasswordPolicy.verify(password,other,hash),"different salt rejected");
        check(!AppLockPasswordPolicy.verify("12345".toCharArray(),salt,hash),"short rejected");
        check(!AppLockPasswordPolicy.verify(password,salt,new byte[31]),"malformed rejected");
        check(AppLockPasswordPolicy.valid("123456".toCharArray()),"minimum");
        check(!AppLockPasswordPolicy.valid(new char[129]),"maximum");
        check(AppLockPasswordPolicy.delayMillis(1)==2000&&AppLockPasswordPolicy.delayMillis(4)==16000&&AppLockPasswordPolicy.delayMillis(5)==60000&&AppLockPasswordPolicy.delayMillis(999)==60000,"bounded retry delays");
        Arrays.fill(password,'\0');
        System.out.println("10 App Lock password policy checks passed.");
    }
    static void check(boolean result,String label){if(!result)throw new AssertionError(label);}
}
