/*
 * Yuri VNSVault: portable Rijndael CBC compatibility for RGSS plugins.
 * Original implementation of the public Rijndael algorithm, GPL-3.0-or-later.
 * Supports 128/192/256-bit block and key sizes; no game keys or data are stored.
 * No external dependencies, Windows DLLs, filesystem access or allocation.
 */
typedef unsigned char u8;
typedef unsigned int u32;
#define API __attribute__((visibility("default")))
#define MAX_BYTES (512L*1024L*1024L)

typedef struct {
    u8 s[256], inv[256], m2[256], m3[256], m9[256], m11[256], m13[256], m14[256];
    u8 round[480];
    int nb, nr;
} ctx;

static u8 gf(u8 a,u8 b) {
    u8 r=0;
    for(int i=0;i<8;i++){
        if(b&1)r^=a;
        a=(u8)((a<<1)^((a&128)?0x1b:0));
        b>>=1;
    }
    return r;
}
static u8 rot(u8 v,int n){return (u8)((v<<n)|(v>>(8-n)));}
static u8 inverse(u8 x) {
    if(!x)return 0;
    u8 a=x,r=1;
    for(int n=254;n;n>>=1){if(n&1)r=gf(r,a);a=gf(a,a);}
    return r;
}
static void setup(ctx *c,int nb,int nk,const u8 *key) {
    c->nb=nb;c->nr=(nb>nk?nb:nk)+6;
    for(int i=0;i<256;i++){
        u8 a=inverse((u8)i);
        u8 s=(u8)(a^rot(a,1)^rot(a,2)^rot(a,3)^rot(a,4)^0x63);
        c->s[i]=s;c->inv[s]=(u8)i;
        c->m2[i]=gf((u8)i,2);c->m3[i]=gf((u8)i,3);
        c->m9[i]=gf((u8)i,9);c->m11[i]=gf((u8)i,11);
        c->m13[i]=gf((u8)i,13);c->m14[i]=gf((u8)i,14);
    }
    for(int i=0;i<4*nk;i++)c->round[i]=key[i];
    u8 rcon=1;
    for(int i=nk;i<nb*(c->nr+1);i++){
        u8 t[4];for(int j=0;j<4;j++)t[j]=c->round[4*(i-1)+j];
        if(i%nk==0){
            u8 v=t[0];t[0]=c->s[t[1]]^rcon;t[1]=c->s[t[2]];t[2]=c->s[t[3]];t[3]=c->s[v];rcon=gf(rcon,2);
        }else if(nk>6 && i%nk==4){for(int j=0;j<4;j++)t[j]=c->s[t[j]];}
        for(int j=0;j<4;j++)c->round[4*i+j]=c->round[4*(i-nk)+j]^t[j];
    }
}
static void add(ctx *c,u8 *s,int round){
    int n=4*c->nb;const u8 *k=c->round+round*n;
    for(int i=0;i<n;i++)s[i]^=k[i];
}
static void shift_sub(ctx *c,u8 *s,int inv){
    u8 t[32];int nb=c->nb;const u8 *box=inv?c->inv:c->s;
    int offsets[4]={0,1,nb==8?3:2,nb==8?4:3};
    for(int col=0;col<nb;col++)
        for(int row=0;row<4;row++){
            int src=(col+(inv?nb-offsets[row]:offsets[row]))%nb;
            t[4*col+row]=box[s[4*src+row]];
        }
    for(int i=0;i<4*nb;i++)s[i]=t[i];
}
static void mix(ctx *c,u8 *s,int inv) {
    for(int j=0;j<c->nb;j++){
        u8 *p=s+4*j,a=p[0],b=p[1],d=p[2],e=p[3];
        if(!inv){
            p[0]=c->m2[a]^c->m3[b]^d^e;
            p[1]=a^c->m2[b]^c->m3[d]^e;
            p[2]=a^b^c->m2[d]^c->m3[e];
            p[3]=c->m3[a]^b^d^c->m2[e];
        }else{
            p[0]=c->m14[a]^c->m11[b]^c->m13[d]^c->m9[e];
            p[1]=c->m9[a]^c->m14[b]^c->m11[d]^c->m13[e];
            p[2]=c->m13[a]^c->m9[b]^c->m14[d]^c->m11[e];
            p[3]=c->m11[a]^c->m13[b]^c->m9[d]^c->m14[e];
        }
    }
}
static void block(ctx *c,u8 *s,int decrypt) {
    if(decrypt){
        add(c,s,c->nr);
        for(int r=c->nr-1;r>0;r--){shift_sub(c,s,1);add(c,s,r);mix(c,s,1);}
        shift_sub(c,s,1);add(c,s,0);
    }else{
        add(c,s,0);
        for(int r=1;r<c->nr;r++){shift_sub(c,s,0);mix(c,s,0);add(c,s,r);}
        shift_sub(c,s,0);add(c,s,c->nr);
    }
}
static int crypt(u8 *data,int nb,int nk,const u8 *iv,const u8 *key,long len,int decrypt){
    if(!data||!iv||!key||!(nb==4||nb==6||nb==8)||!(nk==4||nk==6||nk==8)||len<0||len>MAX_BYTES||len%(4*nb))return 0;
    ctx c;setup(&c,nb,nk,key);
    int n=4*nb;u8 prev[32],s[32],next[32];for(int i=0;i<n;i++)prev[i]=iv[i];
    for(long off=0;off<len;off+=n){
        if(decrypt){
            for(int i=0;i<n;i++)s[i]=next[i]=data[off+i];
            block(&c,s,1);
            for(int i=0;i<n;i++){data[off+i]=s[i]^prev[i];prev[i]=next[i];}
        }else{
            for(int i=0;i<n;i++)s[i]=data[off+i]^prev[i];
            block(&c,s,0);
            for(int i=0;i<n;i++)data[off+i]=prev[i]=s[i];
        }
    }
    /* Clear expanded key; prevent optimization from removing the wipe. */
    volatile u8 *p=c.round;for(unsigned i=0;i<sizeof(c.round);i++)p[i]=0;
    return 1;
}
API int yuri_wf_encrypt(u8 *data,int nb,int nk,const u8 *iv,const u8 *key,long len){return crypt(data,nb,nk,iv,key,len,0);}
API int yuri_wf_decrypt(u8 *data,int nb,int nk,const u8 *iv,const u8 *key,long len){return crypt(data,nb,nk,iv,key,len,1);}
