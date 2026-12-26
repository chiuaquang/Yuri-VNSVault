package yuri.vnsvault.vn;
public class SupportInfoTest {
 static void check(boolean cond,String desc){if(!cond)throw new AssertionError(desc);System.out.println("PASS "+desc);}
 public static void main(String[] args){
  check(SupportInfo.GUIDE.length==12,"Twelve complete help chapters available offline");
  for(int i=0;i<SupportInfo.GUIDE.length;i++)check(SupportInfo.GUIDE[i].length==4&&SupportInfo.GUIDE[i][1].startsWith((i+1)+". ")&&!SupportInfo.GUIDE[i][3].isEmpty(),"Help chapter "+(i+1)+" has title, summary and instructions");
  check(SupportInfo.EMAIL.equals("chiuaquang@gmail.com"),"Developer contact email");
  check(SupportInfo.YOUTUBE.equals("https://youtube.com/@kiyu-uq8xt?si=4qZOlAoR0ToFHGeh"),"User supplied YouTube URL");
  check(SupportInfo.ISSUES.equals("https://github.com/chiuaquang/Yuri-VNSVault/issues"),"User supplied GitHub issues URL");
  String t=SupportInfo.issueTemplate("0.2.16","15");
  check(t.contains("0.2.16")&&t.contains("Android: 15")&&t.contains("Các bước tái hiện")&&t.contains("Kết quả thực tế"),"Issue template shows version and reproduction prompts");
 }
}
