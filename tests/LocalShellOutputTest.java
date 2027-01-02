package za.co.edgeswitch.sidebar;
public final class LocalShellOutputTest{
 public static void main(String[] args){
  check(LocalShellOutput.command("adb shell id").equals("id"));
  check(!LocalShellOutput.valid("adb shell"));
  check(!LocalShellOutput.valid("  "));
  check(!LocalShellOutput.valid("a\0b"));
  check(LocalShellOutput.argv("echo a; echo b")[2].equals("exec 2>&1\necho a; echo b"));
  LocalShellOutput o=new LocalShellOutput();o.append("alpha\nWARN: sample\nBeta\n");
  check(LocalShellOutput.filter(o.snapshot(),"warn").equals("WARN: sample\n"));
  char[] fill=new char[LocalShellOutput.LIMIT+12];java.util.Arrays.fill(fill,'x');o.append(new String(fill));check(o.snapshot().startsWith("[Earlier output discarded:"));
  check(o.snapshot().length()<LocalShellOutput.LIMIT+100);o.clear();check(o.snapshot().isEmpty());
  System.out.println("LocalShellOutput: 9 checks passed");
 }
 private static void check(boolean value){if(!value)throw new AssertionError();}
}
