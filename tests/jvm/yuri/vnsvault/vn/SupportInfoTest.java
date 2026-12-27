package yuri.vnsvault.vn;
public class SupportInfoTest {
 static void check(boolean cond,String desc){if(!cond)throw new AssertionError(desc);System.out.println("PASS "+desc);}
 public static void main(String[] args)throws Exception{
  check(SupportInfo.GUIDE.length==12,"Twelve complete help chapters available offline");
  for(int i=0;i<SupportInfo.GUIDE.length;i++)check(SupportInfo.GUIDE[i].length==4&&SupportInfo.GUIDE[i][1].startsWith((i+1)+". ")&&!SupportInfo.GUIDE[i][3].isEmpty(),"Help chapter "+(i+1)+" has title, summary and instructions");
  check(SupportInfo.EMAIL.equals("chiuaquang@gmail.com"),"Developer contact email");
  check(SupportInfo.YOUTUBE.equals("https://youtube.com/@kiyu-uq8xt?si=4qZOlAoR0ToFHGeh"),"User supplied YouTube URL");
  check(SupportInfo.ISSUES.equals("https://github.com/chiuaquang/Yuri-VNSVault/issues"),"User supplied GitHub issues URL");
  try(java.io.Reader source=java.nio.file.Files.newBufferedReader(java.nio.file.Paths.get("Ver.md"))){
   java.util.List<yuri.vnsvault.shared.ReleaseHistory.Entry> entries=yuri.vnsvault.shared.ReleaseHistory.read(source);
   long headings=java.nio.file.Files.readAllLines(java.nio.file.Paths.get("Ver.md")).stream().filter(line->line.startsWith("## ")).count();
   check(entries.size()==headings&&entries.size()>=39&&entries.get(entries.size()-1).version.equals("0.2.0"),"All packaged changelog entries retained, including earliest version");
   check(entries.stream().allMatch(entry->!entry.title.isEmpty()&&!entry.details.isEmpty()),"Every version has its full release notes");
   check(entries.stream().allMatch(entry->!entry.subtitle.isEmpty()&&!entry.subtitle.startsWith("—")&&entry.title.contains(entry.subtitle)),"Compact history cards retain every release title without the heading delimiter");
   check(entries.stream().noneMatch(entry->entry.version.startsWith("v")),"Version labels do not duplicate the v prefix");
   check(entries.stream().anyMatch(entry->entry.version.equals("0.2.1")&&entry.details.contains("Khắc phục âm thanh")),"Nested headings preserved in their corresponding version");
  }
  String t=SupportInfo.issueTemplate("0.2.16","15");
  check(t.contains("0.2.16")&&t.contains("Android: 15")&&t.contains("Các bước tái hiện")&&t.contains("Kết quả thực tế"),"Issue template shows version and reproduction prompts");
 }
}
