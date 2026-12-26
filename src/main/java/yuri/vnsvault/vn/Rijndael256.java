package yuri.vnsvault.vn;
import java.util.Arrays;
/** Rijndael-256 CBC (32-byte block/key), internal compatibility reader. */
final class Rijndael256 {
 static final int[] S=new int[256],INV=new int[256],M9=new int[256],M11=new int[256],M13=new int[256],M14=new int[256];
 static int gf(int a,int b){int r=0;for(int i=0;i<8;i++){if((b&1)!=0)r^=a;a=((a<<1)^((a&128)!=0?0x1b:0))&255;b>>>=1;}return r;}
 static int rot(int v,int n){return ((v<<n)|(v>>>(8-n)))&255;}
 static {for(int x=0;x<256;x++){int a=x,r=1;for(int n=254;n>0;n>>>=1){if((n&1)!=0)r=gf(r,a);a=gf(a,a);}int v=r^rot(r,1)^rot(r,2)^rot(r,3)^rot(r,4)^0x63;S[x]=v;INV[v]=x;M9[x]=gf(x,9);M11[x]=gf(x,11);M13[x]=gf(x,13);M14[x]=gf(x,14);}}
 static int[] expand(byte[] key){int[] k=new int[480];for(int i=0;i<32;i++)k[i]=key[i]&255;int rc=1;int[] t=new int[4];for(int i=8;i<120;i++){System.arraycopy(k,(i-1)*4,t,0,4);if(i%8==0){int v=t[0];t[0]=S[t[1]]^rc;t[1]=S[t[2]];t[2]=S[t[3]];t[3]=S[v];rc=gf(rc,2);}else if(i%8==4)for(int j=0;j<4;j++)t[j]=S[t[j]];for(int j=0;j<4;j++)k[4*i+j]=k[4*(i-8)+j]^t[j];}Arrays.fill(t,0);return k;}
 static void add(int[] a,int[] k,int r){for(int i=0;i<32;i++)a[i]^=k[32*r+i];}
 static void shift(int[] a,int[] t){int[] off={0,1,3,4};for(int c=0;c<8;c++)for(int r=0;r<4;r++)t[4*c+r]=INV[a[4*((c+8-off[r])&7)+r]];System.arraycopy(t,0,a,0,32);}
 static void mix(int[] a){for(int i=0;i<32;i+=4){int x=a[i],y=a[i+1],z=a[i+2],w=a[i+3];a[i]=M14[x]^M11[y]^M13[z]^M9[w];a[i+1]=M9[x]^M14[y]^M11[z]^M13[w];a[i+2]=M13[x]^M9[y]^M14[z]^M11[w];a[i+3]=M11[x]^M13[y]^M9[z]^M14[w];}}
 static byte[] decrypt(byte[] cipher,byte[] key,byte[] iv){if(key.length!=32||iv.length!=32||cipher.length%32!=0)throw new IllegalArgumentException("Rijndael length");int[] k=expand(key),a=new int[32],t=new int[32];byte[] out=new byte[cipher.length];try{for(int b=0;b<cipher.length;b+=32){if((b&4095)==0)TranslationCore.checkInterrupted();for(int i=0;i<32;i++)a[i]=cipher[b+i]&255;add(a,k,14);for(int r=13;r>0;r--){shift(a,t);add(a,k,r);mix(a);}shift(a,t);add(a,k,0);for(int i=0;i<32;i++)out[b+i]=(byte)(a[i]^(b==0?iv[i]:cipher[b-32+i]));}return out;}finally{Arrays.fill(k,0);Arrays.fill(a,0);Arrays.fill(t,0);}}
}
