package yuri.vnsvault.vn;
import java.util.*;
import java.io.*;
/** All fixtures are independently generated synthetic Ruby Marshal data, no game keys or content. */
final class TesEnglishTest {
 static byte[] fixture(String s){return Base64.getDecoder().decode(s);}
 static void check(boolean condition){if(!condition)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  byte[] scripts=fixture("BAhbBlsIaQYiDlN5bnRoZXRpYyIBm3icFc49C4IAEMbxvU/x4FRxSHf2OjSEVHtCCREiei5qSlbQt+9xuOX+P45ru/LTOG6nyzlJsrhr+yT/+jG9pofCJ0DpFQZvqrDNa89q/3EHDO8X9rgvBCowQSRYClaCtWAj2Ap2TGNmVwKlUBKlUSKlUjKlMzob79AZndEZndEZndEZXUQX6SPs86KeBvE8mPEXf5YTzh+wkC20");
  byte[] archive=fixture("BAhvOhJHYW1lX1NhdmVDb21wBzoOQGNoZWNrc3VtaQR3jQepOghAaXYiJQABAgMEBQYHCAkKCwwNDg8QERITFBUWFxgZGhscHR4fBAgiAeDBvQXkewDBOkJqf+apOSsyzKZI87WvsicbawcpPUYyGrxv+DH2oWhvkNwYZ/ttqPeXEm5LxF8CkBgzpHnyAscvfNzoXW87XxkGGDVl9J1ybHGU2zqAHjT+oAB/5l2r9DdIzeUfU9hMbXeoSVOsux0RqGxjC1W+M+9dJYhQDB6E6GmkHw3gT/oZTVd4RzQ3bJ8LOeQqQKy1FZDUZulBVVCJNR6NJw4yUuS3U2FCVtv5lKqZEnrVNZuGJ+nCKGZbyJR8OvgSIQ2bUhJ5OADNhHVsrVl3lwfaYwuNwvYQRw1YbQ==");
  byte[] expected=fixture("BAhbByIOc3ludGhldGljewciDWludHJvX2VuWwlvOhZSUEc6OkV2ZW50Q29tbWFuZAc6CkBjb2RlaQKRAToQQHBhcmFtZXRlcnNbBiIQSGVsbG8gd29ybGRvOhZSUEc6OkV2ZW50Q29tbWFuZAc6CkBjb2RlaQKRAToQQHBhcmFtZXRlcnNbBiIU44GT44KT44Gr44Gh44GvbzoWUlBHOjpFdmVudENvbW1hbmQHOgpAY29kZWkCYwE6EEBwYXJhbWV0ZXJzWwYiF2RvX25vdF90cmFuc2xhdGUoKW86FlJQRzo6RXZlbnRDb21tYW5kBzoKQGNvZGVpazoQQHBhcmFtZXRlcnNbBlsHIghZZXMiB05vIg1pbnRyb19zY1sGbzoWUlBHOjpFdmVudENvbW1hbmQHOgpAY29kZWkCkQE6EEBwYXJhbWV0ZXJzWwYiGERvIG5vdCBleHRyYWN0IHRoaXM=");
  byte[] key=TesEnglish.extractKey(scripts);
  for(int i=0;i<32;i++)check((key[i]&255)==(i^((2*i+1)&255)));
  byte[] decoded=TesEnglish.decode(archive,key);
  check(Arrays.equals(decoded,expected));
  Map<String,String> english=TesEnglish.english(decoded);
  check(english.keySet().equals(new LinkedHashSet<>(Arrays.asList("Hello world","Yes","No"))));
  File root=java.nio.file.Files.createTempDirectory("tes-fixture").toFile();
  File data=new File(root,"Data"),arc=new File(root,"Arc");check(data.mkdir()&&arc.mkdir());
  File main=new File(arc,"main.rvdata2");
  java.nio.file.Files.write(new File(data,"Scripts.rvdata2").toPath(),scripts);
  java.nio.file.Files.write(main.toPath(),archive);
  Game game=new Game("Synthetic","RPG Maker VX Ace",root,"Game.exe");
  check(TesEnglish.has(game));
  check(TranslationCore.extract(game).context.keySet().equals(english.keySet()));
  java.io.ByteArrayOutputStream share=new java.io.ByteArrayOutputStream();
  PortableTranslation.write(game,"en","vi",Collections.singletonMap("Hello world","Xin chào"),share);
  PortableTranslation.Bundle shared=PortableTranslation.read(new java.io.ByteArrayInputStream(share.toByteArray()));
  check(shared.engine.equals("RPG Maker VX Ace")&&PortableTranslation.preview(game,shared).accepted.size()==1);
  File patch=new File(root,"patch.zip");
  try{TranslationCore.exportPatch(game,Collections.emptyMap(),patch);throw new AssertionError("Unsafe TES export accepted");}catch(IOException correct){check(!patch.exists());}
  check(Arrays.equals(java.nio.file.Files.readAllBytes(main.toPath()),archive));
  java.nio.file.Files.delete(main.toPath());java.nio.file.Files.delete(arc.toPath());
  java.nio.file.Files.delete(new File(data,"Scripts.rvdata2").toPath());java.nio.file.Files.delete(data.toPath());java.nio.file.Files.delete(root.toPath());
  archive[archive.length-1]^=1;
  try{TesEnglish.decode(archive,key);throw new AssertionError("Bad CRC accepted");}catch(IOException correct){}
  Arrays.fill(key,(byte)0);System.out.println("TES English checks passed: CRC, Rijndael, source-language scope, event whitelist");
 }
}
