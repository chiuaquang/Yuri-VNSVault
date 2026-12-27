package yuri.vnsvault.shared;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Bounded SFNT inspector used before loading untrusted local TTF/OTF files. */
public final class FontFile {
 public static final int MAX_BYTES=12*1024*1024;
 public static final String VIETNAMESE="AĂÂEÊIOÔƠUƯYĐaăâeêioôơuưyđÀÁẢÃẠẰẮẲẴẶẦẤẨẪẬÈÉẺẼẸỀẾỂỄỆÌÍỈĨỊÒÓỎÕỌỒỐỔỖỘỜỚỞỠỢÙÚỦŨỤỪỨỬỮỰỲÝỶỸỴàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ";
 public final String family,extension;public final boolean vietnamese;
 private FontFile(String family,String extension,boolean vietnamese){this.family=family;this.extension=extension;this.vietnamese=vietnamese;}
 private static long u32(RandomAccessFile f)throws IOException{return Integer.toUnsignedLong(f.readInt());}
 private static void bounds(long start,long len,long end)throws IOException{if(start<0||len<0||start>end||len>end-start)throw new IOException("Bảng font không hợp lệ");}
 public static FontFile inspect(File file)throws IOException{
  try(RandomAccessFile f=new RandomAccessFile(file,"r")){
   long size=f.length();if(size<64||size>MAX_BYTES)throw new IOException("Font phải nhỏ hơn 12 MB");
   int signature=f.readInt();String ext=signature==0x00010000||signature==0x74727565?"ttf":signature==0x4f54544f?"otf":null;
   if(ext==null)throw new IOException("Chỉ hỗ trợ tệp TTF hoặc OTF đơn (không TTC/WOFF)");
   int count=f.readUnsignedShort();if(count<1||count>256)throw new IOException("Bảng font không hợp lệ");bounds(12,count*16L,size);
   Map<Integer,long[]> tables=new HashMap<>();f.seek(12);
   for(int i=0;i<count;i++){int tag=f.readInt();f.readInt();long off=u32(f),len=u32(f);bounds(off,len,size);if(tables.put(tag,new long[]{off,len})!=null)throw new IOException("Bảng font bị trùng");}
   long[] name=tables.get(0x6e616d65),cmap=tables.get(0x636d6170);
   if(name==null||cmap==null||!tables.containsKey(0x68656164)||!tables.containsKey(0x6d617870)||(!tables.containsKey(0x676c7966)&&!tables.containsKey(0x43464620)&&!tables.containsKey(0x43464632)))throw new IOException("Thiếu bảng font bắt buộc");
   String family=family(f,name);boolean vi=true;for(int i=0;i<VIETNAMESE.length();i++)if(!glyph(f,cmap,VIETNAMESE.charAt(i))){vi=false;break;}
   return new FontFile(family,ext,vi);
  }
 }
 private static String family(RandomAccessFile f,long[] t)throws IOException{
  long end=t[0]+t[1];bounds(t[0],6,end);f.seek(t[0]);f.readUnsignedShort();int n=f.readUnsignedShort(),storage=f.readUnsignedShort();bounds(t[0]+6,n*12L,end);if(n>4096)throw new IOException("Quá nhiều tên font");
  String best=null;int priority=-1;
  for(int i=0;i<n;i++){
   f.seek(t[0]+6+i*12L);int platform=f.readUnsignedShort(),encoding=f.readUnsignedShort(),lang=f.readUnsignedShort(),id=f.readUnsignedShort(),len=f.readUnsignedShort(),off=f.readUnsignedShort();
   if(id!=1||len<1||len>512)continue;long pos=t[0]+storage+off;bounds(pos,len,end);
   int rank=platform==3?(lang==0x409?4:3):platform==0?2:platform==1?1:0;if(rank<=priority||rank==0)continue;
   byte[] data=new byte[len];f.seek(pos);f.readFully(data);String value=new String(data,(platform==0||platform==3)?StandardCharsets.UTF_16BE:StandardCharsets.ISO_8859_1).trim();
   if(value.isEmpty()||value.length()>100||value.matches("(?s).*[\\p{Cntrl}].*"))continue;best=value;priority=rank;
  }
  if(best==null)throw new IOException("Không tìm thấy tên font");return best;
 }
 private static boolean glyph(RandomAccessFile f,long[] t,int cp)throws IOException{
  long end=t[0]+t[1];bounds(t[0],4,end);f.seek(t[0]);f.readUnsignedShort();int n=f.readUnsignedShort();bounds(t[0]+4,n*8L,end);if(n>128)throw new IOException("Bảng ký tự quá lớn");
  for(int i=0;i<n;i++){f.seek(t[0]+4+i*8L);int platform=f.readUnsignedShort(),encoding=f.readUnsignedShort();long p=t[0]+u32(f);if(platform!=0&&!(platform==3&&(encoding==1||encoding==10)))continue;bounds(p,2,end);f.seek(p);int kind=f.readUnsignedShort();
   if(kind==4){bounds(p,16,end);int len=f.readUnsignedShort();bounds(p,len,end);f.readUnsignedShort();int seg=f.readUnsignedShort()/2;if(seg<1||seg>8192||16L+seg*8L>len)throw new IOException("Bảng ký tự sai");long ends=p+14,starts=ends+seg*2L+2,deltas=starts+seg*2L,ranges=deltas+seg*2L;
    int lo=0,hi=seg-1;while(lo<hi){int mid=(lo+hi)/2;f.seek(ends+2L*mid);if(cp<=f.readUnsignedShort())hi=mid;else lo=mid+1;}int j=lo;
    f.seek(ends+2L*j);int e=f.readUnsignedShort();f.seek(starts+2L*j);int start=f.readUnsignedShort();if(cp>=start&&cp<=e){f.seek(deltas+2L*j);int delta=f.readShort();f.seek(ranges+2L*j);int range=f.readUnsignedShort();int g;if(range==0)g=(cp+delta)&65535;else {long at=ranges+2L*j+range+2L*(cp-start);bounds(at,2,p+len);f.seek(at);g=f.readUnsignedShort();if(g!=0)g=(g+delta)&65535;}if(g!=0)return true;}

   }else if(kind==12){bounds(p,16,end);f.readUnsignedShort();long len=u32(f);bounds(p,len,end);f.readInt();long groups=u32(f);if(groups>100000||16L+12L*groups>len)throw new IOException("Bảng ký tự sai");long lo=0,hi=groups-1;while(lo<=hi){long m=(lo+hi)/2;f.seek(p+16+m*12);long a=u32(f),b=u32(f),g=u32(f);if(cp<a)hi=m-1;else if(cp>b)lo=m+1;else {if(g+cp-a!=0)return true;break;}}}
  }return false;
 }
 public static void copy(InputStream in,File dest)throws IOException{
  if(in==null)throw new IOException("Không mở được font");try(OutputStream out=new FileOutputStream(dest)){byte[] b=new byte[32768];int n,total=0;while((n=in.read(b))!=-1){if(n==0)continue;total+=n;if(total>MAX_BYTES)throw new IOException("Font vượt quá 12 MB");out.write(b,0,n);}}
 }
 public static String hash(File f)throws Exception{MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}StringBuilder out=new StringBuilder();for(byte v:d.digest())out.append(String.format(Locale.ROOT,"%02x",v&255));return out.toString();}
}
